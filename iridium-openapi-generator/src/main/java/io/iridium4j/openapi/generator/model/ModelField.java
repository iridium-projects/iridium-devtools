package io.iridium4j.openapi.generator.model;

import io.iridium4j.forgery.model.TypeRef;

/**
 * A single field belonging to a generated {@link RecordModel}.
 */
public record ModelField(
  String name,
  String javaName,
  TypeRef type,
  String description,
  boolean required,
  FieldConstraints constraints) {
}
