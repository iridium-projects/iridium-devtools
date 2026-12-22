package cc.asylum.iridium.openapi.generator.model;

import java.util.List;

/**
 * Generated Java record model corresponding to an OpenAPI object schema.
 */
public record RecordModel(
    String name,
    String description,
    boolean supportsXml,
    List<ModelField> fields) implements ModelType {
}
