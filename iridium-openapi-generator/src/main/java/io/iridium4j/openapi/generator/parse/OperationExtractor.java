package io.iridium4j.openapi.generator.parse;

import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.openapi.generator.config.VendorExtensions;
import io.iridium4j.openapi.generator.model.ApiOperationModel;
import io.iridium4j.openapi.generator.model.ApiParameterModel;
import io.iridium4j.openapi.generator.model.ApiRequestBodyModel;
import io.iridium4j.openapi.generator.model.ApiResponseModel;
import io.iridium4j.openapi.generator.model.ParameterLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Extracts {@link ApiOperationModel} instances from OpenAPI paths and operations.
 */
final class OperationExtractor {

  private static final TypeRef RESPONSE_BASE = TypeRef.of("io.iridium4j.web.response.Response");
  private static final TypeRef RESPONSE_WILDCARD = TypeRef.parameterized(RESPONSE_BASE, TypeRef.wildcard());
  private static final TypeRef RESPONSE_VOID = TypeRef.parameterized(RESPONSE_BASE, TypeRef.of(Void.class));
  private static final String DEFAULT_BODY_PARAM = "body";

  private OperationExtractor() {
  }

  /**
   * Extracts all HTTP operations across all paths declared in the given OpenAPI specification.
   *
   * @param openApi      parsed OpenAPI specification
   * @param typeResolver resolver mapping OpenAPI parameter, request, and response schemas to Java types
   * @return list of extracted operation models, or an empty list if no paths are declared
   */
  static List<ApiOperationModel> extract(
      final OpenAPI openApi,
      final SchemaTypeResolver typeResolver,
      final boolean validation) {
    if (openApi.getPaths() == null) {
      return List.of();
    }

    final List<ApiOperationModel> operations = new ArrayList<>();
    for (final Map.Entry<String, PathItem> entry : openApi.getPaths().entrySet()) {
      extractPath(openApi, entry.getKey(), entry.getValue(), typeResolver, validation, operations);
    }
    return operations;
  }

  private static void extractPath(
      final OpenAPI openApi,
      final String path,
      final PathItem pathItem,
      final SchemaTypeResolver typeResolver,
      final boolean validation,
      final List<ApiOperationModel> out) {
    final Map<PathItem.HttpMethod, Operation> byMethod = pathItem.readOperationsMap();
    if (byMethod == null) {
      return;
    }

    for (final Map.Entry<PathItem.HttpMethod, Operation> entry : byMethod.entrySet()) {
      final Operation operation = entry.getValue();
      final String httpMethod = entry.getKey().name();
      out.add(toOperation(openApi, path, pathItem, httpMethod, operation, typeResolver, validation));
    }
  }

  private static ApiOperationModel toOperation(
      final OpenAPI openApi,
      final String fullPath,
      final PathItem pathItem,
      final String httpMethod,
      final Operation operation,
      final SchemaTypeResolver typeResolver,
      final boolean validation) {
    final String operationId = resolveOperationId(httpMethod, fullPath, operation);
    final List<String> tags = operation.getTags() == null ? List.of() : List.copyOf(operation.getTags());
    final boolean blocking = ModelExtractor.readFlag(
        operation.getExtensions(), VendorExtensions.IRIDIUM_BLOCKING, VendorExtensions.BLOCKING);
    final List<ApiParameterModel> parameters = extractParameters(openApi, operationId, pathItem, operation, typeResolver, validation);
    final ApiRequestBodyModel requestBody = extractRequestBody(openApi, operation.getRequestBody(), typeResolver);
    final List<ApiResponseModel> responses = extractResponses(openApi, operation, typeResolver);
    final boolean producesXml = hasXmlSuccessResponse(responses);
    final TypeRef returnType = resolveReturnType(responses);
    final TypeRef clientReturnType = resolveClientReturnType(responses);

    return new ApiOperationModel(
        operationId,
        JavaIdentifiers.toCamelCase(operationId),
        httpMethod,
        fullPath,
        fullPath,
        operation.getSummary(),
        operation.getDescription(),
        tags,
        Boolean.TRUE.equals(operation.getDeprecated()),
        blocking,
        producesXml,
        returnType,
        clientReturnType,
        parameters,
        requestBody,
        responses);
  }

  private static String resolveOperationId(
      final String httpMethod,
      final String path,
      final Operation operation) {
    if (operation.getOperationId() != null && !operation.getOperationId().isBlank()) {
      return operation.getOperationId();
    }
    return httpMethod.toLowerCase(Locale.ROOT) + "_" + JavaIdentifiers.toPascalCase(path);
  }

  private static List<ApiParameterModel> extractParameters(
      final OpenAPI openApi,
      final String operationId,
      final PathItem pathItem,
      final Operation operation,
      final SchemaTypeResolver typeResolver,
      final boolean validation) {
    final Map<String, Parameter> merged = new LinkedHashMap<>();
    putParameters(openApi, merged, pathItem.getParameters());
    putParameters(openApi, merged, operation.getParameters());

    final List<ApiParameterModel> result = new ArrayList<>(merged.size());
    for (final Parameter parameter : merged.values()) {
      result.add(toParameter(operationId, parameter, typeResolver, validation));
    }
    return result;
  }

  private static void putParameters(
      final OpenAPI openApi,
      final Map<String, Parameter> target,
      final List<Parameter> parameters) {
    if (parameters == null) {
      return;
    }
    for (final Parameter parameter : parameters) {
      final Parameter resolved = ComponentRefResolver.resolveParameter(openApi, parameter);
      if (resolved != null) {
        target.put(resolved.getIn() + ":" + resolved.getName(), resolved);
      }
    }
  }

  private static ApiParameterModel toParameter(
      final String operationId,
      final Parameter parameter,
      final SchemaTypeResolver typeResolver,
      final boolean validation) {
    final ParameterLocation location = ParameterLocation.parse(parameter.getIn());
    final boolean required = location == ParameterLocation.PATH || Boolean.TRUE.equals(parameter.getRequired());
    final Schema<?> schema = parameter.getSchema();
    if (validation && schema != null && schema.get$ref() == null) {
      final List<String> constraints = ModelExtractor.collectScalarConstraintNames(schema);
      if (!constraints.isEmpty()) {
        throw new IllegalArgumentException(
            "Operation '" + operationId + "' " + parameter.getIn() + " parameter '" + parameter.getName()
                + "' declares validation constraint(s) not enforced on controller parameters ("
                + String.join(", ", constraints)
                + "); set validation = false or enforce in controller logic");
      }
    }
    final String defaultValue = schema != null && schema.getDefault() != null
        ? String.valueOf(schema.getDefault())
        : null;

    final boolean wrapOptional = !required && defaultValue == null;
    final TypeRef rawType = typeResolver.resolve(schema, !wrapOptional);
    final TypeRef finalType = wrapOptional
        ? TypeRef.parameterized(Optional.class, SchemaTypeResolver.box(rawType))
        : rawType;

    return new ApiParameterModel(
        parameter.getName(),
        JavaIdentifiers.toCamelCase(parameter.getName()),
        location,
        finalType,
        required,
        defaultValue,
        parameter.getDescription(),
        formatExample(parameter.getExample()),
        Boolean.TRUE.equals(parameter.getDeprecated()));
  }

  private static ApiRequestBodyModel extractRequestBody(
      final OpenAPI openApi,
      final RequestBody rawBody,
      final SchemaTypeResolver typeResolver) {
    final RequestBody body = ComponentRefResolver.resolveRequestBody(openApi, rawBody);
    if (body == null || body.getContent() == null || body.getContent().isEmpty()) {
      return null;
    }
    final Map.Entry<String, MediaType> entry = pickMediaType(body.getContent());
    final MediaType media = entry.getValue();
    final TypeRef type = typeResolver.resolve(media.getSchema(), false);
    final boolean required = body.getRequired() == null || Boolean.TRUE.equals(body.getRequired());
    return new ApiRequestBodyModel(
        DEFAULT_BODY_PARAM,
        type,
        required,
        entry.getKey(),
        body.getDescription(),
        extractMediaExample(media));
  }

  private static List<ApiResponseModel> extractResponses(
      final OpenAPI openApi,
      final Operation operation,
      final SchemaTypeResolver typeResolver) {
    if (operation.getResponses() == null || operation.getResponses().isEmpty()) {
      return List.of();
    }
    final List<ApiResponseModel> responses = new ArrayList<>();
    for (final Map.Entry<String, ApiResponse> entry : operation.getResponses().entrySet()) {
      final ApiResponse resolved = ComponentRefResolver.resolveResponse(openApi, entry.getValue());
      responses.add(toResponse(entry.getKey(), resolved, typeResolver));
    }
    return responses;
  }

  private static ApiResponseModel toResponse(
      final String code,
      final ApiResponse response,
      final SchemaTypeResolver typeResolver) {
    final Content content = response.getContent();
    if (content == null || content.isEmpty()) {
      return new ApiResponseModel(code, response.getDescription(), null, null, null);
    }
    final Map.Entry<String, MediaType> entry = pickMediaType(content);
    final MediaType media = entry.getValue();
    final TypeRef bodyType = typeResolver.resolve(media.getSchema(), false);
    return new ApiResponseModel(
        code,
        response.getDescription(),
        entry.getKey(),
        bodyType,
        extractMediaExample(media));
  }

  private static TypeRef resolveReturnType(final List<ApiResponseModel> responses) {
    if (responses.isEmpty()) {
      return RESPONSE_WILDCARD;
    }

    final Set<TypeRef> successTypes = new LinkedHashSet<>();
    boolean hasEmptyResponse = false;
    boolean hasNonSuccessBody = false;

    for (final ApiResponseModel response : responses) {
      if (!isSuccessCode(response.code())) {
        hasNonSuccessBody |= response.bodyType() != null;
        continue;
      }
      if (response.bodyType() == null) {
        hasEmptyResponse = true;
      } else {
        successTypes.add(response.bodyType());
      }
    }

    if (successTypes.size() == 1 && !hasEmptyResponse && !hasNonSuccessBody) {
      return TypeRef.parameterized(RESPONSE_BASE, successTypes.iterator().next());
    }
    if (successTypes.isEmpty() && hasEmptyResponse && !hasNonSuccessBody) {
      return RESPONSE_VOID;
    }
    return RESPONSE_WILDCARD;
  }

  private static TypeRef resolveClientReturnType(final List<ApiResponseModel> responses) {
    if (responses.isEmpty()) {
      return TypeRef.VOID;
    }

    final Set<TypeRef> successTypes = new LinkedHashSet<>();
    for (final ApiResponseModel response : responses) {
      if (isSuccessCode(response.code()) && response.bodyType() != null) {
        successTypes.add(response.bodyType());
      }
    }

    if (successTypes.size() == 1) {
      return successTypes.iterator().next();
    }
    if (successTypes.isEmpty()) {
      return TypeRef.VOID;
    }
    return TypeRef.BYTE.array();
  }

  private static boolean hasXmlSuccessResponse(final List<ApiResponseModel> responses) {
    return responses.stream()
        .filter(response -> isSuccessCode(response.code()))
        .anyMatch(response -> XmlUsageCollector.isXmlMediaType(response.mediaType()));
  }

  private static boolean isSuccessCode(final String code) {
    return code != null && code.startsWith("2");
  }

  private static Map.Entry<String, MediaType> pickMediaType(final Content content) {
    final MediaType json = content.get(VendorExtensions.JSON_MEDIA_TYPE);
    if (json != null) {
      return Map.entry(VendorExtensions.JSON_MEDIA_TYPE, json);
    }
    return content.entrySet().iterator().next();
  }

  private static String extractMediaExample(final MediaType media) {
    if (media.getExample() != null) {
      return formatExample(media.getExample());
    }
    if (media.getExamples() == null || media.getExamples().isEmpty()) {
      return null;
    }
    final Object value = media.getExamples().values().iterator().next().getValue();
    return formatExample(value);
  }

  private static String formatExample(final Object example) {
    if (example == null) {
      return null;
    }
    if (example instanceof String text) {
      return text;
    }
    try {
      return Json.mapper().writeValueAsString(example);
    } catch (final JsonProcessingException ignored) {
      return String.valueOf(example);
    }
  }
}
