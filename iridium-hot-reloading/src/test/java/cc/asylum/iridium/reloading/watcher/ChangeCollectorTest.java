package cc.asylum.iridium.reloading.watcher;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChangeCollectorTest {

  @Test
  void classifiesClassesAndResourcesAndDeduplicatesUnchangedTimestamps(@TempDir final Path tempDir) throws Exception {
    final var collector = new ChangeCollector();
    final var pkg = Files.createDirectories(tempDir.resolve("cc/asylum/app"));
    final var classFile = Files.write(pkg.resolve("Demo.class"), new byte[] {1});
    final var configFile = Files.writeString(tempDir.resolve("application.yml"), "port: 8080\n");

    collector.recordIfChanged(tempDir, classFile);
    collector.recordIfChanged(tempDir, configFile);

    final var firstBatch = collector.drain();
    assertEquals(1, firstBatch.classes().size());
    assertEquals(classFile, firstBatch.classes().get("cc.asylum.app.Demo"));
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
}
