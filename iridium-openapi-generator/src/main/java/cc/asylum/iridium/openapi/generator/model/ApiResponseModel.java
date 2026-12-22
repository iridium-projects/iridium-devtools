package cc.asylum.iridium.openapi.generator.model;

import cc.asylum.forgery.model.TypeRef;

/**
 * Model describing a single OpenAPI operation response.
 */
public record ApiResponseModel(
    String code,
    String description,
    String mediaType,
    TypeRef bodyType,
    String example) {
}
