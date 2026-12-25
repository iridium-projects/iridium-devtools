package io.iridium4j.validator.config;

import io.iridium4j.config.ConfigError;
import io.iridium4j.config.schema.ConfigSchema;
import io.iridium4j.config.source.Sources;
import io.iridium4j.core.bean.BeanDefinition;
import io.iridium4j.core.component.Component;
import io.iridium4j.core.result.Result;
import io.iridium4j.validator.ValidationOptions;
import io.iridium4j.validator.rule.ValidationCase;
import io.iridium4j.validator.rule.ValidationCaseProvider;
import io.iridium4j.validator.scan.ValidationContext;

import java.util.List;
import java.util.Map;

/**
 * Builds a {@link ConfigValidationCase} from {@link ConfigSchema#inspect} and
 * {@link Sources#load}.
 */
@Component
public final class ConfigCaseProvider implements ValidationCaseProvider {

  @Override
  public boolean isEnabled(final ValidationOptions options) {
    return options.checkConfig();
  }

  @Override
  public ValidationCase create(final ValidationContext context) {
    final List<Class<?>> beanTypes = context.appBeans().definitions().stream()
      .map(BeanDefinition::type)
      .toList();

    final ConfigSchema schema = ConfigSchema.inspect(beanTypes);
    final Map<String, String> env = context.options().includeEnvironment()
      ? System.getenv()
      : Map.of();

    return this.create(schema, context.appClassLoader(), env, context.options());
  }

  /**
   * Builds a {@link ConfigValidationCase} directly from a schema, loader,
   * environment map, and options.
   *
   * @param schema         configuration schema to validate
   * @param appClassLoader isolated application class loader
   * @param environment    environment variable map
   * @param options        validation options
   * @return assembled configuration validation case
   */
  public ConfigValidationCase create(
    final ConfigSchema schema,
    final ClassLoader appClassLoader,
    final Map<String, String> environment,
    final ValidationOptions options
  ) {
    final String[] args = options.profiles().isEmpty()
      ? new String[0]
      : new String[]{String.format("--iridium.profiles=%s", String.join(",", options.profiles()))};

    final Result<Sources, ConfigError> loaded = Sources.load(
      appClassLoader,
      args,
      environment,
      options.properties()
    );

    return new ConfigValidationCase(schema, loaded, options);
  }
}
