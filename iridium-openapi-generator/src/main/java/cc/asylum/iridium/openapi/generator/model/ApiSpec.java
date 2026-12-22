package cc.asylum.iridium.openapi.generator.model;

import java.util.List;

/**
 * Complete intermediate representation of an OpenAPI specification ready for code generation.
 */
public record ApiSpec(
    String title,
    String version,
    String serverUrl,
    List<ApiInterfaceModel> apis,
    List<ModelType> models) {
}
