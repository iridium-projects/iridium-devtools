package io.iridium4j.graph.model;

import io.iridium4j.serialization.Serializable;

import java.util.List;

/**
 * A duplicate bean name registered multiple times across modules or registrars.
 *
 * @param name    colliding bean name
 * @param entries individual registrations competing for {@code name}
 */
@Serializable(Serializable.Format.JSON)
public record DuplicateBean(
  String name,
  List<DuplicateBeanEntry> entries
) {
  /**
   * Normalizes the entries list to an immutable list.
   */
  public DuplicateBean {
    entries = entries == null ? List.of() : List.copyOf(entries);
  }
}
