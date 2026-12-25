package io.iridium4j.graph.model;

import io.iridium4j.serialization.Serializable;

/**
 * Information about a discovered {@code BeanRegistrar} module.
 *
 * @param className fully qualified registrar class name
 * @param source classpath entry (JAR name or directory path)
 */
@Serializable(Serializable.Format.JSON)
public record RegistrarInfo(String className, String source) {
}
