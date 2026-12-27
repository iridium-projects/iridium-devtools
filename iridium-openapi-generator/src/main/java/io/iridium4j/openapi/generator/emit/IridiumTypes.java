package io.iridium4j.openapi.generator.emit;

import io.iridium4j.forgery.model.TypeRef;

import java.util.Map;

/**
 * Centralized {@link TypeRef} constants for generated Iridium sources.
 */
final class IridiumTypes {

  static final TypeRef GENERATED = TypeRef.of("io.iridium4j.codegen.Generated");

  static final TypeRef REST_CONTROLLER = TypeRef.of("io.iridium4j.web.controller.RestController");
  static final TypeRef BLOCKING = TypeRef.of("io.iridium4j.web.controller.Blocking");
  static final TypeRef PRODUCES = TypeRef.of("io.iridium4j.web.controller.Produces");
  static final TypeRef RESPONSE_TYPE = TypeRef.of("io.iridium4j.web.response.ResponseType");
  static final TypeRef HTTP_CLIENT = TypeRef.of("io.iridium4j.web.http.HttpClient");
  static final TypeRef REQUEST_MAPPING = TypeRef.of("io.iridium4j.web.http.RequestMapping");
  static final TypeRef REQUEST_METHOD = TypeRef.of("io.iridium4j.web.http.RequestMethod");

  static final TypeRef PATH_VARIABLE = TypeRef.of("io.iridium4j.web.controller.parameter.PathVariable");
  static final TypeRef REQUEST_PARAM = TypeRef.of("io.iridium4j.web.controller.parameter.RequestParam");
  static final TypeRef REQUEST_HEADER = TypeRef.of("io.iridium4j.web.controller.parameter.RequestHeader");
  static final TypeRef COOKIE_VALUE = TypeRef.of("io.iridium4j.web.controller.parameter.CookieValue");
  static final TypeRef REQUEST_BODY = TypeRef.of("io.iridium4j.web.controller.parameter.RequestBody");

  static final TypeRef SERIALIZABLE = TypeRef.of("io.iridium4j.serialization.Serializable");
  static final TypeRef SERIALIZABLE_FORMAT = TypeRef.of("io.iridium4j.serialization.Serializable.Format");

  static final TypeRef VALID = TypeRef.of("io.iridium4j.validation.Valid");
  static final TypeRef ESCAPE_HTML = TypeRef.of("io.iridium4j.validation.annotation.EscapeHtml");
  static final TypeRef NOT_BLANK = TypeRef.of("io.iridium4j.validation.annotation.NotBlank");
  static final TypeRef NOT_NULL = TypeRef.of("io.iridium4j.validation.annotation.NotNull");
  static final TypeRef SIZE = TypeRef.of("io.iridium4j.validation.annotation.Size");
  static final TypeRef MIN = TypeRef.of("io.iridium4j.validation.annotation.Min");
  static final TypeRef MAX = TypeRef.of("io.iridium4j.validation.annotation.Max");
  static final TypeRef POSITIVE = TypeRef.of("io.iridium4j.validation.annotation.Positive");
  static final TypeRef NEGATIVE = TypeRef.of("io.iridium4j.validation.annotation.Negative");
  static final TypeRef POSITIVE_OR_ZERO = TypeRef.of("io.iridium4j.validation.annotation.PositiveOrZero");
  static final TypeRef NEGATIVE_OR_ZERO = TypeRef.of("io.iridium4j.validation.annotation.NegativeOrZero");
  static final TypeRef EMAIL = TypeRef.of("io.iridium4j.validation.annotation.Email");
  static final TypeRef PATTERN = TypeRef.of("io.iridium4j.validation.annotation.Pattern");

  static final TypeRef AVAJE_JSON_PROPERTY = TypeRef.of("io.avaje.jsonb.Json.Property");
  static final TypeRef JACKSON_JSON_PROPERTY = TypeRef.of("com.fasterxml.jackson.annotation.JsonProperty");

  static final TypeRef OPEN_API = TypeRef.of("io.iridium4j.web.openapi.annotation.OpenApi");
  static final TypeRef OPEN_API_OPERATION = TypeRef.of("io.iridium4j.web.openapi.annotation.OpenApiOperation");
  static final TypeRef OPEN_API_PARAMETER = TypeRef.of("io.iridium4j.web.openapi.annotation.OpenApiParameter");
  static final TypeRef OPEN_API_REQUEST_BODY = TypeRef.of("io.iridium4j.web.openapi.annotation.OpenApiRequestBody");
  static final TypeRef OPEN_API_RESPONSE = TypeRef.of("io.iridium4j.web.openapi.annotation.OpenApiResponse");
  static final TypeRef OPEN_API_TAG = TypeRef.of("io.iridium4j.web.openapi.annotation.OpenApiTag");

  static final Map<String, TypeRef> HTTP_MAPPINGS = Map.of(
      "GET", TypeRef.of("io.iridium4j.web.controller.mapping.GET"),
      "POST", TypeRef.of("io.iridium4j.web.controller.mapping.POST"),
      "PUT", TypeRef.of("io.iridium4j.web.controller.mapping.PUT"),
      "DELETE", TypeRef.of("io.iridium4j.web.controller.mapping.DELETE"),
      "PATCH", TypeRef.of("io.iridium4j.web.controller.mapping.PATCH"),
      "HEAD", TypeRef.of("io.iridium4j.web.controller.mapping.HEAD"),
      "OPTIONS", TypeRef.of("io.iridium4j.web.controller.mapping.OPTIONS"));

  private IridiumTypes() {
  }
}
