package cc.asylum.iridium.validator.config;

import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.validator.model.Severity;
import cc.asylum.iridium.validator.model.ValidationCategory;
import cc.asylum.iridium.validator.model.ValidationIssue;
import cc.asylum.iridium.validator.rule.TypedValidationHandler;
import cc.asylum.iridium.validator.rule.ValidationCollector;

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
