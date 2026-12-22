package cc.asylum.iridium.reloading.watcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import cc.asylum.iridium.core.util.Names;
import lombok.extern.slf4j.Slf4j;

import static java.nio.file.StandardWatchEventKinds.ENTRY_CREATE;
import static java.nio.file.StandardWatchEventKinds.ENTRY_DELETE;

/**
 * Deduplicates filesystem events by modification timestamp and classifies changed
 * files into compiled classes and resources.
 */
@Slf4j
public final class ChangeCollector {

  private final Map<Path, Long> seen = new ConcurrentHashMap<>();
  private final Map<String, Path> changedClasses = new LinkedHashMap<>();
  private final Set<Path> changedResources = new LinkedHashSet<>();

  public void collect(final WatchKey key, final WatchRegistry registry) {
    if (!registry.isRegistered(key)) {
      registry.resetOrRemove(key);
      return;
    }

    final var directory = (Path) key.watchable();

    for (final WatchEvent<?> event : key.pollEvents()) {
      final var context = event.context();
      if (!(context instanceof Path relativePath)) {
        continue;
      }

      final var file = directory.resolve(relativePath);
      final var matchedRoot = registry.owningRoot(file);
      if (matchedRoot == null) {
        continue;
      }

      if (Files.isDirectory(file) && event.kind() == ENTRY_CREATE) {
        try {
          registry.registerTree(matchedRoot, file);
          this.scanDirectory(matchedRoot, file);
        } catch (final IOException exception) {
          log.error("failed to watch {}", file, exception);
        }
        continue;
      }

      if (event.kind() == ENTRY_DELETE) {
        this.seen.remove(file);
        continue;
      }

      this.recordIfChanged(matchedRoot, file);
    }

    registry.resetOrRemove(key);
  }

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

    final var previous = this.seen.put(file, modified);
    if (previous != null && previous == modified) {
      return;
    }

    final var relative = root.relativize(file);
    if (file.toString().endsWith(".class")) {
      final var binaryName = Names.binary(relative.toString());
      this.changedClasses.put(binaryName, file);
    } else {
      this.changedResources.add(relative);
    }
  }

  public ChangeBatch drain() {
    final var batch = new ChangeBatch(
        Map.copyOf(this.changedClasses),
        Set.copyOf(this.changedResources)
    );
    this.changedClasses.clear();
    this.changedResources.clear();
    return batch;
  }

  private void scanDirectory(final Path root, final Path directory) throws IOException {
    try (final var walk = Files.walk(directory)) {
      for (final var file : walk.filter(Files::isRegularFile).toList()) {
        this.recordIfChanged(root, file);
      }
    }
  }
}
