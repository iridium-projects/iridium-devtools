package io.iridium4j.openapi.generator.model;

import io.iridium4j.forgery.model.TypeRef;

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
