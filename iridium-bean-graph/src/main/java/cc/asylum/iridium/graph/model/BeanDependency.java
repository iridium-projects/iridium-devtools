package cc.asylum.iridium.graph.model;

import cc.asylum.iridium.serialization.Serializable;

import java.util.List;

/**
 * A resolved or unresolved dependency declared by a bean or ready hook.
 *
 * @param lookup lookup strategy
 * @param requestedType requested bean type
 * @param resolvedBeans names of matching beans in the graph
 * @param status resolution outcome
 */
@Serializable(Serializable.Format.JSON)
public record BeanDependency(
    BeanLookupKind lookup,
    String requestedType,
    List<String> resolvedBeans,
    DependencyStatus status
) {
}
