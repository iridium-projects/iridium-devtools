package io.iridium4j.graph.metadata;

import io.iridium4j.graph.model.BeanLookupKind;

import io.iridium4j.serialization.Serializable;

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
