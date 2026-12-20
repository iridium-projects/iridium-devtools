package cc.asylum.iridium.graph.diagram.layout;

import cc.asylum.iridium.graph.diagram.model.Diagram;

import java.util.List;

/**
 * Complete positioned diagram ready for PNG or SVG rendering.
 */
public record LayoutResult(
    Diagram diagram,
    double width,
    double height,
    double headerY,
    double legendY,
    List<PositionedGroup> groups,
    List<PositionedNode> nodes,
    List<PositionedEdge> edges
) {
}
