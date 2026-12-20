package cc.asylum.iridium.graph.diagram.model;

/**
 * A directed dependency link between two cards.
 *
 * @param fromId source node identifier
 * @param toId target node identifier
 * @param style visual arrow style
 * @param label optional short edge label
 */
public record EdgeLink(
    String fromId,
    String toId,
    EdgeStyle style,
    String label
) {
}
