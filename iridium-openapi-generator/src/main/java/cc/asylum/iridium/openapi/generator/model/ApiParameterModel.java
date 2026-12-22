package cc.asylum.iridium.openapi.generator.model;

import cc.asylum.forgery.model.TypeRef;

/**
 * Model describing a non-body OpenAPI operation parameter.
 */
public record ApiParameterModel(
    String name,
    String javaName,
    ParameterLocation location,
    TypeRef type,
    boolean required,
    String defaultValue,
    String description,
    String example,
    boolean deprecated) {
}
