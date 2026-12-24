package cc.asylum.iridium.validator.config;

import cc.asylum.iridium.config.ConfigError;
import cc.asylum.iridium.config.schema.ConfigSchema;
import cc.asylum.iridium.config.source.Sources;
import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.validator.ValidationOptions;
import cc.asylum.iridium.validator.model.ValidationCategory;
import cc.asylum.iridium.validator.rule.ValidationCase;

/**
 * Validation case holding the extracted {@link ConfigSchema} and the
 * {@link Result} of loading {@link Sources}.
 *
 * @param schema  configuration schema extracted from registered beans
 * @param sources result of loading configuration sources
 * @param options active validation options
 */
public record ConfigValidationCase(
  ConfigSchema schema,
  Result<Sources, ConfigError> sources,
  ValidationOptions options
) implements ValidationCase {

  @Override
  public ValidationCategory category() {
    return ValidationCategory.CONFIG;
  }
}
