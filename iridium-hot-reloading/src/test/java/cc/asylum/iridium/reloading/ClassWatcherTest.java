package cc.asylum.iridium.reloading;

import java.lang.instrument.Instrumentation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import cc.asylum.iridium.reloading.watcher.ClassWatcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClassWatcherTest {

  private static final byte[] VALID_CLASS_BYTES = new byte[] {
      (byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE,
      0x00, 0x00, 0x00, 0x45, 0x00, 0x00
  };

  @Test
  void defersMidCompileServiceDescriptorUntilProviderClassExists(@TempDir final Path tempDir) throws Exception {
    final var instrumentation = mock(Instrumentation.class);
    when(instrumentation.getAllLoadedClasses()).thenReturn(new Class<?>[0]);

    final var rebindLatch = new CountDownLatch(1);
    final var rebinds = new AtomicInteger();
    final var reloader = new Reloader(
        instrumentation,
        List.of(tempDir),
        ClassWatcherTest.class.getClassLoader(),
        () -> {},
        () -> {
          rebinds.incrementAndGet();
          rebindLatch.countDown();
        }
    );

    final var watcherThread = Thread.ofPlatform()
        .daemon()
        .start(new ClassWatcher(List.of(tempDir), reloader));

    try {
      Thread.sleep(150L);

      final var serviceFile = tempDir.resolve("META-INF/services/cc.asylum.iridium.validation.ValidationRegistrar");
      Files.createDirectories(serviceFile.getParent());
      Files.writeString(serviceFile, "com.example.gen.validation.ValidationRegistrarGenerated\n");

      // Wait longer than the debounce window; reload must remain deferred while class is missing.
      Thread.sleep(600L);
      assertEquals(0, rebinds.get());

      final var providerClass = tempDir.resolve("com/example/gen/validation/ValidationRegistrarGenerated.class");
      Files.createDirectories(providerClass.getParent());
      Files.write(providerClass, VALID_CLASS_BYTES);

      assertTrue(rebindLatch.await(5, TimeUnit.SECONDS));
      assertEquals(1, rebinds.get());
      assertTrue(watcherThread.isAlive());
    } finally {
      watcherThread.interrupt();
      watcherThread.join(2_000L);
    }
  }

  @Test
  void survivesServiceConfigurationErrorAndContinuesReloading(@TempDir final Path tempDir) throws Exception {
    final var instrumentation = mock(Instrumentation.class);
    when(instrumentation.getAllLoadedClasses()).thenReturn(new Class<?>[0]);

    final var attempts = new AtomicInteger();
    final var recovered = new CountDownLatch(1);
    final var reloader = new Reloader(
        instrumentation,
        List.of(tempDir),
        ClassWatcherTest.class.getClassLoader(),
        () -> {},
        () -> {
          if (attempts.incrementAndGet() == 1) {
            throw new ServiceConfigurationError("transient missing provider");
          }
          recovered.countDown();
        }
    );

    final var watcherThread = Thread.ofPlatform()
        .daemon()
        .start(new ClassWatcher(List.of(tempDir), reloader));

    try {
      Thread.sleep(150L);

      final var genDir = Files.createDirectories(tempDir.resolve("com/example/gen/web"));
      Files.write(
          genDir.resolve("WebRegistrarGenerated.class"),
          TestClassBytes.generated("com.example.gen.web.WebRegistrarGenerated")
      );

      final long deadline = System.currentTimeMillis() + 5_000L;
      while (attempts.get() < 1 && System.currentTimeMillis() < deadline) {
        Thread.sleep(50L);
      }
      assertEquals(1, attempts.get());
      assertTrue(watcherThread.isAlive());

      // Touch a newer timestamp to trigger a second reload after the Error.
      final var second = genDir.resolve("BeanRegistrarGenerated.class");
      Files.write(second, TestClassBytes.generated("com.example.gen.web.BeanRegistrarGenerated"));

      assertTrue(recovered.await(5, TimeUnit.SECONDS));
      assertEquals(2, attempts.get());
      assertTrue(watcherThread.isAlive());
    } finally {
      watcherThread.interrupt();
      watcherThread.join(2_000L);
    }
  }
}
