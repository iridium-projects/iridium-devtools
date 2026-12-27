package io.iridium4j.reloading;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Verifies that compiled class files and {@code META-INF/services} descriptors
 * under the watched output directories are complete before hot-reloading.
 */
final class BuildReadiness {

  private static final int MIN_CLASS_FILE_BYTES = 10;
  private static final byte[] CLASS_MAGIC = {(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE};
  private static final String SERVICES_DIR = "META-INF/services";

  private BuildReadiness() {
  }

  /**
   * Checks whether the given byte array represents a complete class file header with the JVM magic prefix.
   *
   * @param bytes raw class file bytes to validate
   * @return {@code true} if {@code bytes} is non-null, meets the minimum class length, and starts with {@code 0xCAFEBABE}
   */
  static boolean isValidClassBytes(final byte[] bytes) {
    return bytes != null
        && bytes.length >= MIN_CLASS_FILE_BYTES
        && hasClassMagic(bytes);
  }

  /**
   * Checks whether the given path refers to an existing regular file with a valid class file header.
   *
   * @param file path to the compiled class file to check
   * @return {@code true} if the file is readable, meets the minimum class length, and starts with {@code 0xCAFEBABE}
   */
  static boolean isValidClassFile(final Path file) {
    if (!Files.isRegularFile(file)) {
      return false;
    }

    try {
      if (Files.size(file) < MIN_CLASS_FILE_BYTES) {
        return false;
      }

      try (InputStream in = Files.newInputStream(file)) {
        final byte[] header = in.readNBytes(CLASS_MAGIC.length);
        return header.length == CLASS_MAGIC.length && hasClassMagic(header);
      }
    } catch (final IOException ignored) {
      return false;
    }
  }

  /**
   * Verifies that all {@code META-INF/services} descriptors under the watched roots are non-empty
   * and that every declared service provider class is present and valid.
   *
   * @param watchRoots  watched build output root directories
   * @param classLoader class loader used to resolve providers outside the watched roots, or {@code null}
   * @return an {@link Optional} describing the first readiness issue found, or empty if all services are ready
   */
  static Optional<String> checkServices(final List<Path> watchRoots, final ClassLoader classLoader) {
    for (final Path root : watchRoots) {
      final Path servicesDir = root.resolve(SERVICES_DIR);
      if (!Files.isDirectory(servicesDir)) {
        continue;
      }

      try (Stream<Path> stream = Files.list(servicesDir)) {
        for (final Path serviceFile : stream.filter(Files::isRegularFile).toList()) {
          final Optional<String> issue = checkServiceFile(serviceFile, watchRoots, classLoader);
          if (issue.isPresent()) {
            return issue;
          }
        }
      } catch (final IOException ignored) {
        return Optional.of("unreadable service descriptors under " + servicesDir);
      }
    }

    return Optional.empty();
  }

  private static Optional<String> checkServiceFile(
      final Path serviceFile,
      final List<Path> watchRoots,
      final ClassLoader classLoader
  ) throws IOException {
    if (Files.size(serviceFile) == 0L) {
      return Optional.of("empty service descriptor " + serviceFile.getFileName());
    }

    for (final String rawLine : Files.readAllLines(serviceFile, StandardCharsets.UTF_8)) {
      final String provider = stripComment(rawLine).trim();
      if (provider.isEmpty()) {
        continue;
      }

      final Optional<String> issue = checkProvider(provider, watchRoots, classLoader);
      if (issue.isPresent()) {
        return issue;
      }
    }

    return Optional.empty();
  }

  private static Optional<String> checkProvider(
      final String provider,
      final List<Path> watchRoots,
      final ClassLoader classLoader
  ) {
    final String relativeClassPath = provider.replace('.', '/') + ".class";

    for (final Path root : watchRoots) {
      final Path candidate = root.resolve(relativeClassPath);
      if (Files.exists(candidate)) {
        return isValidClassFile(candidate)
            ? Optional.empty()
            : Optional.of("incomplete service provider class " + provider);
      }
    }

    if (classLoader != null) {
      final URL resource = classLoader.getResource(relativeClassPath);
      if (resource != null && !isInsideWatchRoots(resource, watchRoots)) {
        return Optional.empty();
      }
    }

    return Optional.of("missing service provider class " + provider);
  }

  private static boolean isInsideWatchRoots(final URL resource, final List<Path> watchRoots) {
    if (!"file".equalsIgnoreCase(resource.getProtocol())) {
      return false;
    }

    final Path resourcePath;
    try {
      resourcePath = Path.of(resource.toURI()).toAbsolutePath().normalize();
    } catch (final URISyntaxException | IllegalArgumentException ignored) {
      return false;
    }

    for (final Path root : watchRoots) {
      if (resourcePath.startsWith(root.toAbsolutePath().normalize())) {
        return true;
      }
    }

    return false;
  }

  private static String stripComment(final String line) {
    final int hash = line.indexOf('#');
    return hash >= 0 ? line.substring(0, hash) : line;
  }

  private static boolean hasClassMagic(final byte[] bytes) {
    return Arrays.equals(bytes, 0, CLASS_MAGIC.length, CLASS_MAGIC, 0, CLASS_MAGIC.length);
  }
}
