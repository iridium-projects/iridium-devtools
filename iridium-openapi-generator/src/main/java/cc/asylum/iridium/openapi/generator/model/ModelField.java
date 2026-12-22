package cc.asylum.iridium.openapi.generator.model;

import cc.asylum.forgery.model.TypeRef;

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
