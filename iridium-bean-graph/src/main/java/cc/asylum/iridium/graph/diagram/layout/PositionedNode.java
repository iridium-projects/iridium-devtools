package cc.asylum.iridium.graph.diagram.layout;

import cc.asylum.iridium.graph.diagram.model.NodeCard;

/**
 * Positioned bean card.
 */
public record PositionedNode(
    NodeCard node,
    double x,
    double y,
    double width,
    double height
) {
  public double centerX() {
    return x + width / 2.0;
  }

  public double bottomY() {
    return y + height;
  }
}
