package cc.asylum.iridium.graph.diagram;

import java.util.Locale;

/**
 * Output formats supported for UML diagrams generated from a {@link cc.asylum.iridium.graph.model.BeanGraph}.
 */
public enum DiagramFormat {
  /** Scalable Vector Graphics ({@code .svg}). */
  SVG("svg"),
  /** Portable Network Graphics ({@code .png}). */
  PNG("png");

  private final String extension;

  DiagramFormat(final String extension) {
    this.extension = extension;
  }

  /**
   * File extension without leading dot.
   *
   * @return lowercase extension ({@code svg} or {@code png})
   */
  public String extension() {
    return extension;
  }

  /**
   * Parses a format name case-insensitively.
   *
   * @param value format name ({@code svg} or {@code png})
   * @return matching {@link DiagramFormat}
   * @throws IllegalArgumentException if the value is unknown
   */
  public static DiagramFormat parse(final String value) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("Diagram format must not be blank");
    }
    final String normalized = value.trim().toLowerCase(Locale.ROOT);
    for (final DiagramFormat format : values()) {
      if (format.extension.equals(normalized)) {
        return format;
      }
    }
    throw new IllegalArgumentException(
        "Unsupported diagram format '" + value + "' (expected one of: svg, png)");
  }
}
