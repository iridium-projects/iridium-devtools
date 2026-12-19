package cc.asylum.iridium.reloading;

import java.lang.instrument.ClassDefinition;
import java.lang.instrument.Instrumentation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class ReloaderTest {

  @Test
  void redefinesMultipleClassesInASingleBatch(@TempDir final Path tempDir) throws Exception {
    final var instrumentation = mock(Instrumentation.class);
    final var restarts = new AtomicInteger();
    final var rebinds = new AtomicInteger();
    final var reloader = new Reloader(instrumentation, restarts::incrementAndGet, rebinds::incrementAndGet);

    final var fileA = Files.write(tempDir.resolve("String.class"), new byte[] {1, 2});
    final var fileB = Files.write(tempDir.resolve("Integer.class"), new byte[] {3, 4});
    final Map<String, Path> classes = new LinkedHashMap<>();
    classes.put(String.class.getName(), fileA);
    classes.put(Integer.class.getName(), fileB);

    final var outcome = reloader.reloadBatch(classes, Set.of());

    assertEquals(Reloader.Outcome.RELOADED, outcome);
    final var captor = ArgumentCaptor.forClass(ClassDefinition[].class);
    verify(instrumentation, times(1)).redefineClasses(captor.capture());
    assertEquals(2, captor.getValue().length);
    assertEquals(0, restarts.get());
    assertEquals(0, rebinds.get());
  }

  @Test
  void triggersRestartCallbackOnStructuralChange(@TempDir final Path tempDir) throws Exception {
    final var instrumentation = mock(Instrumentation.class);
    doThrow(new UnsupportedOperationException("schema change"))
        .when(instrumentation)
        .redefineClasses(any(ClassDefinition[].class));

    final var restarts = new AtomicInteger();
    final var rebinds = new AtomicInteger();
    final var reloader = new Reloader(instrumentation, restarts::incrementAndGet, rebinds::incrementAndGet);

    final var file = Files.write(tempDir.resolve("String.class"), new byte[] {1});
    final var outcome = reloader.reloadBatch(Map.of(String.class.getName(), file), Set.of());

    assertEquals(Reloader.Outcome.RESTART_REQUIRED, outcome);
    assertEquals(1, restarts.get());
    assertEquals(0, rebinds.get());
  }

  @Test
  void rebindsOnceWhenServiceDescriptorChanges() throws Exception {
    final var instrumentation = mock(Instrumentation.class);
    final var restarts = new AtomicInteger();
    final var rebinds = new AtomicInteger();
    final var reloader = new Reloader(instrumentation, restarts::incrementAndGet, rebinds::incrementAndGet);

    final var outcome = reloader.reloadBatch(
        Map.of(),
        Set.of(Path.of("META-INF/services/cc.asylum.iridium.web.webserver.WebRegistrar"))
    );

    assertEquals(Reloader.Outcome.RELOADED, outcome);
    verify(instrumentation, never()).redefineClasses(any(ClassDefinition[].class));
    assertEquals(0, restarts.get());
    assertEquals(1, rebinds.get());
  }

  @Test
  void triggersRestartWhenConfigResourceChanges() throws Exception {
    final var instrumentation = mock(Instrumentation.class);
    final var restarts = new AtomicInteger();
    final var rebinds = new AtomicInteger();
    final var reloader = new Reloader(instrumentation, restarts::incrementAndGet, rebinds::incrementAndGet);

    final var outcome = reloader.reloadBatch(Map.of(), Set.of(Path.of("application.yml")));

    assertEquals(Reloader.Outcome.RESTART_REQUIRED, outcome);
    verify(instrumentation, never()).redefineClasses(any(ClassDefinition[].class));
    assertEquals(1, restarts.get());
    assertEquals(0, rebinds.get());
  }
}
