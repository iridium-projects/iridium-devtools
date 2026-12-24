package cc.asylum.iridium.validator.bean;

import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.validator.model.Severity;
import cc.asylum.iridium.validator.model.ValidationCategory;
import cc.asylum.iridium.validator.model.ValidationIssue;
import cc.asylum.iridium.validator.rule.TypedValidationHandler;
import cc.asylum.iridium.validator.rule.ValidationCollector;

import java.util.List;

/**
 * Reports circular bean dependency cycles detected in the bean graph.
 */
@Component
public final class CircularDependencyHandler implements TypedValidationHandler<BeanValidationCase> {

  @Override
  public Class<BeanValidationCase> caseType() {
    return BeanValidationCase.class;
  }

  @Override
  public void validate(final BeanValidationCase validationCase, final ValidationCollector collector) {
    for (final List<String> cycle : validationCase.graph().cycles()) {
      final var message = String.format("Circular bean dependency detected: %s", String.join(" -> ", cycle));
      final var hint = "Break the cycle by extracting a shared collaborator or decoupling with events.";

      collector.add(new ValidationIssue(
        Severity.ERROR,
        ValidationCategory.BEAN,
        ValidationIssue.Code.BEAN_CIRCULAR_DEPENDENCY,
        message,
        cycle.isEmpty() ? "bean-graph" : cycle.getFirst(),
        hint
      ));
    }
  }
}
