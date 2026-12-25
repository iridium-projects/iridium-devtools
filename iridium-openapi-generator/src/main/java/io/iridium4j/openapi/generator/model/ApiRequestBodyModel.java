package io.iridium4j.openapi.generator.model;

import io.iridium4j.forgery.model.TypeRef;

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
