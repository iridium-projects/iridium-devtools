package io.iridium4j.graph.diagram.layout;

import io.iridium4j.graph.diagram.model.EdgeLink;

import java.util.List;

/**
 * Orthogonally routed polyline edge between two positioned nodes.
 *
 * @param edge underlying edge model
 * @param points ordered polyline vertices from source port to target port (at least 2 points)
 * @param labelX label center X coordinate
 * @param labelY label center Y coordinate
 */
public record PositionedEdge(
    EdgeLink edge,
    List<LayoutPoint> points,
    double labelX,
    double labelY
) {
}
