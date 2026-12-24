package cc.asylum.iridium.validator.bean;

import cc.asylum.iridium.graph.model.BeanGraph;
import cc.asylum.iridium.validator.model.ValidationCategory;
import cc.asylum.iridium.validator.rule.ValidationCase;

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
