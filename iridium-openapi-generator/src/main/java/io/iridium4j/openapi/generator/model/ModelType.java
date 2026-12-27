package io.iridium4j.openapi.generator.model;

/**
 * Sealed hierarchy of generated OpenAPI schema models.
 */
public sealed interface ModelType permits RecordModel, EnumModel {

  /**
   * Returns the generated Java simple type name for this model.
   *
   * @return PascalCase Java type name
   */
  String name();

  /**
   * Returns the optional OpenAPI schema description for this model.
   *
   * @return schema description, or {@code null} if none was specified
   */
  String description();
}
