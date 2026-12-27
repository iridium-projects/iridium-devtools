package io.iridium4j.validator.scan;

import java.util.List;

/**
 * An Iridium {@code META-INF/services/io.iridium4j.*} service provider or
 * generated registrar class discovered in multiple classpath locations.
 *
 * @param className fully qualified provider class name
 * @param sources   classpath entries providing {@code className}
 */
public record DuplicateRegistrar(
  String className,
  List<String> sources
) {
  /**
   * Normalizes the sources list to an immutable list.
   */
  public DuplicateRegistrar {
    sources = sources == null ? List.of() : List.copyOf(sources);
  }
}
