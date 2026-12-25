package io.iridium4j.openapi.generator.model;

import io.iridium4j.forgery.model.TypeRef;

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
