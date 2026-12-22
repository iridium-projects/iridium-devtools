package cc.asylum.iridium.openapi.generator.model;

/**
 * Sealed hierarchy of generated OpenAPI schema models.
 */
public sealed interface ModelType permits RecordModel, EnumModel {

  String name();

  String description();
}
