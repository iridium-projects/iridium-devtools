package cc.asylum.iridium.graph.model;

import cc.asylum.iridium.serialization.Serializable;

import java.util.List;

/**
 * High-level summary metrics for the bean graph.
 *
 * @param beanCount total number of beans
 * @param edgeCount total number of dependency edges
 * @param registrarCount number of discovered registrars
 * @param readyHookCount number of {@code onReady} hooks
 * @param cycleCount number of detected dependency cycles
 * @param unresolvedCount number of missing or ambiguous dependencies
 * @param rootBeans beans that no other bean depends on
 * @param leafBeans beans that have no outgoing bean dependencies
 */
@Serializable(Serializable.Format.JSON)
public record GraphSummary(
    int beanCount,
    int edgeCount,
    int registrarCount,
    int readyHookCount,
    int cycleCount,
    int unresolvedCount,
    List<String> rootBeans,
    List<String> leafBeans
) {
}
