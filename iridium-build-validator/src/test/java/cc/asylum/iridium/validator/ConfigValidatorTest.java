package cc.asylum.iridium.validator;

import cc.asylum.iridium.config.ConfigurationProperties;
import cc.asylum.iridium.config.schema.ConfigSchema;
import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.validation.annotation.Nullable;
import cc.asylum.iridium.validator.config.ConfigCaseProvider;
import cc.asylum.iridium.validator.config.ConfigConditions;
import cc.asylum.iridium.validator.config.ConfigLoadErrorHandler;
import cc.asylum.iridium.validator.config.ConfigPropertyHandler;
import cc.asylum.iridium.validator.config.RequiredConfigObjectHandler;
import cc.asylum.iridium.validator.config.ScalarValueValidator;
import cc.asylum.iridium.validator.config.UnknownConfigKeyHandler;
import cc.asylum.iridium.validator.model.Severity;
import cc.asylum.iridium.validator.model.ValidationIssue;
import cc.asylum.iridium.validator.rule.ValidationCase;
import cc.asylum.iridium.validator.rule.ValidationCollector;
import cc.asylum.iridium.validator.rule.ValidationHandler;
import cc.asylum.iridium.validator.scan.ValidationContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConfigValidatorTest {

  enum Mode {
    DEV,
    PROD
  }

  record TlsConfig(String certPath, String keyPath) {
  }

  record Endpoint(String host, int port) {
  }

  @ConfigurationProperties("greeting")
  record GreetingConfig(String prefix) {
  }

  @ConfigurationProperties("app")
  record AppConfig(
      int port,
      Mode mode,
      String name,
      @Nullable TlsConfig tls,
      List<Endpoint> endpoints
  ) {
  }

  private final ConfigCaseProvider provider = new ConfigCaseProvider();
  private final ConfigConditions conditions = new ConfigConditions();
  private final ScalarValueValidator scalarValidator = new ScalarValueValidator();
  private final List<ValidationHandler> handlers = List.of(
      new ConfigLoadErrorHandler(),
      new RequiredConfigObjectHandler(conditions),
      new ConfigPropertyHandler(conditions, scalarValidator),
      new UnknownConfigKeyHandler(conditions));

  @Test
  void reportsMissingRequiredKeyWithEnvHintAndPassesWhenProvidedByEnv(@TempDir final Path tempDir) throws IOException {
    final ConfigSchema schema = ConfigSchema.inspect(GreetingConfig.class);

    try (URLClassLoader loader = new URLClassLoader(new URL[]{tempDir.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
      final var missing = run(provider.create(schema, loader, Map.of(), options(List.of(), Map.of(), Set.of())));
      assertEquals(1, missing.issues().size());
      assertEquals(ValidationIssue.Code.CONFIG_MISSING_KEY, missing.issues().getFirst().code());
      assertTrue(missing.issues().getFirst().hint().contains("GREETING_PREFIX"));

      final var fromEnv = run(provider.create(schema, loader, Map.of("GREETING_PREFIX", "Hi"), options(List.of(), Map.of(), Set.of())));
      assertTrue(fromEnv.issues().isEmpty());
    }
  }

  @Test
  void validatesYamlPropertiesProfilesConditionalsIndexedAndUnknownKeys(@TempDir final Path tempDir) throws IOException {
    Files.writeString(tempDir.resolve("application.yml"), """
        app:
          port: not-a-number
          extraTypo: 123
          tls:
            certPath: /tmp/cert
          endpoints:
            - host: localhost
              port: bad
        """, StandardCharsets.UTF_8);
    Files.writeString(tempDir.resolve("application-prod.yaml"), "app:\n  mode: UNKNOWN\n", StandardCharsets.UTF_8);

    final BeanPool pool = BeanPool.create();
    pool.register("appConfig", AppConfig.class, () -> {
      throw new AssertionError("Should not instantiate");
    });

    try (URLClassLoader loader = new URLClassLoader(new URL[]{tempDir.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
      final ValidationContext ctx = new ValidationContext(
          "test",
          loader,
          pool,
          List.of(),
          List.of(),
          options(List.of("prod"), Map.of("app.name", "demo"), Set.of()));
      final var result = run(provider.create(ctx));

      assertTrue(result.issues().stream().anyMatch(i -> i.code() == ValidationIssue.Code.CONFIG_INVALID_VALUE && i.message().contains("app.port")));
      assertTrue(result.issues().stream().anyMatch(i -> i.code() == ValidationIssue.Code.CONFIG_INVALID_VALUE && i.message().contains("app.mode")));
      assertTrue(result.issues().stream().anyMatch(i -> i.code() == ValidationIssue.Code.CONFIG_MISSING_KEY && i.message().contains("app.tls.keyPath")));
      assertTrue(result.issues().stream().anyMatch(i -> i.code() == ValidationIssue.Code.CONFIG_INVALID_VALUE && i.message().contains("app.endpoints[0].port")));
      assertTrue(result.issues().stream().anyMatch(i ->
          i.severity() == Severity.WARNING
              && i.code() == ValidationIssue.Code.CONFIG_UNKNOWN_KEY
              && i.message().contains("app.extraTypo")));
    }
  }

  @Test
  void skipsConditionalObjectWhenPrefixAbsentAndHonorsIgnoredKeys(@TempDir final Path tempDir) throws IOException {
    final ConfigSchema schema = ConfigSchema.inspect(AppConfig.class);

    try (URLClassLoader loader = new URLClassLoader(new URL[]{tempDir.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
      final var result = run(provider.create(
          schema,
          loader,
          Map.of(),
          options(List.of(), Map.of(), Set.of("app.port", "app.mode", "app.name"))));
      assertTrue(result.issues().isEmpty(), () -> "Unexpected issues: " + result.issues());
    }
  }

  @Test
  void reportsMalformedYamlAsConfigLoadFailed(@TempDir final Path tempDir) throws IOException {
    Files.writeString(tempDir.resolve("application.yml"), "app: [unclosed", StandardCharsets.UTF_8);

    try (URLClassLoader loader = new URLClassLoader(new URL[]{tempDir.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
      final var result = run(provider.create(
          ConfigSchema.inspect(List.of()),
          loader,
          Map.of(),
          options(List.of(), Map.of(), Set.of())));
      assertEquals(1, result.issues().size());
      assertEquals(ValidationIssue.Code.CONFIG_LOAD_FAILED, result.issues().getFirst().code());
    }
  }

  private ValidationCollector run(final ValidationCase validationCase) {
    final ValidationCollector collector = new ValidationCollector(validationCase.baseCheckedCount());
    for (final ValidationHandler handler : handlers) {
      if (handler.supports(validationCase)) {
        handler.handle(validationCase, collector);
      }
    }
    return collector;
  }

  private ValidationOptions options(
      final List<String> profiles,
      final Map<String, String> properties,
      final Set<String> ignored
  ) {
    return new ValidationOptions(profiles, properties, ignored, Set.of(), false, true, true, true, true, false, null);
  }
}
