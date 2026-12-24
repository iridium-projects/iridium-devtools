package cc.asylum.iridium.validator.config;

import cc.asylum.iridium.config.schema.ConfigProperty;
import cc.asylum.iridium.config.schema.ConfigValueType;
import cc.asylum.iridium.config.source.Keys;
import cc.asylum.iridium.config.source.Sources;
import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.core.util.StringUtils;
import cc.asylum.iridium.validator.model.Severity;
import cc.asylum.iridium.validator.model.ValidationCategory;
import cc.asylum.iridium.validator.model.ValidationIssue;
import cc.asylum.iridium.validator.rule.TypedValidationHandler;
import cc.asylum.iridium.validator.rule.ValidationCollector;

import java.util.Map;
import java.util.Set;

/**
 * Validates presence and value format for scalar, enum, indexed, list/set, and
 * map configuration properties.
 */
@Component
public final class ConfigPropertyHandler implements TypedValidationHandler<ConfigValidationCase> {

  private final ConfigConditions conditions;
  private final ScalarValueValidator scalarValidator;

  /**
   * Creates the handler with injected collaborators.
   *
   * @param conditions      key matching and ignore helper
   * @param scalarValidator scalar and enum value validator
   */
  public ConfigPropertyHandler(
    final ConfigConditions conditions,
    final ScalarValueValidator scalarValidator
  ) {
    this.conditions = conditions;
    this.scalarValidator = scalarValidator;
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

    for (final ConfigProperty prop : validationCase.schema().properties()) {
      this.validateEntry(sources, prop, ignored, collector);
    }
  }

  private void validateEntry(
    final Sources sources,
    final ConfigProperty prop,
    final Set<String> ignored,
    final ValidationCollector collector
  ) {
    if (!conditions.conditionsMet(sources, prop.conditionalPrefixes())) {
      return;
    }

    if (prop.indexedPrefix() != null) {
      this.validateIndexed(sources, prop, ignored, collector);
      return;
    }

    if (conditions.isIgnored(prop.key(), ignored)) {
      return;
    }

    collector.incrementChecked();
    this.validateProperty(sources, prop, prop.key(), collector);
  }

  private void validateIndexed(
    final Sources sources,
    final ConfigProperty prop,
    final Set<String> ignored,
    final ValidationCollector collector
  ) {
    final String patternKey = String.format("%s.%s", prop.indexedPrefix(), prop.key());
    for (int i = 0; sources.hasIndex(prop.indexedPrefix(), i); i++) {
      final String fullKey = String.format("%s[%d].%s", prop.indexedPrefix(), i, prop.key());
      if (conditions.isIgnored(fullKey, ignored) || conditions.isIgnored(patternKey, ignored)) {
        continue;
      }
      collector.incrementChecked();
      this.validateProperty(sources, prop, fullKey, collector);
    }
  }

  private void validateProperty(
    final Sources sources,
    final ConfigProperty prop,
    final String key,
    final ValidationCollector collector
  ) {
    final ConfigValueType type = prop.valueType();
    if (type == ConfigValueType.LIST || type == ConfigValueType.SET) {
      this.validateList(sources, prop, key, collector);
      return;
    }

    if (type == ConfigValueType.MAP) {
      this.validateMap(sources, prop, key, collector);
      return;
    }

    if (!sources.has(key)) {
      this.reportMissingIfRequired(prop, key, collector);
      return;
    }

    this.validateScalarValue(
      sources.get(key),
      key,
      prop,
      type,
      "value",
      collector
    );
  }

  private void validateList(
    final Sources sources,
    final ConfigProperty prop,
    final String key,
    final ValidationCollector collector
  ) {
    if (prop.itemType() == null) {
      return;
    }

    if (sources.hasIndex(key, 0)) {
      this.validateIndexedList(sources, prop, key, collector);
      return;
    }

    this.validateCsvList(sources.get(key), prop, key, collector);
  }

  private void validateIndexedList(
    final Sources sources,
    final ConfigProperty prop,
    final String key,
    final ValidationCollector collector
  ) {
    for (int i = 0; sources.hasIndex(key, i); i++) {
      final String indexedKey = String.format("%s[%d]", key, i);
      final String raw = sources.get(indexedKey);

      if (raw == null) {
        continue;
      }

      this.validateScalarValue(raw, indexedKey, prop, prop.itemType(), "value", collector);
    }
  }

  private void validateCsvList(
    final String raw,
    final ConfigProperty prop,
    final String key,
    final ValidationCollector collector
  ) {
    if (raw == null || raw.isEmpty()) {
      return;
    }

    for (final String item : StringUtils.split(raw, ',')) {
      this.validateScalarValue(item, key, prop, prop.itemType(), "list item", collector);
    }
  }

  private void validateMap(
    final Sources sources,
    final ConfigProperty prop,
    final String key,
    final ValidationCollector collector
  ) {
    if (prop.itemType() == null) {
      return;
    }

    for (final Map.Entry<String, String> entry : sources.entries(key).entrySet()) {
      final String fullKey = String.format("%s.%s", key, entry.getKey());
      this.validateScalarValue(entry.getValue(), fullKey, prop, prop.itemType(), "value", collector);
    }
  }

  private void reportMissingIfRequired(
    final ConfigProperty prop,
    final String key,
    final ValidationCollector collector
  ) {
    if (!prop.required()) {
      return;
    }

    final String envHint = String.join(" or ", Keys.envCandidates(key));
    final var message = String.format("Missing required configuration key '%s' (%s)", key, scalarValidator.formatType(prop));
    final var hint = String.format(
      "Set '%s' in application.yaml/properties or export environment variable %s.",
      key,
      envHint
    );

    collector.add(new ValidationIssue(
      Severity.ERROR,
      ValidationCategory.CONFIG,
      ValidationIssue.Code.CONFIG_MISSING_KEY,
      message,
      prop.owner(),
      hint
    ));
  }

  private void validateScalarValue(
    final String raw,
    final String key,
    final ConfigProperty prop,
    final ConfigValueType type,
    final String label,
    final ValidationCollector collector
  ) {
    scalarValidator.validate(raw, type, prop.enumValues()).ifErr(error -> {
      final var message = String.format("Invalid %s '%s' for configuration key '%s': %s", label, raw, key, error.message());
      final var hint = scalarValidator.expectedHint(type, prop.enumValues());

      collector.add(new ValidationIssue(
        Severity.ERROR,
        ValidationCategory.CONFIG,
        ValidationIssue.Code.CONFIG_INVALID_VALUE,
        message,
        prop.owner(),
        hint
      ));
    });
  }
}
