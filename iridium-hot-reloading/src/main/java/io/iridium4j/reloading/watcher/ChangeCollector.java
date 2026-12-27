package io.iridium4j.reloading.watcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import io.iridium4j.core.util.NameUtils;
import lombok.extern.slf4j.Slf4j;

import static java.nio.file.StandardWatchEventKinds.ENTRY_CREATE;
import static java.nio.file.StandardWatchEventKinds.ENTRY_DELETE;

/**
 * Deduplicates filesystem events by modification timestamp and classifies changed
 * files into compiled classes and resources.
 */
@Slf4j
public final class ChangeCollector {

  private static final String CLASS_EXTENSION = ".class";

  private final Map<Path, Long> seen = new HashMap<>();
  private final Map<String, Path> changedClasses = new LinkedHashMap<>();
  private final Set<Path> changedResources = new LinkedHashSet<>();

  /**
   * Polls all pending filesystem events from the given watch key, records changed files,
   * and resets or unregisters the key.
   *
   * @param key      the watch key signalled by the watch service
   * @param registry the watch registry tracking registered roots and keys
   */
  public void collect(final WatchKey key, final WatchRegistry registry) {
    if (!registry.isRegistered(key)) {
      registry.resetOrRemove(key);
      return;
    }

    final Path directory = (Path) key.watchable();
    for (final WatchEvent<?> event : key.pollEvents()) {
      this.handleEvent(directory, event, registry);
    }

    registry.resetOrRemove(key);
  }

  /**
   * Records the file as a changed class or resource if it is a regular file whose modification
   * timestamp differs from the last observed timestamp.
   *
   * @param root watched root directory owning the file
   * @param file path to the candidate file
   */
  public void recordIfChanged(final Path root, final Path file) {
    if (!Files.isRegularFile(file)) {
      return;
    }

    final long modified;
    try {
      modified = Files.getLastModifiedTime(file).toMillis();
    } catch (final IOException ignored) {
      return;
    }

    final Long previous = this.seen.put(file, modified);
    if (previous != null && previous == modified) {
      return;
    }

    final Path relative = root.relativize(file);
    if (isClassFile(file)) {
      this.changedClasses.put(NameUtils.binary(relative.toString()), file);
    } else {
      this.changedResources.add(relative);
    }
  }

  /**
   * Returns an immutable snapshot of all collected changes since the last drain and clears the internal buffers.
   *
   * @return immutable batch of accumulated class and resource changes
   */
  public ChangeBatch drain() {
    final ChangeBatch batch = new ChangeBatch(
        Map.copyOf(this.changedClasses),
        Set.copyOf(this.changedResources)
    );
    this.changedClasses.clear();
    this.changedResources.clear();
    return batch;
  }

  private void handleEvent(
      final Path directory,
      final WatchEvent<?> event,
      final WatchRegistry registry
  ) {
    if (!(event.context() instanceof Path relativePath)) {
      return;
    }

    final Path file = directory.resolve(relativePath);
    final Path matchedRoot = registry.owningRoot(file);
    if (matchedRoot == null) {
      return;
    }

    if (Files.isDirectory(file) && event.kind() == ENTRY_CREATE) {
      this.handleCreatedDirectory(matchedRoot, file, registry);
      return;
    }

    if (event.kind() == ENTRY_DELETE) {
      this.seen.remove(file);
      return;
    }

    this.recordIfChanged(matchedRoot, file);
  }

  private void handleCreatedDirectory(
      final Path root,
      final Path directory,
      final WatchRegistry registry
  ) {
    try {
      registry.registerTree(root, directory);
      this.scanDirectory(root, directory);
    } catch (final IOException exception) {
      log.error("failed to watch {}", directory, exception);
    }
  }

  private void scanDirectory(final Path root, final Path directory) throws IOException {
    try (Stream<Path> walk = Files.walk(directory)) {
      for (final Path file : walk.filter(Files::isRegularFile).toList()) {
        this.recordIfChanged(root, file);
      }
    }
  }

  private static boolean isClassFile(final Path file) {
    return file.toString().endsWith(CLASS_EXTENSION);
  }
}
