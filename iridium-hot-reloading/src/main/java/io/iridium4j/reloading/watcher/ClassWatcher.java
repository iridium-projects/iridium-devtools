package io.iridium4j.reloading.watcher;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.List;
import java.util.concurrent.TimeUnit;

import io.iridium4j.reloading.Reloader;
import lombok.extern.slf4j.Slf4j;

/**
 * Coordinates filesystem watching, debouncing, and batched reloads with
 * circuit-breaker protection.
 */
@Slf4j
public final class ClassWatcher implements Runnable {

  private static final long DEFAULT_DEBOUNCE_MILLIS = 250L;
  private static final long POLL_TIMEOUT_MILLIS = 500L;
  private static final long DEFERRED_RETRY_MILLIS = 250L;
  private static final long MAX_DEBOUNCE_WINDOW_MILLIS = 3_000L;
  private static final int MAX_DEBOUNCE_POLLS = 2_000;
  private static final int MAX_DEFERRED_RETRIES = 20;
  private static final int MAX_CONSECUTIVE_FAILURES = 5;

  private final List<Path> roots;
  private final Reloader reloader;
  private final long debounceMillis;
  private final long deferredRetryMillis;
  private final ChangeCollector collector = new ChangeCollector();
  private ChangeBatch pending = ChangeBatch.EMPTY;
  private int deferredRetries = 0;
  private boolean deferredWarned = false;
  private int consecutiveFailures = 0;

  /**
   * Creates a watcher for a single root directory with default debounce and retry intervals.
   *
   * @param root     root directory to watch for class and resource changes
   * @param reloader reloader invoked when a debounced change batch is ready
   */
  public ClassWatcher(final Path root, final Reloader reloader) {
    this(List.of(root), reloader, DEFAULT_DEBOUNCE_MILLIS, DEFERRED_RETRY_MILLIS);
  }

  /**
   * Creates a watcher for multiple root directories with default debounce and retry intervals.
   *
   * @param roots    root directories to watch for class and resource changes
   * @param reloader reloader invoked when a debounced change batch is ready
   */
  public ClassWatcher(final List<Path> roots, final Reloader reloader) {
    this(roots, reloader, DEFAULT_DEBOUNCE_MILLIS, DEFERRED_RETRY_MILLIS);
  }

  /**
   * Creates a watcher with explicit debounce and deferred-retry timings.
   *
   * @param roots               root directories to watch for class and resource changes
   * @param reloader            reloader invoked when a debounced change batch is ready
   * @param debounceMillis      quiet period in milliseconds used to coalesce bursts of file events
   * @param deferredRetryMillis delay in milliseconds between retries of a deferred reload batch
   */
  ClassWatcher(
      final List<Path> roots,
      final Reloader reloader,
      final long debounceMillis,
      final long deferredRetryMillis
  ) {
    this.roots = List.copyOf(roots);
    this.reloader = reloader;
    this.debounceMillis = debounceMillis;
    this.deferredRetryMillis = deferredRetryMillis;
  }

  /**
   * Starts watching for class and resource file changes, blocking until interrupted
   * or until the failure circuit breaker trips.
   */
  @Override
  public void run() {
    while (!Thread.currentThread().isInterrupted() && this.consecutiveFailures < MAX_CONSECUTIVE_FAILURES) {
      try {
        if (this.watchOnce()) {
          this.consecutiveFailures = 0;
        } else {
          this.consecutiveFailures++;
        }
      } catch (final InterruptedException exception) {
        Thread.currentThread().interrupt();
        return;
      } catch (final VirtualMachineError error) {
        throw error;
      } catch (final Throwable failure) {
        this.recordFailure("class watcher failed", failure);
      }
    }

    if (this.consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
      log.error("class watcher circuit breaker tripped after {} failures; stopping watcher", this.consecutiveFailures);
    }
  }

  private boolean watchOnce() throws IOException, InterruptedException {
    try (WatchService watchService = FileSystems.getDefault().newWatchService()) {
      final WatchRegistry registry = new WatchRegistry(this.roots, watchService);
      registry.registerAvailableRoots();

      if (!registry.hasKeys()) {
        log.warn("no watchable directories or ancestors found for {}", this.roots);
        return false;
      }

      boolean processedEvent = false;
      while (!Thread.currentThread().isInterrupted()
          && this.consecutiveFailures < MAX_CONSECUTIVE_FAILURES
          && registry.hasKeys()) {
        registry.registerAvailableRoots();
        if (this.pollCycle(watchService, registry)) {
          processedEvent = true;
        }
      }

      return processedEvent;
    }
  }

  private boolean pollCycle(
      final WatchService watchService,
      final WatchRegistry registry
  ) throws InterruptedException {
    final WatchKey firstKey = watchService.poll(this.pollTimeoutMillis(), TimeUnit.MILLISECONDS);
    final boolean receivedEvents = firstKey != null;

    if (receivedEvents) {
      this.collector.collect(firstKey, registry);
      this.debounce(watchService, registry);
      this.enqueue(this.collector.drain());
    }

    if (this.shouldAttemptReload(receivedEvents)) {
      this.attemptReload();
    }

    return receivedEvents;
  }

  private long pollTimeoutMillis() {
    return !this.pending.isEmpty() && !this.deferredWarned
        ? this.deferredRetryMillis
        : POLL_TIMEOUT_MILLIS;
  }

  private boolean shouldAttemptReload(final boolean receivedEvents) {
    return !this.pending.isEmpty() && (receivedEvents || !this.deferredWarned);
  }

  private void enqueue(final ChangeBatch batch) {
    if (batch.isEmpty()) {
      return;
    }
    this.pending = this.pending.merge(batch);
    this.deferredRetries = 0;
    this.deferredWarned = false;
  }

  private void clearPending() {
    this.pending = ChangeBatch.EMPTY;
    this.deferredRetries = 0;
    this.deferredWarned = false;
  }

  private void recordDeferred() {
    this.deferredRetries++;
    if (this.deferredRetries >= MAX_DEFERRED_RETRIES && !this.deferredWarned) {
      log.warn("build output remains incomplete after waiting; keeping current state until next build");
      this.deferredWarned = true;
    }
  }

  private void recordFailure(final String context, final Throwable failure) {
    this.consecutiveFailures++;
    log.error("{} ({}/{})", context, this.consecutiveFailures, MAX_CONSECUTIVE_FAILURES, failure);
  }

  private void attemptReload() {
    try {
      final Reloader.Outcome outcome = this.reloader.reloadBatch(this.pending.classes(), this.pending.resources());
      if (outcome == Reloader.Outcome.DEFERRED) {
        this.recordDeferred();
        return;
      }

      this.clearPending();
      this.consecutiveFailures = 0;
    } catch (final VirtualMachineError error) {
      throw error;
    } catch (final Throwable failure) {
      this.clearPending();
      this.recordFailure("hot reload failed", failure);
    }
  }

  private void debounce(
      final WatchService watchService,
      final WatchRegistry registry
  ) throws InterruptedException {
    final long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(MAX_DEBOUNCE_WINDOW_MILLIS);
    int polls = 0;

    while (!Thread.currentThread().isInterrupted()
        && polls < MAX_DEBOUNCE_POLLS
        && System.nanoTime() < deadlineNanos) {
      final WatchKey nextKey = watchService.poll(this.debounceMillis, TimeUnit.MILLISECONDS);
      if (nextKey == null) {
        break;
      }
      polls++;
      this.collector.collect(nextKey, registry);
    }
  }
}
