package cc.asylum.iridium.openapi.generator.parse;

import cc.asylum.iridium.openapi.generator.config.GeneratorConfig;
import cc.asylum.iridium.openapi.generator.config.VendorExtensions;
import cc.asylum.iridium.openapi.generator.model.ApiInterfaceModel;
import cc.asylum.iridium.openapi.generator.model.ApiOperationModel;
import cc.asylum.iridium.openapi.generator.model.ApiSpec;
import cc.asylum.iridium.openapi.generator.model.ModelType;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import io.swagger.v3.parser.core.models.SwaggerParseResult;

import java.util.List;
import java.util.Set;

/**
 * Parses an OpenAPI 3 YAML or JSON file into the generator's {@link ApiSpec} model.
 */
public final class OpenApiSpecParser {

  private OpenApiSpecParser() {
  }

  public static ApiSpec parse(final GeneratorConfig config) {
    final OpenAPI openApi = readOpenApi(config.inputSpec().toString());
    final SchemaTypeResolver typeResolver = new SchemaTypeResolver(config.modelPackage());
    final Set<String> xmlSchemas = XmlUsageCollector.collect(openApi);
    final List<ModelType> models = ModelExtractor.extract(openApi, typeResolver, xmlSchemas);
    final List<ApiOperationModel> operations = OperationExtractor.extract(openApi, typeResolver);
    final List<ApiInterfaceModel> apis = OperationGrouper.group(openApi, operations, config);

    final Info info = openApi.getInfo();
    final String title = info == null || info.getTitle() == null ? "API" : info.getTitle();
    final String version = info == null || info.getVersion() == null ? "1.0.0" : info.getVersion();
    final String serverUrl = resolveServerUrl(openApi);

    return new ApiSpec(title, version, serverUrl, apis, models);
  }

  private static OpenAPI readOpenApi(final String location) {
    final ParseOptions options = new ParseOptions();
    options.setResolve(true);
    options.setResolveFully(false);

    final SwaggerParseResult result = new OpenAPIV3Parser().readLocation(location, null, options);
    if (result == null || result.getOpenAPI() == null) {
      final String details = result == null || result.getMessages() == null
          ? "no parser details"
          : String.join("; ", result.getMessages());
      throw new IllegalArgumentException("Failed to parse OpenAPI spec '" + location + "': " + details);
    }
    return result.getOpenAPI();
  }

  private static String resolveServerUrl(final OpenAPI openApi) {
    if (openApi.getServers() == null || openApi.getServers().isEmpty()) {
      return VendorExtensions.DEFAULT_CLIENT_URL;
    }
    final String url = openApi.getServers().getFirst().getUrl();
    return url == null || url.isBlank() ? VendorExtensions.DEFAULT_CLIENT_URL : url;
  }
}
