package io.iridium4j.openapi.generator.parse;

import io.iridium4j.openapi.generator.config.GeneratorConfig;
import io.iridium4j.openapi.generator.config.VendorExtensions;
import io.iridium4j.openapi.generator.model.ApiInterfaceModel;
import io.iridium4j.openapi.generator.model.ApiOperationModel;
import io.iridium4j.openapi.generator.model.ApiSpec;
import io.iridium4j.openapi.generator.model.ModelType;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import io.swagger.v3.parser.core.models.SwaggerParseResult;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Parses an OpenAPI 3 YAML or JSON file into the generator's {@link ApiSpec} model.
 */
@Slf4j
public final class OpenApiSpecParser {

  private static final List<String> FATAL_REF_ERROR_TOKENS = List.of(
      "is missing",
      "unable to load",
      "unable to read",
      "could not find",
      "$ref",
      "denylist",
      "restricted",
      "failed to parse url",
      "failed to resolve ip",
      "not allowed",
      "unresolved",
      "does not exist");

  private OpenApiSpecParser() {
  }

  /**
   * Reads and parses the configured OpenAPI specification into an {@link ApiSpec} ready for code emission.
   *
   * @param config generator configuration specifying the input specification, package names, and grouping rules
   * @return parsed API specification containing grouped interfaces and schema models
   */
  public static ApiSpec parse(final GeneratorConfig config) {
    final Duration timeout = config.downloadTimeout();
    final long deadlineNanos = System.nanoTime() + timeout.toNanos();
    final SpecRefGuard.ScanResult scanResult = SpecRefGuard.validate(
        config.inputSpec(),
        config.allowedRemoteHosts(),
        deadlineNanos,
        timeout);

    final OpenAPI openApi = readOpenApiWithDeadline(config, scanResult, deadlineNanos, timeout);
    final SchemaTypeResolver typeResolver = new SchemaTypeResolver(config.modelPackage());
    final Set<String> xmlSchemas = XmlUsageCollector.collect(openApi);
    final List<ModelType> models = ModelExtractor.extract(openApi, typeResolver, xmlSchemas, config.validation());
    final List<ApiOperationModel> operations = OperationExtractor.extract(openApi, typeResolver, config.validation());
    final List<ApiInterfaceModel> apis = OperationGrouper.group(openApi, operations, config);

    final Info info = openApi.getInfo();
    final String title = info == null || info.getTitle() == null ? "API" : info.getTitle();
    final String version = info == null || info.getVersion() == null ? "1.0.0" : info.getVersion();
    final String serverUrl = resolveServerUrl(openApi);

    return new ApiSpec(title, version, serverUrl, apis, models);
  }

  private static OpenAPI readOpenApiWithDeadline(
      final GeneratorConfig config,
      final SpecRefGuard.ScanResult scanResult,
      final long deadlineNanos,
      final Duration timeout) {
    final long remainingMillis = remainingMillis(deadlineNanos, timeout, config);
    final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
      final Thread thread = new Thread(runnable, "iridium-openapi-parser");
      thread.setDaemon(true);
      return thread;
    });

    final Future<OpenAPI> future = executor.submit(() -> readOpenApi(config, scanResult));
    try {
      return future.get(remainingMillis, TimeUnit.MILLISECONDS);
    } catch (final TimeoutException exception) {
      future.cancel(true);
      throw timeoutException(timeout, config, exception);
    } catch (final InterruptedException exception) {
      future.cancel(true);
      Thread.currentThread().interrupt();
      throw new IllegalStateException("OpenAPI parsing was interrupted for '" + config.inputSpec() + "'", exception);
    } catch (final ExecutionException exception) {
      final Throwable cause = exception.getCause();
      if (cause instanceof final RuntimeException runtime) {
        throw runtime;
      }
      throw new IllegalStateException("Failed to parse OpenAPI spec '" + config.inputSpec() + "'", cause);
    } finally {
      executor.shutdownNow();
    }
  }

  private static OpenAPI readOpenApi(
      final GeneratorConfig config,
      final SpecRefGuard.ScanResult scanResult) {
    final String location = scanResult.canonicalSpec().toString();
    final ParseOptions options = new ParseOptions();
    options.setResolve(true);
    options.setResolveFully(false);
    options.setResolveRequestBody(true);
    options.setResolveResponses(true);
    options.setFlatten(true);
    options.setCamelCaseFlattenNaming(true);
    options.setValidateInternalRefs(true);
    options.setValidateExternalRefs(true);
    options.setRemoteRefAllowList(config.allowedRemoteHosts());
    options.setRemoteRefBlockList(List.of("*"));
    options.setSafelyResolveURL(!scanResult.hasLocalFileRefs() || scanResult.isOpenApi31());

    final SwaggerParseResult result = new OpenAPIV3Parser().readLocation(location, null, options);
    if (result == null || result.getOpenAPI() == null) {
      final String details = result == null || result.getMessages() == null
          ? "no parser details"
          : String.join("; ", result.getMessages());
      throw new IllegalArgumentException("Failed to parse OpenAPI spec '" + location + "': " + details);
    }

    failOnParserRefErrors(location, result.getMessages());
    final OpenAPI openApi = result.getOpenAPI();
    validateResolvedReferences(openApi);
    return openApi;
  }

  private static void failOnParserRefErrors(final String location, final List<String> messages) {
    if (messages == null || messages.isEmpty()) {
      return;
    }

    final List<String> refErrors = new ArrayList<>();
    for (final String message : messages) {
      if (message == null || message.isBlank()) {
        continue;
      }
      if (isFatalRefMessage(message)) {
        refErrors.add(message);
      } else {
        log.warn("OpenAPI parser warning for '{}': {}", location, message);
      }
    }

    if (!refErrors.isEmpty()) {
      throw new IllegalArgumentException(
          "Unresolved or invalid OpenAPI reference(s) in '" + location + "': " + String.join("; ", refErrors));
    }
  }

  private static boolean isFatalRefMessage(final String message) {
    final String lower = message.toLowerCase(Locale.ROOT);
    for (final String token : FATAL_REF_ERROR_TOKENS) {
      if (lower.contains(token)) {
        return true;
      }
    }
    return false;
  }

  private static void validateResolvedReferences(final OpenAPI openApi) {
    final Set<Schema<?>> visitedSchemas = Collections.newSetFromMap(new IdentityHashMap<>());

    if (openApi.getPaths() != null) {
      for (final Map.Entry<String, PathItem> entry : openApi.getPaths().entrySet()) {
        final String path = entry.getKey();
        final PathItem pathItem = entry.getValue();
        if (pathItem == null || pathItem.get$ref() != null) {
          throw new IllegalArgumentException(
              "Unresolved PathItem $ref on path '" + path + "': " + (pathItem == null ? "null" : pathItem.get$ref()));
        }
        validateParameters(openApi, pathItem.getParameters(), visitedSchemas);
        for (final Operation operation : pathItem.readOperations()) {
          validateParameters(openApi, operation.getParameters(), visitedSchemas);
          final RequestBody resolvedBody = ComponentRefResolver.resolveRequestBody(openApi, operation.getRequestBody());
          if (resolvedBody != null) {
            validateContent(openApi, resolvedBody.getContent(), visitedSchemas);
          }
          if (operation.getResponses() != null) {
            for (final ApiResponse response : operation.getResponses().values()) {
              final ApiResponse resolvedResponse = ComponentRefResolver.resolveResponse(openApi, response);
              if (resolvedResponse != null) {
                validateContent(openApi, resolvedResponse.getContent(), visitedSchemas);
              }
            }
          }
        }
      }
    }

    final Components components = openApi.getComponents();
    if (components == null) {
      return;
    }

    if (components.getSchemas() != null) {
      for (final Schema<?> schema : components.getSchemas().values()) {
        validateSchemaRefs(openApi, schema, visitedSchemas);
      }
    }
    if (components.getRequestBodies() != null) {
      for (final RequestBody body : components.getRequestBodies().values()) {
        final RequestBody resolved = ComponentRefResolver.resolveRequestBody(openApi, body);
        if (resolved != null) {
          validateContent(openApi, resolved.getContent(), visitedSchemas);
        }
      }
    }
    if (components.getResponses() != null) {
      for (final ApiResponse response : components.getResponses().values()) {
        final ApiResponse resolved = ComponentRefResolver.resolveResponse(openApi, response);
        if (resolved != null) {
          validateContent(openApi, resolved.getContent(), visitedSchemas);
        }
      }
    }
    if (components.getParameters() != null) {
      for (final Parameter parameter : components.getParameters().values()) {
        final Parameter resolved = ComponentRefResolver.resolveParameter(openApi, parameter);
        if (resolved != null) {
          validateSchemaRefs(openApi, resolved.getSchema(), visitedSchemas);
          validateContent(openApi, resolved.getContent(), visitedSchemas);
        }
      }
    }
  }

  private static void validateParameters(
      final OpenAPI openApi,
      final List<Parameter> parameters,
      final Set<Schema<?>> visitedSchemas) {
    if (parameters == null) {
      return;
    }
    for (final Parameter parameter : parameters) {
      final Parameter resolved = ComponentRefResolver.resolveParameter(openApi, parameter);
      if (resolved != null) {
        validateSchemaRefs(openApi, resolved.getSchema(), visitedSchemas);
        validateContent(openApi, resolved.getContent(), visitedSchemas);
      }
    }
  }

  private static void validateContent(
      final OpenAPI openApi,
      final Content content,
      final Set<Schema<?>> visitedSchemas) {
    if (content == null) {
      return;
    }
    for (final MediaType mediaType : content.values()) {
      if (mediaType != null) {
        validateSchemaRefs(openApi, mediaType.getSchema(), visitedSchemas);
      }
    }
  }

  @SuppressWarnings("rawtypes")
  private static void validateSchemaRefs(
      final OpenAPI openApi,
      final Schema<?> schema,
      final Set<Schema<?>> visitedSchemas) {
    if (schema == null || !visitedSchemas.add(schema)) {
      return;
    }

    if (schema.get$ref() != null) {
      final String ref = schema.get$ref();
      final String name = ComponentRefResolver.extractComponentName(ref, ComponentRefResolver.SCHEMAS_PREFIX, "schema");
      final Components components = openApi.getComponents();
      if (components == null || components.getSchemas() == null || !components.getSchemas().containsKey(name)) {
        throw new IllegalArgumentException("Unresolved schema $ref: " + ref);
      }
    }

    validateSchemaRefs(openApi, schema.getItems(), visitedSchemas);
    if (schema.getAdditionalProperties() instanceof final Schema<?> additionalSchema) {
      validateSchemaRefs(openApi, additionalSchema, visitedSchemas);
    }
    if (schema.getProperties() != null) {
      for (final Object property : schema.getProperties().values()) {
        if (property instanceof final Schema<?> propSchema) {
          validateSchemaRefs(openApi, propSchema, visitedSchemas);
        }
      }
    }
    validateSchemaList(openApi, schema.getAllOf(), visitedSchemas);
    validateSchemaList(openApi, schema.getOneOf(), visitedSchemas);
    validateSchemaList(openApi, schema.getAnyOf(), visitedSchemas);
    validateSchemaList(openApi, schema.getPrefixItems(), visitedSchemas);
    validateSchemaRefs(openApi, schema.getNot(), visitedSchemas);
  }

  @SuppressWarnings("rawtypes")
  private static void validateSchemaList(
      final OpenAPI openApi,
      final List<Schema> schemas,
      final Set<Schema<?>> visitedSchemas) {
    if (schemas == null) {
      return;
    }
    for (final Schema<?> nested : schemas) {
      validateSchemaRefs(openApi, nested, visitedSchemas);
    }
  }

  private static long remainingMillis(
      final long deadlineNanos,
      final Duration timeout,
      final GeneratorConfig config) {
    final long remainingNanos = deadlineNanos - System.nanoTime();
    if (remainingNanos <= 0) {
      throw timeoutException(timeout, config, null);
    }
    return Math.max(1L, TimeUnit.NANOSECONDS.toMillis(remainingNanos));
  }

  private static IllegalStateException timeoutException(
      final Duration timeout,
      final GeneratorConfig config,
      final Throwable cause) {
    final String durationText = timeout.toMillis() < 1000
        ? timeout.toMillis() + "ms"
        : timeout.toSeconds() + "s";
    return new IllegalStateException(
        "OpenAPI parsing and reference resolution timed out after " + durationText + " for '" + config.inputSpec() + "'",
        cause);
  }

  private static String resolveServerUrl(final OpenAPI openApi) {
    if (openApi.getServers() == null || openApi.getServers().isEmpty()) {
      return VendorExtensions.DEFAULT_CLIENT_URL;
    }
    final String url = openApi.getServers().getFirst().getUrl();
    return url == null || url.isBlank() ? VendorExtensions.DEFAULT_CLIENT_URL : url;
  }
}
