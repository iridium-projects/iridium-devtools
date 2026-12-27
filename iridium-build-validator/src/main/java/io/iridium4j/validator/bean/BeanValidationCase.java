package io.iridium4j.validator.bean;

import io.iridium4j.graph.model.BeanGraph;
import io.iridium4j.validator.model.ValidationCategory;
import io.iridium4j.validator.rule.ValidationCase;
import io.iridium4j.validator.scan.DuplicateRegistrar;

import java.util.List;

/**
 * Validation case containing the assembled {@link BeanGraph} across the
 * application, its dependencies, runtime built-in beans, and any colliding
 * Iridium service provider classes discovered on the classpath.
 *
 * @param graph               assembled bean dependency graph
 * @param duplicateRegistrars colliding {@code META-INF/services/io.iridium4j.*} provider classes
 */
public record BeanValidationCase(
  BeanGraph graph,
  List<DuplicateRegistrar> duplicateRegistrars
) implements ValidationCase {

  /**
   * Normalizes the duplicate registrars list to an immutable list.
   */
  public BeanValidationCase {
    duplicateRegistrars = duplicateRegistrars == null ? List.of() : List.copyOf(duplicateRegistrars);
  }

  /**
   * Convenience constructor when no duplicate registrar findings are present.
   *
   * @param graph assembled bean dependency graph
   */
  public BeanValidationCase(final BeanGraph graph) {
    this(graph, List.of());
  }

  @Override
  public ValidationCategory category() {
    return ValidationCategory.BEAN;
  }

  @Override
  public int baseCheckedCount() {
    return graph.summary().beanCount();
  }
}
