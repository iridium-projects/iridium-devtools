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

  private static final long DEFAULT_DEBOUNCE_MILLIS = 120L;
  private static final long POLL_TIMEOUT_MILLIS = 500L;
  private static final long MAX_DEBOUNCE_WINDOW_MILLIS = 1_000L;
  private static final int MAX_DEBOUNCE_POLLS = 100;
  private static final int MAX_CONSECUTIVE_FAILURES = 5;

  private final List<Path> roots;
  private final Reloader reloader;
  private final long debounceMillis;
  private final ChangeCollector collector = new ChangeCollector();

  public ClassWatcher(final Path root, final Reloader reloader) {
    this(List.of(root), reloader, DEFAULT_DEBOUNCE_MILLIS);
  }

  public ClassWatcher(final List<Path> roots, final Reloader reloader) {
    this(roots, reloader, DEFAULT_DEBOUNCE_MILLIS);
  }

  ClassWatcher(
    final List<Path> roots,
    final Reloader reloader,
    final long debounceMillis) {
    this.roots = List.copyOf(roots);
    this.reloader = reloader;
    this.debounceMillis = debounceMillis;
  }

  /**
   * Starts watching for class and resource file changes, blocking until interrupted
   * or until the failure circuit breaker trips.
   */
  @Override
  public void run() {
    int consecutiveFailures = 0;

    while (!Thread.currentThread().isInterrupted() && consecutiveFailures < MAX_CONSECUTIVE_FAILURES) {
      try {
        if (this.watchOnce()) {
          consecutiveFailures = 0;
        } else {
          consecutiveFailures++;
        }
      } catch (final InterruptedException exception) {
        Thread.currentThread().interrupt();
        return;
      } catch (final Exception exception) {
        consecutiveFailures++;
        log.error(
          "class watcher failed ({}/{})",
          consecutiveFailures,
          MAX_CONSECUTIVE_FAILURES,
          exception
        );
      }
    }

    if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
      log.error("class watcher circuit breaker tripped after {} failures; stopping watcher", consecutiveFailures);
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
      while (!Thread.currentThread().isInterrupted() && registry.hasKeys()) {
        registry.registerAvailableRoots();

        final var firstKey = watchService.poll(POLL_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        if (firstKey == null) {
          continue;
        }

        processedEvent = true;
        this.collector.collect(firstKey, registry);
        this.debounce(watchService, registry);

        final var batch = this.collector.drain();
        if (!batch.isEmpty()) {
          this.reloader.reloadBatch(batch.classes(), batch.resources());
        }
      }

      return processedEvent;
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
