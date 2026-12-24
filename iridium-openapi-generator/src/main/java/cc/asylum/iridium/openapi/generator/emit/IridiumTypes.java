package cc.asylum.iridium.openapi.generator.emit;

import cc.asylum.forgery.model.TypeRef;

import java.util.Map;

/**
 * Centralized {@link TypeRef} constants for generated Iridium sources.
 */
final class IridiumTypes {

  static final TypeRef GENERATED = TypeRef.of("cc.asylum.iridium.codegen.Generated");

  static final TypeRef REST_CONTROLLER = TypeRef.of("cc.asylum.iridium.web.controller.RestController");
  static final TypeRef BLOCKING = TypeRef.of("cc.asylum.iridium.web.controller.Blocking");
  static final TypeRef PRODUCES = TypeRef.of("cc.asylum.iridium.web.controller.Produces");
  static final TypeRef RESPONSE_TYPE = TypeRef.of("cc.asylum.iridium.web.response.ResponseType");
  static final TypeRef HTTP_CLIENT = TypeRef.of("cc.asylum.iridium.web.http.HttpClient");
  static final TypeRef REQUEST_MAPPING = TypeRef.of("cc.asylum.iridium.web.http.RequestMapping");
  static final TypeRef REQUEST_METHOD = TypeRef.of("cc.asylum.iridium.web.http.RequestMethod");

  static final TypeRef PATH_VARIABLE = TypeRef.of("cc.asylum.iridium.web.controller.parameter.PathVariable");
  static final TypeRef REQUEST_PARAM = TypeRef.of("cc.asylum.iridium.web.controller.parameter.RequestParam");
  static final TypeRef REQUEST_HEADER = TypeRef.of("cc.asylum.iridium.web.controller.parameter.RequestHeader");
  static final TypeRef COOKIE_VALUE = TypeRef.of("cc.asylum.iridium.web.controller.parameter.CookieValue");
  static final TypeRef REQUEST_BODY = TypeRef.of("cc.asylum.iridium.web.controller.parameter.RequestBody");

  static final TypeRef SERIALIZABLE = TypeRef.of("cc.asylum.iridium.serialization.Serializable");
  static final TypeRef SERIALIZABLE_FORMAT = TypeRef.of("cc.asylum.iridium.serialization.Serializable.Format");

  static final TypeRef VALID = TypeRef.of("cc.asylum.iridium.validation.Valid");
  static final TypeRef ESCAPE_HTML = TypeRef.of("cc.asylum.iridium.validation.annotation.EscapeHtml");
  static final TypeRef NOT_BLANK = TypeRef.of("cc.asylum.iridium.validation.annotation.NotBlank");
  static final TypeRef NOT_NULL = TypeRef.of("cc.asylum.iridium.validation.annotation.NotNull");
  static final TypeRef SIZE = TypeRef.of("cc.asylum.iridium.validation.annotation.Size");
  static final TypeRef MIN = TypeRef.of("cc.asylum.iridium.validation.annotation.Min");
  static final TypeRef MAX = TypeRef.of("cc.asylum.iridium.validation.annotation.Max");
  static final TypeRef EMAIL = TypeRef.of("cc.asylum.iridium.validation.annotation.Email");
  static final TypeRef PATTERN = TypeRef.of("cc.asylum.iridium.validation.annotation.Pattern");

  static final TypeRef OPEN_API = TypeRef.of("cc.asylum.iridium.web.openapi.annotation.OpenApi");
  static final TypeRef OPEN_API_OPERATION = TypeRef.of("cc.asylum.iridium.web.openapi.annotation.OpenApiOperation");
  static final TypeRef OPEN_API_PARAMETER = TypeRef.of("cc.asylum.iridium.web.openapi.annotation.OpenApiParameter");
  static final TypeRef OPEN_API_REQUEST_BODY = TypeRef.of("cc.asylum.iridium.web.openapi.annotation.OpenApiRequestBody");
  static final TypeRef OPEN_API_RESPONSE = TypeRef.of("cc.asylum.iridium.web.openapi.annotation.OpenApiResponse");
  static final TypeRef OPEN_API_TAG = TypeRef.of("cc.asylum.iridium.web.openapi.annotation.OpenApiTag");

  static final Map<String, TypeRef> HTTP_MAPPINGS = Map.of(
      "GET", TypeRef.of("cc.asylum.iridium.web.controller.mapping.GET"),
      "POST", TypeRef.of("cc.asylum.iridium.web.controller.mapping.POST"),
      "PUT", TypeRef.of("cc.asylum.iridium.web.controller.mapping.PUT"),
      "DELETE", TypeRef.of("cc.asylum.iridium.web.controller.mapping.DELETE"),
      "PATCH", TypeRef.of("cc.asylum.iridium.web.controller.mapping.PATCH"),
      "HEAD", TypeRef.of("cc.asylum.iridium.web.controller.mapping.HEAD"),
      "OPTIONS", TypeRef.of("cc.asylum.iridium.web.controller.mapping.OPTIONS"));

  private IridiumTypes() {
  }
}
