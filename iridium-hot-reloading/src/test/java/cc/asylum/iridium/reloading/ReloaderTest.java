package cc.asylum.iridium.reloading;

import java.lang.instrument.ClassDefinition;
import java.lang.instrument.Instrumentation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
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
import static org.mockito.Mockito.when;

class ReloaderTest {

  private static final byte[] VALID_CLASS_BYTES = new byte[] {
      (byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE,
      0x00, 0x00, 0x00, 0x45, 0x00, 0x00
  };

  @Test
  void redefinesMultipleClassesInASingleBatch(@TempDir final Path tempDir) throws Exception {
    final var instrumentation = mock(Instrumentation.class);
    when(instrumentation.getAllLoadedClasses()).thenReturn(new Class<?>[] {String.class, Integer.class});
    final var restarts = new AtomicInteger();
    final var rebinds = new AtomicInteger();
    final var reloader = new Reloader(instrumentation, restarts::incrementAndGet, rebinds::incrementAndGet);

    final var fileA = Files.write(tempDir.resolve("String.class"), VALID_CLASS_BYTES);
    final var fileB = Files.write(tempDir.resolve("Integer.class"), VALID_CLASS_BYTES);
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
    when(instrumentation.getAllLoadedClasses()).thenReturn(new Class<?>[] {String.class});
    doThrow(new UnsupportedOperationException("schema change"))
        .when(instrumentation)
        .redefineClasses(any(ClassDefinition[].class));

    final var restarts = new AtomicInteger();
    final var rebinds = new AtomicInteger();
    final var reloader = new Reloader(instrumentation, restarts::incrementAndGet, rebinds::incrementAndGet);

    final var file = Files.write(tempDir.resolve("String.class"), VALID_CLASS_BYTES);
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

  @Test
  void skipsUnloadedClassesAndStillRebindsForGeneratedTypes(@TempDir final Path tempDir) throws Exception {
    final var instrumentation = mock(Instrumentation.class);
    when(instrumentation.getAllLoadedClasses()).thenReturn(new Class<?>[0]);
    final var restarts = new AtomicInteger();
    final var rebinds = new AtomicInteger();
    final var reloader = new Reloader(instrumentation, restarts::incrementAndGet, rebinds::incrementAndGet);

    final var registrarFile = Files.write(tempDir.resolve("WebRegistrarGenerated.class"), VALID_CLASS_BYTES);
    final var handlerFile = Files.write(tempDir.resolve("WebRegistrarGenerated$Handler.class"), VALID_CLASS_BYTES);
    final var validatorFile = Files.write(tempDir.resolve("TaskValidator.class"), VALID_CLASS_BYTES);
    final var plainFile = Files.write(tempDir.resolve("UnloadedService.class"), VALID_CLASS_BYTES);

    final var outcome = reloader.reloadBatch(
        Map.of(
            "com.example.gen.web.WebRegistrarGenerated", registrarFile,
            "com.example.gen.web.WebRegistrarGenerated$Handler", handlerFile,
            "com.example.gen.validation.TaskValidator", validatorFile,
            "com.example.UnloadedService", plainFile
        ),
        Set.of()
    );

    assertEquals(Reloader.Outcome.RELOADED, outcome);
    verify(instrumentation, never()).redefineClasses(any(ClassDefinition[].class));
    assertEquals(0, restarts.get());
    assertEquals(1, rebinds.get());
  }

  @Test
  void defersWhenClassFileIsTruncatedOrInvalid(@TempDir final Path tempDir) throws Exception {
    final var instrumentation = mock(Instrumentation.class);
    when(instrumentation.getAllLoadedClasses()).thenReturn(new Class<?>[] {String.class});
    final var restarts = new AtomicInteger();
    final var rebinds = new AtomicInteger();
    final var reloader = new Reloader(instrumentation, restarts::incrementAndGet, rebinds::incrementAndGet);

    final var truncated = Files.write(tempDir.resolve("String.class"), new byte[] {1, 2, 3});
    final var outcome = reloader.reloadBatch(
        Map.of(String.class.getName(), truncated),
        Set.of(Path.of("META-INF/services/cc.asylum.iridium.web.webserver.WebRegistrar"))
    );

    assertEquals(Reloader.Outcome.DEFERRED, outcome);
    verify(instrumentation, never()).redefineClasses(any(ClassDefinition[].class));
    assertEquals(0, restarts.get());
    assertEquals(0, rebinds.get());
  }

  @Test
  void defersWhenServiceProviderClassMissingThenReloadsOncePresent(@TempDir final Path tempDir) throws Exception {
    final var instrumentation = mock(Instrumentation.class);
    when(instrumentation.getAllLoadedClasses()).thenReturn(new Class<?>[0]);
    final var restarts = new AtomicInteger();
    final var rebinds = new AtomicInteger();
    final var reloader = new Reloader(
        instrumentation,
        List.of(tempDir),
        ReloaderTest.class.getClassLoader(),
        restarts::incrementAndGet,
        rebinds::incrementAndGet
    );

    final var serviceRel = Path.of("META-INF/services/cc.asylum.iridium.validation.ValidationRegistrar");
    final var serviceFile = tempDir.resolve(serviceRel);
    Files.createDirectories(serviceFile.getParent());
    Files.writeString(serviceFile, "com.example.gen.validation.ValidationRegistrarGenerated\n");

    assertEquals(Reloader.Outcome.DEFERRED, reloader.reloadBatch(Map.of(), Set.of(serviceRel)));
    assertEquals(0, rebinds.get());

    final var providerClass = tempDir.resolve("com/example/gen/validation/ValidationRegistrarGenerated.class");
    Files.createDirectories(providerClass.getParent());
    Files.write(providerClass, VALID_CLASS_BYTES);

    assertEquals(Reloader.Outcome.RELOADED, reloader.reloadBatch(Map.of(), Set.of(serviceRel)));
    assertEquals(0, restarts.get());
    assertEquals(1, rebinds.get());
  }

  @Test
  void defersWhenServiceDescriptorIsEmpty(@TempDir final Path tempDir) throws Exception {
    final var instrumentation = mock(Instrumentation.class);
    final var restarts = new AtomicInteger();
    final var rebinds = new AtomicInteger();
    final var reloader = new Reloader(
        instrumentation,
        List.of(tempDir),
        ReloaderTest.class.getClassLoader(),
        restarts::incrementAndGet,
        rebinds::incrementAndGet
    );

    final var serviceRel = Path.of("META-INF/services/cc.asylum.iridium.core.bean.BeanRegistrar");
    final var serviceFile = tempDir.resolve(serviceRel);
    Files.createDirectories(serviceFile.getParent());
    Files.writeString(serviceFile, "");

    assertEquals(Reloader.Outcome.DEFERRED, reloader.reloadBatch(Map.of(), Set.of(serviceRel)));
    assertEquals(0, rebinds.get());
    assertEquals(0, restarts.get());
  }

  @Test
  void defersWhenRedefinitionThrowsClassFormatError(@TempDir final Path tempDir) throws Exception {
    final var instrumentation = mock(Instrumentation.class);
    when(instrumentation.getAllLoadedClasses()).thenReturn(new Class<?>[] {String.class});
    doThrow(new ClassFormatError("truncated"))
        .when(instrumentation)
        .redefineClasses(any(ClassDefinition[].class));

    final var restarts = new AtomicInteger();
    final var rebinds = new AtomicInteger();
    final var reloader = new Reloader(instrumentation, restarts::incrementAndGet, rebinds::incrementAndGet);

    final var file = Files.write(tempDir.resolve("String.class"), VALID_CLASS_BYTES);
    final var outcome = reloader.reloadBatch(
        Map.of(String.class.getName(), file),
        Set.of(Path.of("META-INF/services/cc.asylum.iridium.web.webserver.WebRegistrar"))
    );

    assertEquals(Reloader.Outcome.DEFERRED, outcome);
    assertEquals(0, restarts.get());
    assertEquals(0, rebinds.get());
  }
}
