package io.iridium4j.openapi.generator.emit;

import io.iridium4j.forgery.Forgery;
import io.iridium4j.forgery.SourceFile;
import io.iridium4j.forgery.member.MethodBuilder;
import io.iridium4j.forgery.member.ParameterBuilder;
import io.iridium4j.forgery.model.AnnotationUse;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.forgery.type.InterfaceBuilder;
import io.iridium4j.openapi.generator.config.GeneratorConfig;
import io.iridium4j.openapi.generator.model.ApiInterfaceModel;
import io.iridium4j.openapi.generator.model.ApiOperationModel;
import io.iridium4j.openapi.generator.model.ApiParameterModel;
import io.iridium4j.openapi.generator.model.ApiRequestBodyModel;

/**
 * Emits {@code @RestController} server interfaces from grouped OpenAPI operations.
 */
final class ServerApiEmitter {

  private static final String RESPONSE_TYPE_XML = "XML";

  private ServerApiEmitter() {
  }

  /**
   * Emits a Forgery {@link SourceFile} defining a {@code @RestController} server interface for the given API group.
   *
   * @param api    grouped API interface model containing operations and base path metadata
   * @param config generator configuration supplying package, validation, and annotation flags
   * @return generated Java source file for the server interface
   */
  static SourceFile emit(final ApiInterfaceModel api, final GeneratorConfig config) {
    return Forgery.file(config.apiPackage(), file -> file.interface_(api.name(), iface -> {
      iface.public_();
      ServerApiEmitter.decorateInterface(iface, api, config);

      for (final ApiOperationModel operation : api.operations()) {
        iface.method(operation.methodName(), method -> configureMethod(method, api, operation, config));
      }
    }));
  }

  private static void decorateInterface(
    final InterfaceBuilder iface,
    final ApiInterfaceModel api,
    final GeneratorConfig config) {
    if (api.tagDescription() != null && !api.tagDescription().isBlank()) {
      iface.javadoc(api.tagDescription());
    }

    iface.annotation(AnnotationHelper.generated());

    if (config.openApiAnnotations()) {
      iface.annotation(OpenApiAnnotationEmitter.tagAnnotation(api));
    }

    iface.annotation(controllerAnnotation(api.basePath()));
    if (api.blocking()) {
      iface.annotation(IridiumTypes.BLOCKING);
    }
  }

  private static void configureMethod(
    final MethodBuilder method,
    final ApiInterfaceModel api,
    final ApiOperationModel operation,
    final GeneratorConfig config) {
    method.public_().abstract_();
    method.returns(operation.returnType());
    ServerApiEmitter.applyMethodJavadoc(method, operation);

    if (config.openApiAnnotations()) {
      method.annotation(OpenApiAnnotationEmitter.openApiAnnotation(operation));
    }

    method.annotation(httpMappingAnnotation(operation));
    if (operation.producesXml()) {
      method.annotation(AnnotationHelper.value(
        IridiumTypes.PRODUCES,
        AnnotationHelper.enumValue(IridiumTypes.RESPONSE_TYPE, RESPONSE_TYPE_XML))
      );
    }

    if (operation.blocking() && !api.blocking()) {
      method.annotation(IridiumTypes.BLOCKING);
    }

    if (operation.deprecated()) {
      method.annotation(Deprecated.class);
    }

    ServerApiEmitter.addParameters(method, operation, config.validation());
  }

  private static void addParameters(
    final MethodBuilder method,
    final ApiOperationModel operation,
    final boolean validation) {
    for (final ApiParameterModel parameter : operation.parameters()) {
      method.parameter(parameter.type(), parameter.javaName(), param -> configureParameter(param, parameter));
    }

    final ApiRequestBodyModel body = operation.requestBody();
    if (body != null) {
      method.parameter(body.type(), body.paramName(), param -> configureBodyParameter(param, body, validation));
    }
  }

  private static void configureParameter(
    final ParameterBuilder param,
    final ApiParameterModel model) {
    param.annotation(bindingAnnotation(model));
  }

  private static void configureBodyParameter(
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

  private static AnnotationUse controllerAnnotation(final String basePath) {
    if (basePath == null || basePath.isBlank()) {
      return AnnotationUse.of(IridiumTypes.REST_CONTROLLER);
    }

    return AnnotationHelper.value(IridiumTypes.REST_CONTROLLER, basePath);
  }

  private static AnnotationUse httpMappingAnnotation(final ApiOperationModel operation) {
    final TypeRef mapping = IridiumTypes.HTTP_MAPPINGS.get(operation.httpMethod());
    if (mapping == null) {
      throw new IllegalArgumentException("Unsupported HTTP method: " + operation.httpMethod());
    }

    if (operation.relativePath() == null || operation.relativePath().isBlank()) {
      return AnnotationUse.of(mapping);
    }

    return AnnotationHelper.value(mapping, operation.relativePath());
  }

  private static AnnotationUse bindingAnnotation(final ApiParameterModel model) {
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

  private static void applyMethodJavadoc(final MethodBuilder method, final ApiOperationModel operation) {
    final String text = operation.description() != null && !operation.description().isBlank()
      ? operation.description()
      : operation.summary();

    if (text != null && !text.isBlank()) {
      method.javadoc(text);
    }
  }
}
