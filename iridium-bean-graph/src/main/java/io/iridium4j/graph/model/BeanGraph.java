package io.iridium4j.graph.model;

import io.iridium4j.serialization.Serializable;

import java.util.List;

/**
 * Complete bean dependency graph for an Iridium application.
 *
 * @param project the project name
 * @param registrars discovered bean registrars across the classpath
 * @param beans all registered bean nodes
 * @param edges directed dependency edges ({@code from} depends on {@code to})
 * @param readyHooks registered {@code onReady} hooks and the beans they reference
 * @param cycles detected circular dependency paths
 * @param unresolved missing or ambiguous bean dependencies
 * @param duplicates duplicate bean name collisions across modules
 * @param summary high-level graph metrics
 */
@Serializable(Serializable.Format.JSON)
public record BeanGraph(
    String project,
    List<RegistrarInfo> registrars,
    List<BeanNode> beans,
    List<BeanEdge> edges,
    List<ReadyHook> readyHooks,
    List<List<String>> cycles,
    List<UnresolvedDependency> unresolved,
    List<DuplicateBean> duplicates,
    GraphSummary summary
) {
  /**
   * Normalizes the duplicates list to an immutable list.
   */
  public BeanGraph {
    duplicates = duplicates == null ? List.of() : List.copyOf(duplicates);
  }
}
