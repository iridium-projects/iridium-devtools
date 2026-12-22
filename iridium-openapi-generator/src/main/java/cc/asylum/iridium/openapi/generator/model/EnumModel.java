package cc.asylum.iridium.openapi.generator.model;

import java.util.List;

/**
 * Generated Java enum model corresponding to an OpenAPI string enum schema.
 */
public record EnumModel(
    String name,
    String description,
    List<String> values) implements ModelType {
}
