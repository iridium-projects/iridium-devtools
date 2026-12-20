package cc.asylum.iridium.graph.diagram.model;

import java.awt.Color;

/**
 * Visual style of a dependency arrow.
 */
public enum EdgeStyle {
  REQUIRED(new Color(0x3F, 0x4A, 0x5A), false, false),
  OPTIONAL(new Color(0x5A, 0x65, 0x77), true, false),
  ALL(new Color(0x3F, 0x4A, 0x5A), false, false),
  CYCLE(new Color(0xA6, 0x26, 0x26), false, true),
  MISSING(new Color(0xA6, 0x26, 0x26), true, false),
  AMBIGUOUS(new Color(0xA8, 0x4B, 0x1A), true, false);

  private final Color color;
  private final boolean dashed;
  private final boolean bold;

  EdgeStyle(final Color color, final boolean dashed, final boolean bold) {
    this.color = color;
    this.dashed = dashed;
    this.bold = bold;
  }

  public Color color() {
    return color;
  }

  public String colorHex() {
    return DiagramModel.toHex(color);
  }

  public boolean dashed() {
    return dashed;
  }

  public boolean bold() {
    return bold;
  }
}
