package io.iridium4j.graph.diagram.layout;

import io.iridium4j.graph.diagram.model.NodeCard;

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
  /**
   * Returns the horizontal center coordinate of this node card.
   *
   * @return x-coordinate at the horizontal midpoint of this node
   */
  public double centerX() {
    return x + width / 2.0;
  }

  /**
   * Returns the bottom y-coordinate of this node card.
   *
   * @return y-coordinate of the node's bottom edge
   */
  public double bottomY() {
    return y + height;
  }
}
