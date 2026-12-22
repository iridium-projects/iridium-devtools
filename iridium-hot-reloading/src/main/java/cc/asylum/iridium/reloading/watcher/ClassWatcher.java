package cc.asylum.iridium.reloading.watcher;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.WatchService;
import java.util.List;
import java.util.concurrent.TimeUnit;

import cc.asylum.iridium.reloading.Reloader;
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

  public ClassWatcher(final Path root, final Reloader reloader) {
    this(List.of(root), reloader, DEFAULT_DEBOUNCE_MILLIS, DEFERRED_RETRY_MILLIS);
  }

  public ClassWatcher(final List<Path> roots, final Reloader reloader) {
    this(roots, reloader, DEFAULT_DEBOUNCE_MILLIS, DEFERRED_RETRY_MILLIS);
  }

  ClassWatcher(
    final List<Path> roots,
    final Reloader reloader,
    final long debounceMillis) {
    this(roots, reloader, debounceMillis, debounceMillis);
  }

  ClassWatcher(
    final List<Path> roots,
    final Reloader reloader,
    final long debounceMillis,
    final long deferredRetryMillis) {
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
        this.consecutiveFailures++;
        log.error(
          "class watcher failed ({}/{})",
          this.consecutiveFailures,
          MAX_CONSECUTIVE_FAILURES,
          failure
        );
      }
    }

    if (this.consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
      log.error("class watcher circuit breaker tripped after {} failures; stopping watcher", this.consecutiveFailures);
    }
  }

  private boolean watchOnce() throws IOException, InterruptedException {
    try (final var watchService = FileSystems.getDefault().newWatchService()) {
      final var registry = new WatchRegistry(this.roots, watchService);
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

        final long pollMillis = !this.pending.isEmpty() && !this.deferredWarned
          ? this.deferredRetryMillis
          : POLL_TIMEOUT_MILLIS;

        final var firstKey = watchService.poll(pollMillis, TimeUnit.MILLISECONDS);
        if (firstKey != null) {
          processedEvent = true;
          this.collector.collect(firstKey, registry);
          this.debounce(watchService, registry);

          final var batch = this.collector.drain();
          if (!batch.isEmpty()) {
            this.pending = this.pending.merge(batch);
            this.deferredRetries = 0;
            this.deferredWarned = false;
          }
        }

        if (!this.pending.isEmpty() && (firstKey != null || !this.deferredWarned)) {
          this.attemptReload();
        }
      }

      return processedEvent;
    }
  }

  private void attemptReload() {
    try {
      final var outcome = this.reloader.reloadBatch(this.pending.classes(), this.pending.resources());
      if (outcome == Reloader.Outcome.DEFERRED) {
        this.deferredRetries++;
        if (this.deferredRetries >= MAX_DEFERRED_RETRIES && !this.deferredWarned) {
          log.warn("build output remains incomplete after waiting; keeping current state until next build");
          this.deferredWarned = true;
        }
        return;
      }

      this.pending = ChangeBatch.EMPTY;
      this.deferredRetries = 0;
      this.deferredWarned = false;
      this.consecutiveFailures = 0;
    } catch (final VirtualMachineError error) {
      throw error;
    } catch (final Throwable failure) {
      this.pending = ChangeBatch.EMPTY;
      this.deferredRetries = 0;
      this.deferredWarned = false;
      this.consecutiveFailures++;
      log.error(
        "hot reload failed ({}/{})",
        this.consecutiveFailures,
        MAX_CONSECUTIVE_FAILURES,
        failure
      );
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
      final var nextKey = watchService.poll(this.debounceMillis, TimeUnit.MILLISECONDS);
      if (nextKey == null) {
        break;
      }
      polls++;
      this.collector.collect(nextKey, registry);
    }
  }
}
