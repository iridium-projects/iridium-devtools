package io.iridium4j.graph.model;

import io.iridium4j.serialization.Serializable;

/**
 * A single module registration contributing to a duplicate bean name collision.
 *
 * @param type      fully qualified declared bean type
 * @param kind      bean creation kind (e.g. {@code component}, {@code factory}, {@code config}, {@code synthetic})
 * @param registrar fully qualified registrar class that registered this bean
 * @param source    classpath entry containing the registrar
 */
@Serializable(Serializable.Format.JSON)
public record DuplicateBeanEntry(
  String type,
  String kind,
  String registrar,
  String source
) {
}
