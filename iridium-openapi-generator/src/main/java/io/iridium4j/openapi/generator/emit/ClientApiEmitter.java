package io.iridium4j.openapi.generator.emit;

import io.iridium4j.forgery.Forgery;
import io.iridium4j.forgery.SourceFile;
import io.iridium4j.forgery.member.MethodBuilder;
import io.iridium4j.forgery.model.AnnotationUse;
import io.iridium4j.openapi.generator.config.GeneratorConfig;
import io.iridium4j.openapi.generator.config.VendorExtensions;
import io.iridium4j.openapi.generator.model.ApiInterfaceModel;
import io.iridium4j.openapi.generator.model.ApiOperationModel;
import io.iridium4j.openapi.generator.model.ApiParameterModel;
import io.iridium4j.openapi.generator.model.ApiRequestBodyModel;

/**
 * Emits {@code @HttpClient} interfaces from grouped OpenAPI operations.
 */
final class ClientApiEmitter {

  private ClientApiEmitter() {
  }

  /**
   * Emits a Forgery {@link SourceFile} defining an {@code @HttpClient} interface for the given API group.
   *
   * @param api       grouped API interface model containing operations to emit
   * @param serverUrl base server URL placed on the {@code @HttpClient} annotation
   * @param config    generator configuration supplying target package details
   * @return generated Java source file for the client interface
   */
  static SourceFile emit(
      final ApiInterfaceModel api,
      final String serverUrl,
      final GeneratorConfig config) {
    final String clientName = api.name() + VendorExtensions.CLIENT_INTERFACE_SUFFIX;

    return Forgery.file(config.apiPackage(), file -> file.interface_(clientName, iface -> {
      iface.public_();
      iface.annotation(AnnotationHelper.generated());
      iface.annotation(httpClientAnnotation(api.tagName(), serverUrl));

      for (final ApiOperationModel operation : api.operations()) {
        iface.method(operation.methodName(), method -> configureMethod(method, operation));
      }
    }));
  }

  private static void configureMethod(final MethodBuilder method, final ApiOperationModel operation) {
    method.public_().abstract_();
    method.returns(operation.clientReturnType());
    method.annotation(requestMappingAnnotation(operation));

    for (final ApiParameterModel parameter : operation.parameters()) {
      method.parameter(
          parameter.type(),
          parameter.javaName(),
          param -> ParameterAnnotationEmitter.configureParameter(param, parameter));
    }

    final ApiRequestBodyModel body = operation.requestBody();
    if (body != null) {
      method.parameter(
          body.type(),
          body.paramName(),
          param -> ParameterAnnotationEmitter.configureBodyParameter(param, body, false));
    }
  }

  private static AnnotationUse httpClientAnnotation(final String name, final String url) {
    return AnnotationHelper.build(IridiumTypes.HTTP_CLIENT, builder -> {
      builder.member("value", name);
      builder.member("url", url);
    });
  }

  private static AnnotationUse requestMappingAnnotation(final ApiOperationModel operation) {
    return AnnotationHelper.build(IridiumTypes.REQUEST_MAPPING, builder -> {
      builder.member("value", operation.fullPath());
      builder.member("method", AnnotationHelper.enumValue(IridiumTypes.REQUEST_METHOD, operation.httpMethod()));

      final ApiRequestBodyModel body = operation.requestBody();
      if (body != null
          && body.mediaType() != null
          && !body.mediaType().isBlank()
          && !VendorExtensions.JSON_MEDIA_TYPE.equalsIgnoreCase(body.mediaType().trim())) {
        builder.member("contentType", body.mediaType().trim());
      }
    });
  }
}
