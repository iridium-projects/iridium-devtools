package io.iridium4j.reloading;

import java.lang.classfile.Attributes;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.attribute.RuntimeVisibleAnnotationsAttribute;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import io.iridium4j.core.util.PathUtils;

/**
 * Classifies changed class bytecode and resource paths to decide whether a reload
 * batch requires a JVM restart, a wiring rebind, or can be ignored.
 */
final class ChangeClassifier {

  private static final String GENERATED_ANNOTATION_DESCRIPTOR = "Lio/iridium4j/codegen/Generated;";
  private static final String SERVICES_PREFIX = "META-INF/services/";
  private static final List<String> IGNORED_METADATA_PREFIXES = List.of(
      "META-INF/iridium/",
      "META-INF/gradle/"
  );

  private ChangeClassifier() {
  }

  /**
   * Determines whether the given class bytecode carries the runtime-visible {@code @Generated} annotation.
   *
   * @param classBytes compiled class bytecode to inspect
   * @return {@code true} if the class is annotated with {@code io.iridium4j.codegen.Generated}
   */
  static boolean isGeneratedClass(final byte[] classBytes) {
    if (classBytes == null || classBytes.length == 0) {
      return false;
    }

    try {
      final ClassModel model = ClassFile.of().parse(classBytes);

      return model.findAttribute(Attributes.runtimeVisibleAnnotations())
          .map(RuntimeVisibleAnnotationsAttribute::annotations)
          .stream()
          .flatMap(List::stream)
          .anyMatch(annotation -> GENERATED_ANNOTATION_DESCRIPTOR.equals(annotation.className().stringValue()));
    } catch (final IllegalArgumentException ignored) {
      return false;
    }
  }

  /**
   * Determines whether any changed resource path requires a full JVM restart rather than hot reloading.
   *
   * @param resources changed resource paths relative to their watched root
   * @return {@code true} if any resource is neither a service descriptor nor ignored build metadata
   */
  static boolean requiresRestart(final Set<Path> resources) {
    return resources.stream()
        .anyMatch(path -> !isServiceDescriptor(path) && !isBuildMetadata(path));
  }

  /**
   * Checks whether any path in the changed resource set is a {@code META-INF/services/} descriptor.
   *
   * @param resources changed resource paths relative to their watched root
   * @return {@code true} if at least one service descriptor is present
   */
  static boolean hasServiceDescriptor(final Set<Path> resources) {
    return resources.stream().anyMatch(ChangeClassifier::isServiceDescriptor);
  }

  /**
   * Checks whether the given resource path resides under {@code META-INF/services/}.
   *
   * @param path resource path to test
   * @return {@code true} if {@code path} is a service descriptor
   */
  static boolean isServiceDescriptor(final Path path) {
    return matchesPrefix(path, SERVICES_PREFIX);
  }

  /**
   * Checks whether the given resource path is ignored build metadata (such as {@code META-INF/iridium/}
   * or {@code META-INF/gradle/}).
   *
   * @param path resource path to test
   * @return {@code true} if {@code path} is ignored build metadata
   */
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
