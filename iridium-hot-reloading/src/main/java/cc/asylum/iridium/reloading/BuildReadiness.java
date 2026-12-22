package cc.asylum.iridium.reloading;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Verifies that compiled class files and {@code META-INF/services} descriptors
 * under the watched output directories are complete before hot-reloading.
 */
final class BuildReadiness {

  private static final int MIN_CLASS_FILE_BYTES = 10;

  private BuildReadiness() {
  }

  static boolean isValidClassBytes(final byte[] bytes) {
    return bytes != null
        && bytes.length >= MIN_CLASS_FILE_BYTES
        && hasClassMagic(bytes);
  }

  static boolean isValidClassFile(final Path file) {
    if (!Files.isRegularFile(file)) {
      return false;
    }

    try {
      if (Files.size(file) < MIN_CLASS_FILE_BYTES) {
        return false;
      }

      final byte[] header = new byte[4];
      try (final InputStream in = Files.newInputStream(file)) {
        int offset = 0;
        while (offset < header.length) {
          final int read = in.read(header, offset, header.length - offset);
          if (read < 0) {
            return false;
          }
          offset += read;
        }
      }

      return hasClassMagic(header);
    } catch (final IOException ignored) {
      return false;
    }
  }

  static Optional<String> checkServices(final List<Path> watchRoots, final ClassLoader classLoader) {
    for (final Path root : watchRoots) {
      final Path servicesDir = root.resolve("META-INF/services");
      if (!Files.isDirectory(servicesDir)) {
        continue;
      }

      try (final var stream = Files.list(servicesDir)) {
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
    return (bytes[0] & 0xFF) == 0xCA
        && (bytes[1] & 0xFF) == 0xFE
        && (bytes[2] & 0xFF) == 0xBA
        && (bytes[3] & 0xFF) == 0xBE;
  }
}
