package cc.asylum.iridium.graph.model;

import cc.asylum.iridium.serialization.Serializable;

import java.util.List;

/**
 * A single bean node in the graph.
 *
 * @param name registered bean name
 * @param type fully qualified declared bean type
 * @param simpleName simple class name
 * @param packageName package name (empty for default package)
 * @param kind creation kind ({@code component}, {@code factory}, {@code config}, {@code shutdownHook}, {@code custom})
 * @param registrar fully qualified registrar class that registered this bean
 * @param source classpath entry containing the registrar
 * @param supertypes transitive superclasses (excluding {@link Object}) and implemented interfaces
 * @param dependencies outgoing bean dependencies
 * @param dependents bean names that depend on this bean
 */
@Serializable(Serializable.Format.JSON)
public record BeanNode(
    String name,
    String type,
    String simpleName,
    String packageName,
    String kind,
    String registrar,
    String source,
    List<String> supertypes,
    List<BeanDependency> dependencies,
    List<String> dependents
) {
}
