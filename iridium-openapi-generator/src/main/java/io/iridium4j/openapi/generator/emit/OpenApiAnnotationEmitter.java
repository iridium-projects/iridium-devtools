package io.iridium4j.openapi.generator.emit;

import io.iridium4j.forgery.model.AnnotationUse;
import io.iridium4j.forgery.type.AnnotationUseBuilder;
import io.iridium4j.openapi.generator.config.VendorExtensions;
import io.iridium4j.openapi.generator.model.ApiInterfaceModel;
import io.iridium4j.openapi.generator.model.ApiOperationModel;
import io.iridium4j.openapi.generator.model.ApiParameterModel;
import io.iridium4j.openapi.generator.model.ApiRequestBodyModel;
import io.iridium4j.openapi.generator.model.ApiResponseModel;

import java.util.List;

/**
 * Emits {@code @OpenApiTag} and {@code @OpenApi} metadata annotations onto
 * generated server controller interfaces.
 */
final class OpenApiAnnotationEmitter {

  private static final String DEFAULT_RESPONSE_CODE = "200";

  private OpenApiAnnotationEmitter() {
  }

  /**
   * Builds an {@code @OpenApiTag} annotation from the interface model's tag name and optional description.
   *
   * @param api grouped API interface model
   * @return built {@code @OpenApiTag} annotation use
   */
  static AnnotationUse tagAnnotation(final ApiInterfaceModel api) {
    return AnnotationHelper.build(IridiumTypes.OPEN_API_TAG, builder -> {
      builder.member("name", api.tagName());
      AnnotationHelper.putIfNotBlank(builder, "description", api.tagDescription());
    });
  }

  /**
   * Builds an {@code @OpenApi} wrapper annotation containing the {@code @OpenApiOperation} metadata
   * for the given operation.
   *
   * @param operation extracted operation model
   * @return built {@code @OpenApi} annotation use
   */
  static AnnotationUse openApiAnnotation(final ApiOperationModel operation) {
    final AnnotationUse operationAnnotation = AnnotationHelper.build(
        IridiumTypes.OPEN_API_OPERATION,
        builder -> populateOperation(builder, operation));
    return AnnotationHelper.value(IridiumTypes.OPEN_API, List.of(operationAnnotation));
  }

  private static void populateOperation(
      final AnnotationUseBuilder builder,
      final ApiOperationModel operation) {
    AnnotationHelper.putIfNotBlank(builder, "operationId", operation.operationId());
    AnnotationHelper.putIfNotBlank(builder, "summary", operation.summary());
    AnnotationHelper.putIfNotBlank(builder, "description", operation.description());

    if (!operation.tags().isEmpty()) {
      builder.member("tags", operation.tags());
    }

    if (operation.deprecated()) {
      builder.member("deprecated", true);
    }


    OpenApiAnnotationEmitter.addParameters(builder, operation.parameters());
    if (operation.requestBody() != null) {
      builder.member("requestBody", requestBodyAnnotation(operation.requestBody()));
    }

    OpenApiAnnotationEmitter.addResponses(builder, operation.responses());
  }

  private static void addParameters(
      final AnnotationUseBuilder builder,
      final List<ApiParameterModel> parameters) {
    if (parameters.isEmpty()) {
      return;
    }
    final List<AnnotationUse> annotations = parameters.stream()
        .map(OpenApiAnnotationEmitter::parameterAnnotation)
        .toList();

    builder.member("parameters", annotations.size() == 1 ? annotations.getFirst() : annotations);
  }

  private static AnnotationUse parameterAnnotation(final ApiParameterModel parameter) {
    return AnnotationHelper.build(IridiumTypes.OPEN_API_PARAMETER, builder -> {
      builder.member("name", parameter.name());
      builder.member("in", parameter.location().openApiName());
      AnnotationHelper.putIfNotBlank(builder, "description", parameter.description());

      if (parameter.required()) {
        builder.member("required", true);
      }

      AnnotationHelper.putIfNotBlank(builder, "example", parameter.example());
      if (parameter.deprecated()) {
        builder.member("deprecated", true);
      }
    });
  }

  private static AnnotationUse requestBodyAnnotation(final ApiRequestBodyModel body) {
    return AnnotationHelper.build(IridiumTypes.OPEN_API_REQUEST_BODY, builder -> {
      AnnotationHelper.putIfNotBlank(builder, "description", body.description());
      if (!body.required()) {
        builder.member("required", false);
      }

      if (isNonDefaultMediaType(body.mediaType())) {
        builder.member("mediaType", body.mediaType());
      }

      AnnotationHelper.putIfNotBlank(builder, "example", body.example());
    });
  }

  private static void addResponses(
      final AnnotationUseBuilder builder,
      final List<ApiResponseModel> responses) {
    if (responses.isEmpty()) {
      return;
    }

    final List<AnnotationUse> annotations = responses.stream()
        .map(OpenApiAnnotationEmitter::responseAnnotation)
        .toList();

    builder.member("responses", annotations.size() == 1 ? annotations.getFirst() : annotations);
  }

  private static AnnotationUse responseAnnotation(final ApiResponseModel response) {
    return AnnotationHelper.build(IridiumTypes.OPEN_API_RESPONSE, builder -> {
      if (response.code() != null && !DEFAULT_RESPONSE_CODE.equals(response.code())) {
        builder.member("code", response.code());
      }

      AnnotationHelper.putIfNotBlank(builder, "description", response.description());
      if (isNonDefaultMediaType(response.mediaType())) {
        builder.member("mediaType", response.mediaType());
      }

      AnnotationHelper.putIfNotBlank(builder, "example", response.example());
    });
  }

  private static boolean isNonDefaultMediaType(final String mediaType) {
    return mediaType != null
        && !mediaType.isBlank()
        && !VendorExtensions.JSON_MEDIA_TYPE.equalsIgnoreCase(mediaType);
  }
}
