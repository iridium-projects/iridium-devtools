package io.iridium4j.validator.config;

import io.iridium4j.config.ConfigError;
import io.iridium4j.config.schema.ConfigSchema;
import io.iridium4j.config.source.Sources;
import io.iridium4j.core.result.Result;
import io.iridium4j.validator.ValidationOptions;
import io.iridium4j.validator.model.ValidationCategory;
import io.iridium4j.validator.rule.ValidationCase;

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
