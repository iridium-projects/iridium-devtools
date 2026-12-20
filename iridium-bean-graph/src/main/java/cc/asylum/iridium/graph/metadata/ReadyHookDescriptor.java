package cc.asylum.iridium.graph.metadata;

import cc.asylum.iridium.serialization.Serializable;

import java.util.List;

/**
 * Compile-time descriptor of an {@code onReady} hook and its bean references.
 *
 * @param dependencies dependencies referenced by the hook
 */
@Serializable(Serializable.Format.JSON)
public record ReadyHookDescriptor(
    List<BeanDependencyDescriptor> dependencies
) {
  /**
   * Normalizes list fields to immutable lists.
   */
  public ReadyHookDescriptor {
    dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
  }
}
