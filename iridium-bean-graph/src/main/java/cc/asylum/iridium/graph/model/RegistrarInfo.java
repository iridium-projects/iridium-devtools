package cc.asylum.iridium.graph.model;

import cc.asylum.iridium.serialization.Serializable;

/**
 * Information about a discovered {@code BeanRegistrar} module.
 *
 * @param className fully qualified registrar class name
 * @param source classpath entry (JAR name or directory path)
 */
@Serializable(Serializable.Format.JSON)
public record RegistrarInfo(String className, String source) {
}
