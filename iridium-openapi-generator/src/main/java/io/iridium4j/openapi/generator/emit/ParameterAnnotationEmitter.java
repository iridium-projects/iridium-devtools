package io.iridium4j.openapi.generator.emit;

import io.iridium4j.forgery.member.ParameterBuilder;
import io.iridium4j.forgery.model.AnnotationUse;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.openapi.generator.model.ApiParameterModel;
import io.iridium4j.openapi.generator.model.ApiRequestBodyModel;

/**
 * Shared emitter for Iridium HTTP parameter and request-body binding annotations
 * used by both {@link ServerApiEmitter} and {@link ClientApiEmitter}.
 */
final class ParameterAnnotationEmitter {

  private ParameterAnnotationEmitter() {
  }

  /**
   * Attaches the appropriate parameter binding annotation ({@code @PathVariable},
   * {@code @RequestParam}, {@code @RequestHeader}, or {@code @CookieValue}) to
   * {@code param}.
   *
   * @param param parameter builder to annotate
   * @param model extracted OpenAPI parameter model
   */
  static void configureParameter(final ParameterBuilder param, final ApiParameterModel model) {
    param.annotation(bindingAnnotation(model));
  }

  /**
   * Attaches {@code @RequestBody} (and optionally {@code @Valid} on server
   * methods) to {@code param}.
   *
   * @param param      parameter builder to annotate
   * @param body       extracted OpenAPI request body model
   * @param validation whether {@code @Valid} should be emitted ahead of {@code @RequestBody}
   */
  static void configureBodyParameter(
      final ParameterBuilder param,
      final ApiRequestBodyModel body,
      final boolean validation) {
    if (validation) {
      param.annotation(IridiumTypes.VALID);
    }

    if (body.required()) {
      param.annotation(IridiumTypes.REQUEST_BODY);
    } else {
      param.annotation(AnnotationHelper.build(
          IridiumTypes.REQUEST_BODY, builder -> builder.member("required", false)));
    }
  }

  static AnnotationUse bindingAnnotation(final ApiParameterModel model) {
    return switch (model.location()) {
      case PATH -> AnnotationHelper.value(IridiumTypes.PATH_VARIABLE, model.name());
      case QUERY -> namedParameterAnnotation(IridiumTypes.REQUEST_PARAM, model);
      case HEADER -> namedParameterAnnotation(IridiumTypes.REQUEST_HEADER, model);
      case COOKIE -> namedParameterAnnotation(IridiumTypes.COOKIE_VALUE, model);
    };
  }

  private static AnnotationUse namedParameterAnnotation(
      final TypeRef annotationType,
      final ApiParameterModel model) {
    return AnnotationHelper.build(annotationType, builder -> {
      builder.member("value", model.name());
      if (!model.required()) {
        builder.member("required", false);
      }

      AnnotationHelper.putIfNotBlank(builder, "defaultValue", model.defaultValue());
    });
  }
}
