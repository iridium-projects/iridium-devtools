package io.iridium4j.validator.bean;

import io.iridium4j.core.component.Component;
import io.iridium4j.graph.model.DuplicateBean;
import io.iridium4j.graph.model.DuplicateBeanEntry;
import io.iridium4j.validator.model.Severity;
import io.iridium4j.validator.model.ValidationCategory;
import io.iridium4j.validator.model.ValidationIssue;
import io.iridium4j.validator.rule.TypedValidationHandler;
import io.iridium4j.validator.rule.ValidationCollector;
import io.iridium4j.validator.scan.DuplicateRegistrar;

import java.util.List;

/**
 * Reports duplicate bean name collisions across modules and colliding
 * {@code META-INF/services/io.iridium4j.*} registrar/provider classes.
 */
@Component
public final class DuplicateBeanHandler implements TypedValidationHandler<BeanValidationCase> {

  @Override
  public Class<BeanValidationCase> caseType() {
    return BeanValidationCase.class;
  }

  @Override
  public void validate(final BeanValidationCase validationCase, final ValidationCollector collector) {
    for (final DuplicateBean duplicate : validationCase.graph().duplicates()) {
      this.reportDuplicateBean(duplicate, collector);
    }

    for (final DuplicateRegistrar registrar : validationCase.duplicateRegistrars()) {
      this.reportDuplicateRegistrar(registrar, collector);
    }
  }

  private void reportDuplicateBean(
    final DuplicateBean duplicate,
    final ValidationCollector collector
  ) {
    final List<String> descriptions = duplicate.entries().stream()
      .map(this::formatEntry)
      .toList();
    final var message = String.format(
      "Duplicate bean name '%s' registered multiple times: %s",
      duplicate.name(),
      String.join(", ", descriptions)
    );
    final var hint = String.format(
      "Rename one of the conflicting beans or give it an explicit unique name so '%s' is registered only once.",
      duplicate.name()
    );

    collector.add(new ValidationIssue(
      Severity.ERROR,
      ValidationCategory.BEAN,
      ValidationIssue.Code.BEAN_DUPLICATE_NAME,
      message,
      duplicate.name(),
      hint
    ));
  }

  private void reportDuplicateRegistrar(
    final DuplicateRegistrar registrar,
    final ValidationCollector collector
  ) {
    final var message = String.format(
      "Duplicate Iridium service provider class '%s' found in multiple classpath locations: %s",
      registrar.className(),
      String.join(", ", registrar.sources())
    );
    final var hint = "Ensure each module uses a distinct -Airidium.codegen.module value or unique package prefix so generated registrar classes do not collide.";

    collector.add(new ValidationIssue(
      Severity.ERROR,
      ValidationCategory.BEAN,
      ValidationIssue.Code.BEAN_DUPLICATE_REGISTRAR,
      message,
      registrar.className(),
      hint
    ));
  }

  private String formatEntry(final DuplicateBeanEntry entry) {
    return String.format("%s (%s via %s)", entry.type(), entry.kind(), entry.registrar());
  }
}
