package io.iridium4j.validator.config;

import io.iridium4j.core.component.Component;
import io.iridium4j.validator.model.Severity;
import io.iridium4j.validator.model.ValidationCategory;
import io.iridium4j.validator.model.ValidationIssue;
import io.iridium4j.validator.rule.TypedValidationHandler;
import io.iridium4j.validator.rule.ValidationCollector;

/**
 * Reports configuration loading failures (such as malformed YAML or invalid
 * profile names).
 */
@Component
public final class ConfigLoadErrorHandler implements TypedValidationHandler<ConfigValidationCase> {

  @Override
  public Class<ConfigValidationCase> caseType() {
    return ConfigValidationCase.class;
  }

  @Override
  public void validate(final ConfigValidationCase validationCase, final ValidationCollector collector) {
    validationCase.sources().ifErr(error -> {
      final var message = String.format("Failed to load configuration sources: %s", error.message());
      final var hint = "Fix syntax errors or invalid profile names in your configuration files.";

      collector.add(new ValidationIssue(
        Severity.ERROR,
        ValidationCategory.CONFIG,
        ValidationIssue.Code.CONFIG_LOAD_FAILED,
        message,
        "application.{properties,yaml,yml}",
        hint
      ));
    });
  }
}
