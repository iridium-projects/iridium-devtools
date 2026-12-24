package cc.asylum.iridium.validator.config;

import cc.asylum.iridium.config.schema.ConfigObject;
import cc.asylum.iridium.config.source.Keys;
import cc.asylum.iridium.config.source.Sources;
import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.validator.model.Severity;
import cc.asylum.iridium.validator.model.ValidationCategory;
import cc.asylum.iridium.validator.model.ValidationIssue;
import cc.asylum.iridium.validator.rule.TypedValidationHandler;
import cc.asylum.iridium.validator.rule.ValidationCollector;

import java.util.Locale;
import java.util.Set;

/**
 * Reports missing required nested configuration objects.
 */
@Component
public final class RequiredConfigObjectHandler implements TypedValidationHandler<ConfigValidationCase> {

  private final ConfigConditions conditions;

  /**
   * Creates the handler with an injected {@link ConfigConditions} helper.
   *
   * @param conditions key matching and ignore helper
   */
  public RequiredConfigObjectHandler(final ConfigConditions conditions) {
    this.conditions = conditions;
  }

  @Override
  public Class<ConfigValidationCase> caseType() {
    return ConfigValidationCase.class;
  }

  @Override
  public void validate(final ConfigValidationCase validationCase, final ValidationCollector collector) {
    if (validationCase.sources().isErr()) {
      return;
    }
    final Sources sources = validationCase.sources().unwrap();
    final Set<String> ignored = validationCase.options().ignoredConfigKeys();

    for (final ConfigObject obj : validationCase.schema().objects()) {
      if (this.shouldSkip(obj, sources, ignored)) {
        continue;
      }

      collector.incrementChecked();
      if (sources.present(obj.prefix())) {
        continue;
      }

      this.reportMissing(obj, collector);
    }
  }

  private boolean shouldSkip(
    final ConfigObject obj,
    final Sources sources,
    final Set<String> ignored
  ) {
    return !obj.required()
      || obj.prefix() == null
      || obj.prefix().isEmpty()
      || conditions.isIgnored(obj.prefix(), ignored)
      || !conditions.conditionsMet(sources, obj.conditionalPrefixes());
  }

  private void reportMissing(final ConfigObject obj, final ValidationCollector collector) {
    final String envPrefix = Keys.separate(obj.prefix()).toUpperCase(Locale.ROOT);
    final var message = String.format("Missing required configuration object '%s'", obj.prefix());
    final var hint = String.format(
      "Define keys under '%s.*' in application.yaml/properties or env vars '%s_*'.",
      obj.prefix(),
      envPrefix
    );

    collector.add(new ValidationIssue(
      Severity.ERROR,
      ValidationCategory.CONFIG,
      ValidationIssue.Code.CONFIG_MISSING_OBJECT,
      message,
      obj.owner(),
      hint
    ));
  }
}
