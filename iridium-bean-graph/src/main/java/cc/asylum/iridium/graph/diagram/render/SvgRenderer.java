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
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * Renders a {@link LayoutResult} to a technical UML SVG document using the JDK XML DOM API
 * ({@link org.w3c.dom.Document}) and serializes it with {@link Transformer}.
 */
public final class SvgRenderer {

  private static final String SVG_NS = "http://www.w3.org/2000/svg";
  private static final String SANS_FONT = "Liberation Sans, DejaVu Sans, Helvetica, Arial, sans-serif";
  private static final String MONO_FONT = "JetBrains Mono, DejaVu Sans Mono, Menlo, Consolas, monospace";
  private static final double ARROW_LEN = 8.0;
  private static final double ARROW_HALF_W = 4.2;

  private SvgRenderer() {
  }

  /**
   * Renders the positioned diagram to UTF-8 SVG bytes.
   *
   * @param layout computed layout
   * @return UTF-8 SVG XML bytes
   * @throws IOException if XML construction or serialization fails
   */
  public static byte[] render(final LayoutResult layout) throws IOException {
    final Document doc = createDocument();
    final Element svg = doc.createElementNS(SVG_NS, "svg");
    svg.setAttribute("xmlns", SVG_NS);
    svg.setAttribute("width", fmt(layout.width()));
    svg.setAttribute("height", fmt(layout.height()));
    svg.setAttribute("viewBox", "0 0 " + fmt(layout.width()) + " " + fmt(layout.height()));
    doc.appendChild(svg);

    final Element bg = rect(doc, 0, 0, layout.width(), layout.height());
    bg.setAttribute("fill", "#FFFFFF");
    svg.appendChild(bg);

    appendHeader(doc, svg, layout);

    if (layout.groups().isEmpty()) {
      svg.appendChild(text(doc, 28, layout.headerY() + 74, "No beans discovered.", SANS_FONT, 12, false, "#57606A"));
    } else {
      final Element groupsLayer = doc.createElementNS(SVG_NS, "g");
      groupsLayer.setAttribute("id", "modules");
      for (final PositionedGroup group : layout.groups()) {
        appendGroup(doc, groupsLayer, group);
      }
      svg.appendChild(groupsLayer);

      final Element edgesLayer = doc.createElementNS(SVG_NS, "g");
      edgesLayer.setAttribute("id", "dependencies");
      for (final PositionedEdge edge : layout.edges()) {
        appendEdge(doc, edgesLayer, edge);
      }
      svg.appendChild(edgesLayer);

      final Element nodesLayer = doc.createElementNS(SVG_NS, "g");
      nodesLayer.setAttribute("id", "beans");
      for (final PositionedNode node : layout.nodes()) {
        appendNode(doc, nodesLayer, node);
      }
      svg.appendChild(nodesLayer);

      appendLegend(doc, svg, layout);
    }

    return serialize(doc);
  }

  private static void appendHeader(final Document doc, final Element parent, final LayoutResult layout) {
    final Element g = doc.createElementNS(SVG_NS, "g");
    g.appendChild(text(doc, 28, layout.headerY() + 16, layout.diagram().title(), SANS_FONT, 16, true, "#1E242B"));
    g.appendChild(text(doc, 28, layout.headerY() + 33, layout.diagram().summaryLine(), MONO_FONT, 11, false, "#57606A"));
    parent.appendChild(g);
  }

  private static void appendGroup(final Document doc, final Element parent, final PositionedGroup pg) {
    final Element g = doc.createElementNS(SVG_NS, "g");

    final Element box = rect(doc, pg.x(), pg.y(), pg.width(), pg.height());
    box.setAttribute("fill", "#FAFBFC");
    box.setAttribute("stroke", "#B8C1CC");
    box.setAttribute("stroke-width", "1");
    g.appendChild(box);

    final Element headerBg = rect(doc, pg.x() + 0.5, pg.y() + 0.5, pg.width() - 1.0, 24);
    headerBg.setAttribute("fill", "#EAEEF2");
    g.appendChild(headerBg);

    final Element divider = line(doc, pg.x(), pg.y() + 24.5, pg.x() + pg.width(), pg.y() + 24.5, "#B8C1CC", "1");
    g.appendChild(divider);

    g.appendChild(text(doc, pg.x() + 10, pg.y() + 16, pg.group().title(), MONO_FONT, 11, true, "#1E242B"));
    parent.appendChild(g);
  }

  private static void appendNode(final Document doc, final Element parent, final PositionedNode pn) {
    final NodeCard card = pn.node();
    final String metaLine = DiagramLayout.buildMetaLine(card);
    final boolean hasMeta = !metaLine.isEmpty();
    final double headerH = hasMeta ? DiagramLayout.NODE_HEADER_H : pn.height();

    final Element g = doc.createElementNS(SVG_NS, "g");

    final Element bg = rect(doc, pn.x(), pn.y(), pn.width(), pn.height());
    bg.setAttribute("fill", "#FFFFFF");
    g.appendChild(bg);

    final Element headerFill = rect(doc, pn.x(), pn.y(), pn.width(), headerH);
    headerFill.setAttribute("fill", card.kind().fillHex());
    g.appendChild(headerFill);

    final Element accent = rect(doc, pn.x(), pn.y(), pn.width(), 2.5);
    accent.setAttribute("fill", card.kind().accentHex());
    g.appendChild(accent);

    if (hasMeta) {
      g.appendChild(line(doc, pn.x(), pn.y() + headerH, pn.x() + pn.width(), pn.y() + headerH, "#D0D7DE", "1"));
    }

    final Element border = rect(doc, pn.x(), pn.y(), pn.width(), pn.height());
    border.setAttribute("fill", "none");
    border.setAttribute("stroke",
        card.kind() == NodeKind.MISSING || card.kind() == NodeKind.AMBIGUOUS
            ? card.kind().accentHex()
            : "#6E7781");
    border.setAttribute("stroke-width", "1");
    g.appendChild(border);

    final Element title = text(
        doc, pn.centerX(), pn.y() + headerH / 2.0 + 4.5, card.title(), SANS_FONT, 12, true, "#1E242B");
    title.setAttribute("text-anchor", "middle");
    g.appendChild(title);

    if (hasMeta) {
      final Element meta = text(
          doc,
          pn.centerX(),
          pn.y() + headerH + (pn.height() - headerH) / 2.0 + 3.5,
          metaLine,
          MONO_FONT,
          10,
          false,
          "#57606A");
      meta.setAttribute("text-anchor", "middle");
      g.appendChild(meta);
    }

    parent.appendChild(g);
  }

  private static void appendEdge(final Document doc, final Element parent, final PositionedEdge pe) {
    final List<LayoutPoint> pts = pe.points();
    if (pts.size() < 2) {
      return;
    }

    final EdgeStyle style = pe.edge().style();
    final Element g = doc.createElementNS(SVG_NS, "g");

    final LayoutPoint tip = pts.get(pts.size() - 1);
    final LayoutPoint prev = pts.get(pts.size() - 2);
    final double dx = tip.x() - prev.x();
    final double dy = tip.y() - prev.y();
    final double len = Math.hypot(dx, dy);
    final double ux = len > 0 ? dx / len : 0;
    final double uy = len > 0 ? dy / len : 1;

    final double stemEndX = tip.x() - ux * ARROW_LEN;
    final double stemEndY = tip.y() - uy * ARROW_LEN;

    final StringBuilder polyPoints = new StringBuilder();
    for (int i = 0; i < pts.size() - 1; i++) {
      if (i > 0) {
        polyPoints.append(' ');
      }
      polyPoints.append(fmt(pts.get(i).x())).append(',').append(fmt(pts.get(i).y()));
    }
    polyPoints.append(' ').append(fmt(stemEndX)).append(',').append(fmt(stemEndY));

    final Element polyline = doc.createElementNS(SVG_NS, "polyline");
    polyline.setAttribute("points", polyPoints.toString());
    polyline.setAttribute("fill", "none");
    polyline.setAttribute("stroke", style.colorHex());
    polyline.setAttribute("stroke-width", style.bold() ? "1.8" : "1.2");
    polyline.setAttribute("stroke-linejoin", "miter");
    if (style.dashed()) {
      polyline.setAttribute("stroke-dasharray", "5,3.5");
    }
    g.appendChild(polyline);

    final double px = -uy;
    final double py = ux;
    final Element arrow = doc.createElementNS(SVG_NS, "polygon");
    arrow.setAttribute("points", String.format(
        Locale.ROOT,
        "%.1f,%.1f %.1f,%.1f %.1f,%.1f",
        tip.x(), tip.y(),
        stemEndX + px * ARROW_HALF_W, stemEndY + py * ARROW_HALF_W,
        stemEndX - px * ARROW_HALF_W, stemEndY - py * ARROW_HALF_W));
    arrow.setAttribute("fill", style.colorHex());
    g.appendChild(arrow);

    final String label = pe.edge().label();
    if (label != null && !label.isBlank()) {
      final double estW = label.length() * 6.2 + 8;
      final Element bg = rect(doc, pe.labelX() - estW / 2.0, pe.labelY() - 7, estW, 14);
      bg.setAttribute("fill", "#FFFFFF");
      g.appendChild(bg);

      final Element lbl = text(doc, pe.labelX(), pe.labelY() + 3.5, label, MONO_FONT, 10, false, style.colorHex());
      lbl.setAttribute("text-anchor", "middle");
      g.appendChild(lbl);
    }

    parent.appendChild(g);
  }

  private static void appendLegend(final Document doc, final Element parent, final LayoutResult layout) {
    final Element g = doc.createElementNS(SVG_NS, "g");
    g.setAttribute("id", "legend");
    double x = 28;
    final double y = layout.legendY();

    for (final NodeKind kind : layout.diagram().presentKinds()) {
      final Element swatchBg = rect(doc, x, y + 2, 12, 10);
      swatchBg.setAttribute("fill", kind.fillHex());
      g.appendChild(swatchBg);

      final Element swatchTop = rect(doc, x, y + 2, 12, 2.5);
      swatchTop.setAttribute("fill", kind.accentHex());
      g.appendChild(swatchTop);

      final Element swatchBorder = rect(doc, x, y + 2, 12, 10);
      swatchBorder.setAttribute("fill", "none");
      swatchBorder.setAttribute("stroke", "#6E7781");
      swatchBorder.setAttribute("stroke-width", "0.8");
      g.appendChild(swatchBorder);

      g.appendChild(text(doc, x + 17, y + 11, kind.label(), MONO_FONT, 10, false, "#57606A"));
      x += 17 + kind.label().length() * 6.2 + 18;
    }

    parent.appendChild(g);
  }

  private static Element rect(final Document doc, final double x, final double y, final double w, final double h) {
    final Element el = doc.createElementNS(SVG_NS, "rect");
    el.setAttribute("x", fmt(x));
    el.setAttribute("y", fmt(y));
    el.setAttribute("width", fmt(w));
    el.setAttribute("height", fmt(h));
    return el;
  }

  private static Element line(
      final Document doc,
      final double x1,
      final double y1,
      final double x2,
      final double y2,
      final String stroke,
      final String width) {
    final Element el = doc.createElementNS(SVG_NS, "line");
    el.setAttribute("x1", fmt(x1));
    el.setAttribute("y1", fmt(y1));
    el.setAttribute("x2", fmt(x2));
    el.setAttribute("y2", fmt(y2));
    el.setAttribute("stroke", stroke);
    el.setAttribute("stroke-width", width);
    return el;
  }

  private static Element text(
      final Document doc,
      final double x,
      final double y,
      final String content,
      final String fontFamily,
      final int fontSize,
      final boolean bold,
      final String fill) {
    final Element el = doc.createElementNS(SVG_NS, "text");
    el.setAttribute("x", fmt(x));
    el.setAttribute("y", fmt(y));
    el.setAttribute("font-family", fontFamily);
    el.setAttribute("font-size", Integer.toString(fontSize));
    if (bold) {
      el.setAttribute("font-weight", "600");
    }
    el.setAttribute("fill", fill);
    el.setTextContent(content);
    return el;
  }

  private static Document createDocument() throws IOException {
    try {
      final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      factory.setNamespaceAware(true);
      factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      final DocumentBuilder builder = factory.newDocumentBuilder();
      return builder.newDocument();
    } catch (final ParserConfigurationException exception) {
      throw new IOException("Failed to initialize SVG XML document builder", exception);
    }
  }

  private static byte[] serialize(final Document doc) throws IOException {
    try {
      final TransformerFactory factory = TransformerFactory.newInstance();
      factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      final Transformer transformer = factory.newTransformer();
      transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
      transformer.setOutputProperty(OutputKeys.INDENT, "yes");
      transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");

      final ByteArrayOutputStream out = new ByteArrayOutputStream();
      transformer.transform(new DOMSource(doc), new StreamResult(out));
      return out.toByteArray();
    } catch (final TransformerException exception) {
      throw new IOException("Failed to serialize SVG document", exception);
    }
  }

  private static String fmt(final double value) {
    return String.format(Locale.ROOT, "%.1f", value);
  }
}
