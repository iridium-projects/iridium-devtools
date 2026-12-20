package cc.asylum.iridium.graph.metadata;

/**
 * Pairs a module's {@link ModuleBeanMetadata} with the classpath location
 * (JAR filename or classes directory) it was loaded from.
 *
 * @param metadata the module's bean graph metadata
 * @param source the originating JAR filename or directory path
 */
public record ModuleBeanSource(
    ModuleBeanMetadata metadata,
    String source
) {
}
