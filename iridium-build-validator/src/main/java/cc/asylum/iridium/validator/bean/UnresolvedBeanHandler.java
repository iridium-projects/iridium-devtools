package cc.asylum.iridium.validator.bean;

import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.graph.model.UnresolvedDependency;
import cc.asylum.iridium.validator.model.Severity;
import cc.asylum.iridium.validator.model.ValidationCategory;
import cc.asylum.iridium.validator.model.ValidationIssue;
import cc.asylum.iridium.validator.rule.TypedValidationHandler;
import cc.asylum.iridium.validator.rule.ValidationCollector;

/**
 * Reports missing and ambiguous bean constructor dependencies.
 */
@Component
public final class UnresolvedBeanHandler implements TypedValidationHandler<BeanValidationCase> {

  @Override
  public Class<BeanValidationCase> caseType() {
    return BeanValidationCase.class;
  }

  @Override
  public void validate(final BeanValidationCase validationCase, final ValidationCollector collector) {
    for (final UnresolvedDependency unresolved : validationCase.graph().unresolved()) {
      this.report(unresolved, collector);
    }
  }

  private void report(final UnresolvedDependency unresolved, final ValidationCollector collector) {
    switch (unresolved.status()) {
      case MISSING -> this.reportMissing(unresolved, collector);
      case AMBIGUOUS -> this.reportAmbiguous(unresolved, collector);
      default -> {
        // Resolved or optional-empty dependencies need no issue.
      }
    }
  }

  private void reportMissing(final UnresolvedDependency unresolved, final ValidationCollector collector) {
    final var message = String.format(
      "Bean '%s' requires missing dependency of type '%s'",
      unresolved.bean(),
      unresolved.requestedType()
    );
    final var hint = String.format(
      "Register a @Component, @Bean, or @ConfigurationProperties providing '%s'.",
      unresolved.requestedType()
    );

    collector.add(new ValidationIssue(
      Severity.ERROR,
      ValidationCategory.BEAN,
      ValidationIssue.Code.BEAN_MISSING_DEPENDENCY,
      message,
      unresolved.bean(),
      hint
    ));
  }

  private void reportAmbiguous(final UnresolvedDependency unresolved, final ValidationCollector collector) {
    final var message = String.format(
      "Bean '%s' has ambiguous dependency '%s' matching: %s",
      unresolved.bean(),
      unresolved.requestedType(),
      String.join(", ", unresolved.candidates())
    );
    final var hint = String.format(
      "Ensure only one bean matches '%s' or inject List<T>.",
      unresolved.requestedType()
    );

    collector.add(new ValidationIssue(
      Severity.ERROR,
      ValidationCategory.BEAN,
      ValidationIssue.Code.BEAN_AMBIGUOUS_DEPENDENCY,
      message,
      unresolved.bean(),
      hint
    ));
  }
}
