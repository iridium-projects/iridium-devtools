package cc.asylum.iridium.graph.metadata;

import cc.asylum.iridium.serialization.Serializable;

import java.util.List;

/**
 * Compile-time descriptor of a bean emitted by a module's registrar.
 *
 * @param name bean name in the pool
 * @param type fully-qualified declared bean type
 * @param kind bean creation kind (e.g. {@code component}, {@code factory}, {@code config})
 * @param supertypes transitive supertypes assignable to this bean
 * @param dependencies dependencies declared by this bean
 */
@Serializable(Serializable.Format.JSON)
public record BeanDescriptor(
    String name,
    String type,
    String kind,
    List<String> supertypes,
    List<BeanDependencyDescriptor> dependencies
) {
  /**
   * Normalizes list fields to immutable lists.
   */
  public BeanDescriptor {
    supertypes = supertypes == null ? List.of() : List.copyOf(supertypes);
    dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
  }
}
