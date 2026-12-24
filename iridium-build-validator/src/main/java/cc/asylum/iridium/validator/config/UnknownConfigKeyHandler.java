package cc.asylum.iridium.validator.config;

import cc.asylum.iridium.config.schema.ConfigObject;
import cc.asylum.iridium.config.schema.ConfigProperty;
import cc.asylum.iridium.config.schema.ConfigSchema;
import cc.asylum.iridium.config.schema.ConfigValueType;
import cc.asylum.iridium.config.source.Keys;
import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.validator.model.Severity;
import cc.asylum.iridium.validator.model.ValidationCategory;
import cc.asylum.iridium.validator.model.ValidationIssue;
import cc.asylum.iridium.validator.rule.TypedValidationHandler;
import cc.asylum.iridium.validator.rule.ValidationCollector;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Emits warnings for unknown keys in classpath configuration files under known
 * {@code @ConfigurationProperties} root prefixes.
 */
@Component
public final class UnknownConfigKeyHandler implements TypedValidationHandler<ConfigValidationCase> {

  private final ConfigConditions conditions;

  /**
   * Creates the handler with an injected {@link ConfigConditions} helper.
   *
   * @param conditions key matching and ignore helper
   */
  public UnknownConfigKeyHandler(final ConfigConditions conditions) {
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

    final ConfigSchema schema = validationCase.schema();
    final Set<String> rootPrefixes = this.rootPrefixes(schema);
    if (rootPrefixes.isEmpty()) {
      return;
    }

    final Set<String> knownKeys = this.knownKeys(schema);
    final Set<String> openPrefixes = this.openPrefixes(schema);
    final Set<String> ignored = validationCase.options().ignoredConfigKeys();

    for (final String rawKey : validationCase.sources().unwrap().fileKeys()) {
      if (this.isKnownOrIgnored(rawKey, ignored, rootPrefixes, knownKeys, openPrefixes)) {
        continue;
      }

      this.reportUnknownKey(rawKey, collector);
    }
  }

  private boolean isKnownOrIgnored(
    final String rawKey,
    final Set<String> ignored,
    final Set<String> rootPrefixes,
    final Set<String> knownKeys,
    final Set<String> openPrefixes
  ) {
    if (conditions.isIgnored(rawKey, ignored)) {
      return true;
    }
    final String canonical = Keys.canonical(rawKey);
    return !conditions.underAnyPrefix(canonical, rootPrefixes)
      || knownKeys.contains(canonical)
      || conditions.underAnyPrefix(canonical, openPrefixes);
  }

  private Set<String> rootPrefixes(final ConfigSchema schema) {
    return schema.objects().stream()
      .filter(obj -> obj.root() && obj.prefix() != null && !obj.prefix().isEmpty())
      .map(ConfigObject::prefix)
      .map(Keys::canonical)
      .collect(Collectors.toCollection(LinkedHashSet::new));
  }

  private Set<String> knownKeys(final ConfigSchema schema) {
    final Set<String> keys = new LinkedHashSet<>();
    keys.add(Keys.canonical("iridium.profiles"));
    schema.properties().stream()
      .filter(prop -> prop.indexedPrefix() == null)
      .map(ConfigProperty::key)
      .map(Keys::canonical)
      .forEach(keys::add);
    return keys;
  }

  private Set<String> openPrefixes(final ConfigSchema schema) {
    final Set<String> prefixes = new LinkedHashSet<>();
    schema.mapPrefixes().stream().map(Keys::canonical).forEach(prefixes::add);
    schema.properties().forEach(prop -> this.addOpenPrefix(prop, prefixes));
    return prefixes;
  }

  private void addOpenPrefix(final ConfigProperty prop, final Set<String> prefixes) {
    if (prop.indexedPrefix() != null) {
      prefixes.add(Keys.canonical(prop.indexedPrefix()));
      return;
    }
    if (prop.valueType() == ConfigValueType.LIST || prop.valueType() == ConfigValueType.SET) {
      prefixes.add(Keys.canonical(prop.key()));
    }
  }

  private void reportUnknownKey(final String rawKey, final ValidationCollector collector) {
    final var message = String.format("Unknown configuration key '%s' under a known @ConfigurationProperties prefix", rawKey);
    final var hint = "Check for typos or add it to iridium.validation.ignoredConfigKeys.";

    collector.add(new ValidationIssue(
      Severity.WARNING,
      ValidationCategory.CONFIG,
      ValidationIssue.Code.CONFIG_UNKNOWN_KEY,
      message,
      "application.{properties,yaml,yml}",
      hint
    ));
  }
}
