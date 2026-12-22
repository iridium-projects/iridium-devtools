package cc.asylum.iridium.openapi.generator.model;

import cc.asylum.forgery.model.TypeRef;

/**
 * Model describing an OpenAPI operation request body.
 */
public record ApiRequestBodyModel(
    String paramName,
    TypeRef type,
    boolean required,
    String mediaType,
    String description,
    String example) {
}
