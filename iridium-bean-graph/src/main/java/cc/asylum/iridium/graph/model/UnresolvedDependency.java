package cc.asylum.iridium.graph.model;

import cc.asylum.iridium.serialization.Serializable;

import java.util.List;

/**
 * A missing or ambiguous bean dependency.
 *
 * @param bean dependent bean name
 * @param lookup lookup strategy
 * @param requestedType requested bean type
 * @param status {@link DependencyStatus#MISSING} or {@link DependencyStatus#AMBIGUOUS}
 * @param candidates candidate bean names (empty for missing, matching names for ambiguous)
 */
@Serializable(Serializable.Format.JSON)
public record UnresolvedDependency(
    String bean,
    BeanLookupKind lookup,
    String requestedType,
    DependencyStatus status,
    List<String> candidates
) {
}
