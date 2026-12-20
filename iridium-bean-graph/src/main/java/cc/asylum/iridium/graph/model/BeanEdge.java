package cc.asylum.iridium.graph.model;

import cc.asylum.iridium.serialization.Serializable;

/**
 * Directed dependency edge in the bean graph.
 *
 * @param from dependent bean name
 * @param to target dependency bean name
 * @param lookup lookup strategy
 * @param requestedType requested bean type
 */
@Serializable(Serializable.Format.JSON)
public record BeanEdge(
    String from,
    String to,
    BeanLookupKind lookup,
    String requestedType
) {
}
