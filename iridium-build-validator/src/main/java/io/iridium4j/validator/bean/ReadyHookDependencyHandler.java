package io.iridium4j.validator.bean;

import io.iridium4j.core.component.Component;
import io.iridium4j.graph.model.BeanDependency;
import io.iridium4j.graph.model.ReadyHook;
import io.iridium4j.validator.model.Severity;
import io.iridium4j.validator.model.ValidationCategory;
import io.iridium4j.validator.model.ValidationIssue;
import io.iridium4j.validator.rule.TypedValidationHandler;
import io.iridium4j.validator.rule.ValidationCollector;

/**
 * Reports missing and ambiguous bean references inside {@code onReady} hooks.
 */
@Component
public final class ReadyHookDependencyHandler implements TypedValidationHandler<BeanValidationCase> {

  @Override
  public Class<BeanValidationCase> caseType() {
    return BeanValidationCase.class;
  }

  @Override
  public void validate(final BeanValidationCase validationCase, final ValidationCollector collector) {
    for (final ReadyHook hook : validationCase.graph().readyHooks()) {
      hook.referencedBeans().forEach(ref -> this.validateReference(hook, ref, collector));
    }
  }

  private void validateReference(
    final ReadyHook hook,
    final BeanDependency ref,
    final ValidationCollector collector
  ) {
    switch (ref.status()) {
      case MISSING -> this.reportMissing(hook, ref, collector);
      case AMBIGUOUS -> this.reportAmbiguous(hook, ref, collector);
      default -> {
        // Resolved or optional-empty references need no issue.
      }
    }
  }

  private void reportMissing(
    final ReadyHook hook,
    final BeanDependency ref,
    final ValidationCollector collector
  ) {
    final var message = String.format(
      "Ready hook in '%s' requires missing dependency of type '%s'",
      hook.registrar(),
      ref.requestedType()
    );
    final var hint = String.format("Register a bean providing '%s'.", ref.requestedType());

    collector.add(new ValidationIssue(
      Severity.ERROR,
      ValidationCategory.BEAN,
      ValidationIssue.Code.BEAN_MISSING_DEPENDENCY,
      message,
      hook.registrar(),
      hint
    ));
  }

  private void reportAmbiguous(
    final ReadyHook hook,
    final BeanDependency ref,
    final ValidationCollector collector
  ) {
    final var message = String.format(
      "Ready hook in '%s' has ambiguous dependency '%s' matching: %s",
      hook.registrar(),
      ref.requestedType(),
      String.join(", ", ref.resolvedBeans())
    );
    final var hint = String.format("Ensure only one bean matches '%s'.", ref.requestedType());

    collector.add(new ValidationIssue(
      Severity.ERROR,
      ValidationCategory.BEAN,
      ValidationIssue.Code.BEAN_AMBIGUOUS_DEPENDENCY,
      message,
      hook.registrar(),
      hint
    ));
  }
}
