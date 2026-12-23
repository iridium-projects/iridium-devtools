package cc.asylum.iridium.reloading;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import cc.asylum.iridium.core.util.PathUtils;
import cc.asylum.iridium.core.util.StringUtils;

/**
 * Classifies changed class names and resource paths to decide whether a reload
 * batch requires a JVM restart, a wiring rebind, or can be ignored.
 */
final class ChangeClassifier {

  private static final String SERVICES_PREFIX = "META-INF/services/";
  private static final List<String> IGNORED_METADATA_PREFIXES = List.of(
      "META-INF/iridium/",
      "META-INF/gradle/"
  );

  private ChangeClassifier() {
  }

  static boolean isGeneratedClass(final String binaryName) {
    final String simpleName = StringUtils.simpleName(binaryName);
    return simpleName != null && (
        simpleName.endsWith("RegistrarGenerated")
            || simpleName.contains("RegistrarGenerated$")
            || simpleName.endsWith("Validator")
    );
  }

  static boolean requiresRestart(final Set<Path> resources) {
    return resources.stream()
        .anyMatch(path -> !isServiceDescriptor(path) && !isBuildMetadata(path));
  }

  static boolean hasServiceDescriptor(final Set<Path> resources) {
    return resources.stream().anyMatch(ChangeClassifier::isServiceDescriptor);
  }

  static boolean isServiceDescriptor(final Path path) {
    return matchesPrefix(path, SERVICES_PREFIX);
  }

  static boolean isBuildMetadata(final Path path) {
    return IGNORED_METADATA_PREFIXES.stream()
        .anyMatch(prefix -> matchesPrefix(path, prefix));
  }

  private static boolean matchesPrefix(final Path path, final String prefix) {
    final String normalized = PathUtils.toUnixPath(path);
    return normalized != null
        && (normalized.startsWith(prefix) || normalized.contains("/" + prefix));
  }
}
