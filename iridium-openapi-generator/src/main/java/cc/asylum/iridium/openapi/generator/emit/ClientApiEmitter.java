package cc.asylum.iridium.openapi.generator.emit;

import cc.asylum.forgery.Forgery;
import cc.asylum.forgery.SourceFile;
import cc.asylum.forgery.member.MethodBuilder;
import cc.asylum.forgery.model.AnnotationUse;
import cc.asylum.iridium.openapi.generator.config.GeneratorConfig;
import cc.asylum.iridium.openapi.generator.config.VendorExtensions;
import cc.asylum.iridium.openapi.generator.model.ApiInterfaceModel;
import cc.asylum.iridium.openapi.generator.model.ApiOperationModel;
import cc.asylum.iridium.openapi.generator.model.ApiParameterModel;
import cc.asylum.iridium.openapi.generator.model.ApiRequestBodyModel;

/**
 * Emits {@code @HttpClient} interfaces from grouped OpenAPI operations.
 */
final class ClientApiEmitter {

  private ClientApiEmitter() {
  }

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
    method.returns(operation.returnType());
    method.annotation(requestMappingAnnotation(operation));

    for (final ApiParameterModel parameter : operation.parameters()) {
      method.parameter(parameter.type(), parameter.javaName());
    }

    final ApiRequestBodyModel body = operation.requestBody();
    if (body != null) {
      method.parameter(body.type(), body.paramName());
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
    });
  }
}
