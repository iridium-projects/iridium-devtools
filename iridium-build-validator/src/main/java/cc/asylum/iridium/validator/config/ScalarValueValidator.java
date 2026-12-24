package cc.asylum.iridium.validator.config;

import cc.asylum.iridium.config.Config;
import cc.asylum.iridium.config.ConfigError;
import cc.asylum.iridium.config.schema.ConfigProperty;
import cc.asylum.iridium.config.schema.ConfigValueType;
import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.core.result.Unit;

import java.util.List;
import java.util.Locale;

/**
 * Validates raw string values against scalar and enum {@link ConfigValueType}s
 * returning {@link Result}.
 */
@Component
public final class ScalarValueValidator {

  private static final Result<Unit, ConfigError> OK = Result.ok(Unit.INSTANCE);

  /**
   * Validates {@code raw} against the given value type and enum constants.
   *
   * @param raw        raw configuration value
   * @param type       expected value type
   * @param enumValues allowed enum constants when {@code type == ENUM}
   * @return {@link Result#ok(Object)} on success, or an error description
   */
  public Result<Unit, ConfigError> validate(
    final String raw,
    final ConfigValueType type,
    final List<String> enumValues
  ) {
    if (raw == null) {
      return Result.err(ConfigError.of("value is null"));
    }
    return switch (type) {
      case STRING, LIST, SET, MAP -> OK;
      case BOOLEAN -> this.toUnit(Config.parseBool(raw));
      case INT -> this.toUnit(Config.parseInt(raw));
      case LONG -> this.toUnit(Config.parseLong(raw));
      case DOUBLE -> this.toUnit(Config.parseDouble(raw));
      case FLOAT -> this.toUnit(Config.parseFloat(raw));
      case SHORT -> this.toUnit(Config.parseShort(raw));
      case BYTE -> this.toUnit(Config.parseByte(raw));
      case ENUM -> this.validateEnum(raw, enumValues);
    };
  }

  /**
   * Formats a property's expected type for error messages.
   *
   * @param prop property descriptor
   * @return human-readable type name
   */
  public String formatType(final ConfigProperty prop) {
    if (prop.valueType() == ConfigValueType.ENUM && !prop.enumValues().isEmpty()) {
      return String.format("ENUM[%s]", String.join("|", prop.enumValues()));
    }
    return prop.valueType().name();
  }

  /**
   * Builds a remediation hint describing valid values for {@code type}.
   *
   * @param type       expected value type
   * @param enumValues allowed enum constants when {@code type == ENUM}
   * @return hint string
   */
  public String expectedHint(final ConfigValueType type, final List<String> enumValues) {
    if (type == ConfigValueType.ENUM && !enumValues.isEmpty()) {
      return String.format("Expected one of: %s", String.join(", ", enumValues));
    }
    return String.format("Expected a valid %s value.", type.name().toLowerCase(Locale.ROOT));
  }

  private Result<Unit, ConfigError> validateEnum(final String raw, final List<String> enumValues) {
    if (enumValues.isEmpty()) {
      return OK;
    }
    final String trimmed = raw.trim();
    final boolean matched = enumValues.stream().anyMatch(constant -> constant.equalsIgnoreCase(trimmed));
    if (matched) {
      return OK;
    }
    final var message = String.format("not a valid enum constant (expected one of: %s)", String.join(", ", enumValues));
    return Result.err(ConfigError.of(message));
  }

  private Result<Unit, ConfigError> toUnit(final Result<?, ConfigError> result) {
    return result.map(ignored -> Unit.INSTANCE);
  }
}
