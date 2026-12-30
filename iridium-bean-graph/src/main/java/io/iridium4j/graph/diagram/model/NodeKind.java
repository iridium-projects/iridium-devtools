package io.iridium4j.graph.diagram.model;

import java.awt.Color;
import java.util.Locale;

/**
 * Visual kind of a UML bean box, determining its restrained header tint and border accent.
 */
public enum NodeKind {
  COMPONENT("component", new Color(0x3B, 0x5B, 0x8A), new Color(0xEE, 0xF2, 0xF7)),
  CONFIG("config", new Color(0x8A, 0x62, 0x20), new Color(0xF7, 0xF3, 0xEA)),
  FACTORY("factory", new Color(0x5E, 0x4B, 0x8B), new Color(0xF2, 0xF0, 0xF7)),
  CUSTOM("custom", new Color(0x2F, 0x6F, 0x67), new Color(0xEC, 0xF4, 0xF3)),
  DEFAULT("default", new Color(0x52, 0x67, 0x7A), new Color(0xF0, 0xF4, 0xF7)),
  SYNTHETIC("synthetic", new Color(0x6B, 0x72, 0x80), new Color(0xF3, 0xF4, 0xF6)),
  SHUTDOWN_HOOK("shutdownHook", new Color(0x4B, 0x55, 0x63), new Color(0xF1, 0xF3, 0xF5)),
  MISSING("missing", new Color(0xA6, 0x26, 0x26), new Color(0xFA, 0xEC, 0xEC)),
  AMBIGUOUS("ambiguous", new Color(0xA8, 0x4B, 0x1A), new Color(0xFA, 0xF0, 0xE8));

  private final String label;
  private final Color accent;
  private final Color fill;

  NodeKind(final String label, final Color accent, final Color fill) {
    this.label = label;
    this.accent = accent;
    this.fill = fill;
  }

  /**
   * Returns the human-readable legend label for this node kind.
   *
   * @return display label
   */
  public String label() {
    return label;
  }

  /**
   * Returns the border and accent color for this node kind.
   *
   * @return accent color
   */
  public Color accent() {
    return accent;
  }

  /**
   * Returns the header fill tint color for this node kind.
   *
   * @return fill color
   */
  public Color fill() {
    return fill;
  }

  /**
   * Returns the hexadecimal RGB string for this node kind's accent color.
   *
   * @return uppercase hex accent color prefixed with {@code #}
   */
  public String accentHex() {
    return DiagramModel.toHex(accent);
  }

  /**
   * Returns the hexadecimal RGB string for this node kind's fill color.
   *
   * @return uppercase hex fill color prefixed with {@code #}
   */
  public String fillHex() {
    return DiagramModel.toHex(fill);
  }

  /**
   * Maps a bean kind string to the corresponding {@link NodeKind}, defaulting to {@link #COMPONENT}.
   *
   * @param kind raw bean kind string, or {@code null}
   * @return matching {@link NodeKind}, or {@link #COMPONENT} when unrecognized or {@code null}
   */
  public static NodeKind fromBeanKind(final String kind) {
    if (kind == null) {
      return COMPONENT;
    }
    return switch (kind.trim().toLowerCase(Locale.ROOT)) {
      case "config" -> CONFIG;
      case "factory" -> FACTORY;
      case "custom" -> CUSTOM;
      case "default" -> DEFAULT;
      case "synthetic" -> SYNTHETIC;
      case "shutdownhook", "shutdown_hook", "shutdown-hook" -> SHUTDOWN_HOOK;
      default -> COMPONENT;
    };
  }
}
