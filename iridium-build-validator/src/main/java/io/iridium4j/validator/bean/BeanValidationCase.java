package io.iridium4j.validator.bean;

import io.iridium4j.graph.model.BeanGraph;
import io.iridium4j.validator.model.ValidationCategory;
import io.iridium4j.validator.rule.ValidationCase;

/**
 * Validation case containing the assembled {@link BeanGraph} across the
 * application, its dependencies, and runtime built-in beans.
 *
 * @param graph assembled bean dependency graph
 */
public record BeanValidationCase(BeanGraph graph) implements ValidationCase {

  @Override
  public ValidationCategory category() {
    return ValidationCategory.BEAN;
  }

  @Override
  public int baseCheckedCount() {
    return graph.summary().beanCount();
  }
}
