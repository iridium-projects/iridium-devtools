package io.iridium4j.graph.diagram.layout;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * Measures rendered text widths using Java 2D font metrics.
 */
final class TextMeasurer {

  private final Graphics2D g2d;

  /**
   * Creates a text measurer backed by an off-screen antialiased graphics context.
   */
  TextMeasurer() {
    final BufferedImage img = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
    this.g2d = img.createGraphics();
    this.g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
  }

  /**
   * Measures the rendered pixel width of the given text in the specified font.
   *
   * @param text the text to measure, or {@code null}/empty
   * @param font the font used for width measurement
   * @return rendered width in pixels, or {@code 0} if {@code text} is {@code null} or empty
   */
  double width(final String text, final Font font) {
    if (text == null || text.isEmpty()) {
      return 0;
    }
    final FontMetrics fm = g2d.getFontMetrics(font);
    return fm.stringWidth(text);
  }
}
