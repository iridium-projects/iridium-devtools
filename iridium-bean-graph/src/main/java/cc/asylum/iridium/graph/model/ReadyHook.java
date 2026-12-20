package cc.asylum.iridium.graph.model;

import cc.asylum.iridium.serialization.Serializable;

import java.util.List;

/**
 * An {@code onReady} hook and the beans it references.
 *
 * @param registrar registrar class that registered the hook
 * @param source classpath entry containing the registrar
 * @param referencedBeans beans referenced by the hook
 */
@Serializable(Serializable.Format.JSON)
public record ReadyHook(
    String registrar,
    String source,
    List<BeanDependency> referencedBeans
) {
}
