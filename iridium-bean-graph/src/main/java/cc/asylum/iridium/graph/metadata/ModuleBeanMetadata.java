package cc.asylum.iridium.graph.metadata;

import cc.asylum.iridium.serialization.Serializable;

import java.util.List;

/**
 * Per-module bean graph metadata written to {@code META-INF/iridium/bean-graph.json}
 * during annotation processing.
 *
 * @param registrar fully-qualified class name of the generated bean registrar
 * @param beans bean descriptors registered by the module
 * @param readyHooks ready hooks registered by the module
 */
@Serializable(Serializable.Format.JSON)
public record ModuleBeanMetadata(
    String registrar,
    List<BeanDescriptor> beans,
    List<ReadyHookDescriptor> readyHooks
) {
  /**
   * Normalizes list fields to immutable lists.
   */
  public ModuleBeanMetadata {
    beans = beans == null ? List.of() : List.copyOf(beans);
    readyHooks = readyHooks == null ? List.of() : List.copyOf(readyHooks);
  }
}
