package cc.asylum.iridium.graph.diagram.render;

import cc.asylum.iridium.graph.diagram.layout.DiagramLayout;
import cc.asylum.iridium.graph.diagram.layout.LayoutPoint;
import cc.asylum.iridium.graph.diagram.layout.LayoutResult;
import cc.asylum.iridium.graph.diagram.layout.PositionedEdge;
import cc.asylum.iridium.graph.diagram.layout.PositionedGroup;
import cc.asylum.iridium.graph.diagram.layout.PositionedNode;
import cc.asylum.iridium.graph.diagram.model.EdgeStyle;
import cc.asylum.iridium.graph.diagram.model.NodeCard;
import cc.asylum.iridium.graph.diagram.model.NodeKind;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * Renders a {@link LayoutResult} to a crisp technical UML PNG image using Java 2D.
 */
public final class PngRenderer {

  private static final double SCALE = 2.0;
  private static final double ARROW_LEN = 8.0;
  private static final double ARROW_HALF_W = 4.2;

  private static final Color BG_COLOR = Color.WHITE;
  private static final Color TEXT_PRIMARY = new Color(0x1E, 0x24, 0x2B);
  private static final Color TEXT_SECONDARY = new Color(0x57, 0x60, 0x6A);
  private static final Color GROUP_FILL = new Color(0xFA, 0xFB, 0xFC);
  private static final Color GROUP_BORDER = new Color(0xB8, 0xC1, 0xCC);
  private static final Color NODE_BORDER = new Color(0x6E, 0x77, 0x81);
  private static final Color DIVIDER_COLOR = new Color(0xD0, 0xD7, 0xDE);
  private static final Color LABEL_BG = Color.WHITE;

  private PngRenderer() {
  }

  /**
   * Renders the positioned diagram to PNG bytes.
   *
   * @param layout computed layout
   * @return PNG image bytes
   * @throws IOException if PNG encoding fails
   */
  public static byte[] render(final LayoutResult layout) throws IOException {
    final int imgW = Math.max(1, (int) Math.ceil(layout.width() * SCALE));
    final int imgH = Math.max(1, (int) Math.ceil(layout.height() * SCALE));

    final BufferedImage image = new BufferedImage(imgW, imgH, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = image.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
      g.scale(SCALE, SCALE);

      g.setColor(BG_COLOR);
      g.fill(new Rectangle2D.Double(0, 0, layout.width(), layout.height()));

      drawHeader(g, layout);

      if (layout.groups().isEmpty()) {
        drawEmptyState(g, layout);
      } else {
        for (final PositionedGroup group : layout.groups()) {
          drawGroup(g, group);
        }
        for (final PositionedEdge edge : layout.edges()) {
          drawEdge(g, edge);
        }
        for (final PositionedNode node : layout.nodes()) {
          drawNode(g, node);
        }
        drawLegend(g, layout);
      }
    } finally {
      g.dispose();
    }

    try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      ImageIO.write(image, "png", out);
      return out.toByteArray();
    }
  }

  private static void drawHeader(final Graphics2D g, final LayoutResult layout) {
    final double x = 28;
    g.setFont(DiagramLayout.TITLE_FONT);
    g.setColor(TEXT_PRIMARY);
    g.drawString(layout.diagram().title(), (float) x, (float) (layout.headerY() + 16));

    g.setFont(DiagramLayout.SUBTITLE_HEADER_FONT);
    g.setColor(TEXT_SECONDARY);
    g.drawString(layout.diagram().summaryLine(), (float) x, (float) (layout.headerY() + 33));
  }

  private static void drawEmptyState(final Graphics2D g, final LayoutResult layout) {
    g.setFont(DiagramLayout.NODE_TITLE_FONT);
    g.setColor(TEXT_SECONDARY);
    g.drawString("No beans discovered.", 28f, (float) (layout.headerY() + 74));
  }

  private static void drawGroup(final Graphics2D g, final PositionedGroup pg) {
    final Rectangle2D box = new Rectangle2D.Double(pg.x(), pg.y(), pg.width(), pg.height());
    g.setColor(GROUP_FILL);
    g.fill(box);
    g.setColor(GROUP_BORDER);
    g.setStroke(new BasicStroke(1.0f));
    g.draw(box);

    // Classic UML package header separator
    g.setColor(new Color(0xEA, 0xEE, 0xF2));
    g.fill(new Rectangle2D.Double(pg.x() + 0.5, pg.y() + 0.5, pg.width() - 1.0, 24));
    g.setColor(GROUP_BORDER);
    g.draw(new Line2D.Double(pg.x(), pg.y() + 24.5, pg.x() + pg.width(), pg.y() + 24.5));

    g.setFont(DiagramLayout.GROUP_FONT);
    g.setColor(TEXT_PRIMARY);
    g.drawString(pg.group().title(), (float) (pg.x() + 10), (float) (pg.y() + 16));
  }

  private static void drawNode(final Graphics2D g, final PositionedNode pn) {
    final NodeCard card = pn.node();
    final double x = pn.x();
    final double y = pn.y();
    final double w = pn.width();
    final double h = pn.height();
    final String metaLine = DiagramLayout.buildMetaLine(card);
    final boolean hasMeta = !metaLine.isEmpty();

    // Box fill
    g.setColor(Color.WHITE);
    g.fill(new Rectangle2D.Double(x, y, w, h));

    // Tinted UML header band
    final double headerH = hasMeta ? DiagramLayout.NODE_HEADER_H : h;
    g.setColor(card.kind().fill());
    g.fill(new Rectangle2D.Double(x, y, w, headerH));

    // Top 2px accent rule
    g.setColor(card.kind().accent());
    g.fill(new Rectangle2D.Double(x, y, w, 2.5));

    // Compartment divider
    if (hasMeta) {
      g.setColor(DIVIDER_COLOR);
      g.setStroke(new BasicStroke(1.0f));
      g.draw(new Line2D.Double(x, y + headerH, x + w, y + headerH));
    }

    // Crisp 1px UML border
    final Color borderColor = (card.kind() == NodeKind.MISSING || card.kind() == NodeKind.AMBIGUOUS)
        ? card.kind().accent()
        : NODE_BORDER;
    g.setColor(borderColor);
    g.setStroke(new BasicStroke(1.0f));
    g.draw(new Rectangle2D.Double(x, y, w, h));

    // Centered class name in header
    g.setFont(DiagramLayout.NODE_TITLE_FONT);
    final FontMetrics titleFm = g.getFontMetrics();
    final double titleX = x + (w - titleFm.stringWidth(card.title())) / 2.0;
    final double titleY = y + 2 + (headerH - 2 - titleFm.getHeight()) / 2.0 + titleFm.getAscent();
    g.setColor(TEXT_PRIMARY);
    g.drawString(card.title(), (float) titleX, (float) titleY);

    // Secondary compartment text (interfaces / onReady)
    if (hasMeta) {
      g.setFont(DiagramLayout.NODE_SUBTITLE_FONT);
      final FontMetrics metaFm = g.getFontMetrics();
      final double metaX = x + (w - metaFm.stringWidth(metaLine)) / 2.0;
      final double metaY = y + headerH + (h - headerH - metaFm.getHeight()) / 2.0 + metaFm.getAscent();
      g.setColor(TEXT_SECONDARY);
      g.drawString(metaLine, (float) metaX, (float) metaY);
    }
  }

  private static void drawEdge(final Graphics2D g, final PositionedEdge pe) {
    final List<LayoutPoint> pts = pe.points();
    if (pts.size() < 2) {
      return;
    }

    final EdgeStyle style = pe.edge().style();
    g.setColor(style.color());
    final float strokeWidth = style.bold() ? 1.8f : 1.2f;
    if (style.dashed()) {
      g.setStroke(new BasicStroke(
          strokeWidth, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[] {5f, 3.5f}, 0f));
    } else {
      g.setStroke(new BasicStroke(strokeWidth, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
    }

    final LayoutPoint tip = pts.get(pts.size() - 1);
    final LayoutPoint prev = pts.get(pts.size() - 2);
    final double dx = tip.x() - prev.x();
    final double dy = tip.y() - prev.y();
    final double len = Math.hypot(dx, dy);
    final double ux = len > 0 ? dx / len : 0;
    final double uy = len > 0 ? dy / len : 1;

    // Stop the line stem cleanly at the base of the arrowhead so it meets dead-center
    final double stemEndX = tip.x() - ux * ARROW_LEN;
    final double stemEndY = tip.y() - uy * ARROW_LEN;

    final Path2D polyline = new Path2D.Double();
    polyline.moveTo(pts.get(0).x(), pts.get(0).y());
    for (int i = 1; i < pts.size() - 1; i++) {
      polyline.lineTo(pts.get(i).x(), pts.get(i).y());
    }
    polyline.lineTo(stemEndX, stemEndY);
    g.draw(polyline);

    // Crisp filled arrowhead centered exactly on the final orthogonal segment
    final double px = -uy;
    final double py = ux;
    final Path2D arrow = new Path2D.Double();
    arrow.moveTo(tip.x(), tip.y());
    arrow.lineTo(stemEndX + px * ARROW_HALF_W, stemEndY + py * ARROW_HALF_W);
    arrow.lineTo(stemEndX - px * ARROW_HALF_W, stemEndY - py * ARROW_HALF_W);
    arrow.closePath();
    g.fill(arrow);

    final String label = pe.edge().label();
    if (label != null && !label.isBlank()) {
      g.setFont(DiagramLayout.EDGE_LABEL_FONT);
      final FontMetrics fm = g.getFontMetrics();
      final double tw = fm.stringWidth(label);
      final double th = fm.getHeight();
      final double lx = pe.labelX() - tw / 2.0 - 3;
      final double ly = pe.labelY() - th / 2.0 - 1;

      g.setColor(LABEL_BG);
      g.fill(new Rectangle2D.Double(lx, ly, tw + 6, th + 2));
      g.setColor(style.color());
      g.drawString(label, (float) (pe.labelX() - tw / 2.0), (float) (ly + fm.getAscent() + 1));
    }
  }

  private static void drawLegend(final Graphics2D g, final LayoutResult layout) {
    double x = 28;
    final double y = layout.legendY();
    g.setFont(DiagramLayout.LEGEND_FONT);
    final FontMetrics fm = g.getFontMetrics();

    for (final NodeKind kind : layout.diagram().presentKinds()) {
      g.setColor(kind.fill());
      g.fill(new Rectangle2D.Double(x, y + 2, 12, 10));
      g.setColor(kind.accent());
      g.fill(new Rectangle2D.Double(x, y + 2, 12, 2.5));
      g.setColor(NODE_BORDER);
      g.setStroke(new BasicStroke(0.8f));
      g.draw(new Rectangle2D.Double(x, y + 2, 12, 10));

      g.setColor(TEXT_SECONDARY);
      g.drawString(kind.label(), (float) (x + 17), (float) (y + 11));
      x += 17 + fm.stringWidth(kind.label()) + 18;
    }
  }
}
