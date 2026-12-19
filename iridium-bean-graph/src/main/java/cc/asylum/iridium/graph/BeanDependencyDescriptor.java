package cc.asylum.iridium.graph;

import cc.asylum.iridium.serialization.Serializable;

/**
 * Compile-time descriptor of a single dependency declared by a bean or ready hook.
 *
 * @param lookup lookup strategy
 * @param type fully-qualified requested bean type
 */
@Serializable(Serializable.Format.JSON)
public record BeanDependencyDescriptor(
    BeanLookupKind lookup,
    String type
) {
}
