package io.iridium4j.reloading.watcher;

import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChangeCollectorTest {

  @Test
  void classifiesClassesAndResourcesAndDeduplicatesUnchangedTimestamps(@TempDir final Path tempDir) throws Exception {
    final var collector = new ChangeCollector();
    final var pkg = Files.createDirectories(tempDir.resolve("io/iridium4j/app"));
    final var classFile = Files.write(pkg.resolve("Demo.class"), new byte[] {1});
    final var configFile = Files.writeString(tempDir.resolve("application.yml"), "port: 8080\n");

    collector.recordIfChanged(tempDir, classFile);
    collector.recordIfChanged(tempDir, configFile);

    final var firstBatch = collector.drain();
    assertEquals(1, firstBatch.classes().size());
    assertEquals(classFile, firstBatch.classes().get("io.iridium4j.app.Demo"));
    assertEquals(1, firstBatch.resources().size());
    assertTrue(firstBatch.resources().contains(Path.of("application.yml")));

    // Same timestamp should be ignored
    collector.recordIfChanged(tempDir, classFile);
    assertTrue(collector.drain().isEmpty());

    // Newer timestamp should be collected again
    Files.setLastModifiedTime(classFile, FileTime.from(Instant.now().plusSeconds(10)));
    collector.recordIfChanged(tempDir, classFile);
    assertEquals(1, collector.drain().classes().size());
  }

  @Test
  void mergesChangeBatchesPreservingEntries(@TempDir final Path tempDir) {
    final var first = new ChangeBatch(
        Map.of("a.One", tempDir.resolve("a/One.class")),
        Set.of(Path.of("META-INF/services/a.Spi"))
    );
    final var second = new ChangeBatch(
        Map.of("b.Two", tempDir.resolve("b/Two.class")),
        Set.of(Path.of("META-INF/services/b.Spi"))
    );

    final var merged = first.merge(second);
    assertEquals(2, merged.classes().size());
    assertEquals(2, merged.resources().size());
    assertEquals(first, first.merge(ChangeBatch.EMPTY));
    assertEquals(second, ChangeBatch.EMPTY.merge(second));
  }

  @Test
  void deleteEvictsSeenTimestampSoRecreatedFileWithSameTimestampIsCollected(@TempDir final Path tempDir) throws Exception {
    final var collector = new ChangeCollector();
    final var fixedTime = FileTime.from(Instant.now().minusSeconds(60));
    final var file = Files.write(tempDir.resolve("Demo.class"), new byte[] {1});
    Files.setLastModifiedTime(file, fixedTime);

    try (final var watchService = FileSystems.getDefault().newWatchService()) {
      final var registry = new WatchRegistry(List.of(tempDir), watchService);
      registry.registerAvailableRoots();

      collector.recordIfChanged(tempDir, file);
      assertEquals(1, collector.drain().classes().size());

      Files.delete(file);
      final var deleteKey = watchService.poll(5, TimeUnit.SECONDS);
      assertTrue(deleteKey != null);
      collector.collect(deleteKey, registry);
      assertTrue(collector.drain().isEmpty());

      Files.write(file, new byte[] {2});
      Files.setLastModifiedTime(file, fixedTime);
      collector.recordIfChanged(tempDir, file);
      assertEquals(1, collector.drain().classes().size());
    }
  }
}
