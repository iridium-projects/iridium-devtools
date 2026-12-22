package cc.asylum.iridium.reloading;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuildReadinessTest {

  private static final byte[] VALID_CLASS_BYTES = new byte[] {
      (byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE,
      0x00, 0x00, 0x00, 0x45, 0x00, 0x00
  };

  @Test
  void validatesClassMagicAndMinimumLength(@TempDir final Path tempDir) throws Exception {
    assertFalse(BuildReadiness.isValidClassBytes(null));
    assertFalse(BuildReadiness.isValidClassBytes(new byte[] {1, 2, 3}));
    assertFalse(BuildReadiness.isValidClassBytes(new byte[] {1, 2, 3, 4, 5, 6, 7, 8, 9, 10}));
    assertTrue(BuildReadiness.isValidClassBytes(VALID_CLASS_BYTES));

    final var bad = Files.write(tempDir.resolve("Bad.class"), new byte[] {1, 2, 3, 4, 5, 6, 7, 8, 9, 10});
    final var good = Files.write(tempDir.resolve("Good.class"), VALID_CLASS_BYTES);

    assertFalse(BuildReadiness.isValidClassFile(tempDir.resolve("Missing.class")));
    assertFalse(BuildReadiness.isValidClassFile(bad));
    assertTrue(BuildReadiness.isValidClassFile(good));
  }

  @Test
  void checksServiceDescriptorsCommentsAndProviderAvailability(@TempDir final Path tempDir) throws Exception {
    final var servicesDir = Files.createDirectories(tempDir.resolve("META-INF/services"));
    final var descriptor = servicesDir.resolve("com.example.Spi");

    // Empty descriptor -> not ready
    Files.writeString(descriptor, "");
    assertTrue(BuildReadiness.checkServices(List.of(tempDir), BuildReadinessTest.class.getClassLoader()).isPresent());

    // Missing local provider -> not ready
    Files.writeString(descriptor, "# comment\n\ncom.example.Impl # inline comment\n");
    assertTrue(BuildReadiness.checkServices(List.of(tempDir), BuildReadinessTest.class.getClassLoader()).isPresent());

    // Truncated local provider -> not ready
    final var implFile = tempDir.resolve("com/example/Impl.class");
    Files.createDirectories(implFile.getParent());
    Files.write(implFile, new byte[] {1, 2, 3});
    assertTrue(BuildReadiness.checkServices(List.of(tempDir), BuildReadinessTest.class.getClassLoader()).isPresent());

    // Valid local provider -> ready
    Files.write(implFile, VALID_CLASS_BYTES);
    assertTrue(BuildReadiness.checkServices(List.of(tempDir), BuildReadinessTest.class.getClassLoader()).isEmpty());
  }

  @Test
  void acceptsExternalProvidersOnClasspath(@TempDir final Path tempDir) throws Exception {
    final var servicesDir = Files.createDirectories(tempDir.resolve("META-INF/services"));
    Files.writeString(servicesDir.resolve("java.lang.CharSequence"), "java.lang.String\n");

    assertTrue(BuildReadiness.checkServices(List.of(tempDir), BuildReadinessTest.class.getClassLoader()).isEmpty());
  }
}
