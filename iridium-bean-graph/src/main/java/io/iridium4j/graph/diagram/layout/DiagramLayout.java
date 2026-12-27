package io.iridium4j.graph.diagram.layout;

import io.iridium4j.graph.diagram.model.Diagram;
import io.iridium4j.graph.diagram.model.EdgeLink;
import io.iridium4j.graph.diagram.model.ModuleGroup;
import io.iridium4j.graph.diagram.model.NodeCard;

import java.awt.Font;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java hierarchical layered layout engine for {@link Diagram}.
 * Groups beans by module, assigns topological layers top-to-bottom, minimizes
 * crossings with barycenter ordering, and routes crisp orthogonal elbow edges.
 */
public final class DiagramLayout {

  public static final Font TITLE_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 16);
  public static final Font SUBTITLE_HEADER_FONT = new Font(Font.MONOSPACED, Font.PLAIN, 11);
  public static final Font GROUP_FONT = new Font(Font.MONOSPACED, Font.BOLD, 11);
  public static final Font NODE_TITLE_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 12);
  public static final Font NODE_SUBTITLE_FONT = new Font(Font.MONOSPACED, Font.PLAIN, 10);
  public static final Font BADGE_FONT = new Font(Font.MONOSPACED, Font.PLAIN, 9);
  public static final Font EDGE_LABEL_FONT = new Font(Font.MONOSPACED, Font.PLAIN, 10);
  public static final Font LEGEND_FONT = new Font(Font.MONOSPACED, Font.PLAIN, 10);

  public static final double NODE_HEADER_H = 30;

  private static final double CANVAS_PAD_X = 28;
  private static final double CANVAS_PAD_TOP = 24;
  private static final double CANVAS_PAD_BOTTOM = 24;
  private static final double HEADER_HEIGHT = 48;
  private static final double LEGEND_HEIGHT = 30;

  private static final double GROUP_HEADER_H = 26;
  private static final double GROUP_PAD_X = 20;
  private static final double GROUP_PAD_TOP = 16;
  private static final double GROUP_PAD_BOTTOM = 20;
  private static final double GROUP_GAP_X = 28;

  private static final double NODE_MIN_W = 148;
  private static final double NODE_PAD_X = 12;
  private static final double NODE_H_DOUBLE = 52;
  private static final double NODE_GAP_X = 26;
  private static final double LAYER_GAP_Y = 58;
  private static final int MAX_NODES_PER_ROW = 4;

  private DiagramLayout() {
  }

  /**
   * Computes coordinates for all groups, nodes, and orthogonally routed edges.
   *
   * @param diagram the typed diagram model
   * @return positioned layout result
   */
  public static LayoutResult compute(final Diagram diagram) {
    final TextMeasurer measurer = new TextMeasurer();

    if (diagram.groups().isEmpty()) {
      final double width = Math.max(400, measurer.width(diagram.title(), TITLE_FONT) + CANVAS_PAD_X * 2);
      final double height = CANVAS_PAD_TOP + HEADER_HEIGHT + 64 + CANVAS_PAD_BOTTOM;
      return new LayoutResult(
          diagram,
          width,
          height,
          CANVAS_PAD_TOP,
          height - CANVAS_PAD_BOTTOM,
          List.of(),
          List.of(),
          List.of());
    }

    final Map<String, double[]> nodeSizes = new HashMap<>();
    for (final ModuleGroup group : diagram.groups()) {
      for (final NodeCard node : group.nodes()) {
        nodeSizes.put(node.id(), measureNode(node, measurer));
      }
    }

    final Map<String, List<String>> outgoing = new HashMap<>();
    final Map<String, List<String>> incoming = new HashMap<>();
    for (final ModuleGroup group : diagram.groups()) {
      for (final NodeCard node : group.nodes()) {
        outgoing.put(node.id(), new ArrayList<>());
        incoming.put(node.id(), new ArrayList<>());
      }
    }
    for (final EdgeLink edge : diagram.edges()) {
      if (outgoing.containsKey(edge.fromId()) && incoming.containsKey(edge.toId())
          && !edge.fromId().equals(edge.toId())) {
        outgoing.get(edge.fromId()).add(edge.toId());
        incoming.get(edge.toId()).add(edge.fromId());
      }
    }

    final Map<String, Integer> globalLayers = computeLayers(outgoing);

    final List<PositionedGroup> positionedGroups = new ArrayList<>();
    final Map<String, PositionedNode> positionedNodeMap = new LinkedHashMap<>();

    double cursorX = CANVAS_PAD_X;
    final double groupsTopY = CANVAS_PAD_TOP + HEADER_HEIGHT;
    double maxGroupHeight = 0;

    for (final ModuleGroup group : diagram.groups()) {
      final Map<Integer, List<NodeCard>> rawLayers = new HashMap<>();
      for (final NodeCard node : group.nodes()) {
        final int layer = globalLayers.getOrDefault(node.id(), 0);
        rawLayers.computeIfAbsent(layer, ignored -> new ArrayList<>()).add(node);
      }

      final List<Integer> sortedLayerKeys = rawLayers.keySet().stream().sorted().toList();
      final List<List<NodeCard>> layers = new ArrayList<>();
      for (final int key : sortedLayerKeys) {
        final List<NodeCard> row = new ArrayList<>(rawLayers.get(key));
        row.sort(Comparator.comparing(NodeCard::title));
        if (row.size() > MAX_NODES_PER_ROW) {
          for (int i = 0; i < row.size(); i += MAX_NODES_PER_ROW) {
            layers.add(new ArrayList<>(row.subList(i, Math.min(i + MAX_NODES_PER_ROW, row.size()))));
          }
        } else {
          layers.add(row);
        }
      }

      minimizeCrossings(layers, outgoing, incoming);

      double maxRowWidth = measurer.width(group.title(), GROUP_FONT) + 24;
      final double[] rowWidths = new double[layers.size()];
      final double[] rowHeights = new double[layers.size()];

      for (int r = 0; r < layers.size(); r++) {
        final List<NodeCard> row = layers.get(r);
        double w = 0;
        double h = 0;
        for (int c = 0; c < row.size(); c++) {
          final double[] sz = nodeSizes.get(row.get(c).id());
          if (c > 0) {
            w += NODE_GAP_X;
          }
          w += sz[0];
          h = Math.max(h, sz[1]);
        }
        rowWidths[r] = w;
        rowHeights[r] = h;
        maxRowWidth = Math.max(maxRowWidth, w);
      }

      final double groupWidth = maxRowWidth + GROUP_PAD_X * 2;
      double totalNodesH = 0;
      for (int r = 0; r < layers.size(); r++) {
        if (r > 0) {
          totalNodesH += LAYER_GAP_Y;
        }
        totalNodesH += rowHeights[r];
      }
      final double groupHeight = GROUP_HEADER_H + GROUP_PAD_TOP + totalNodesH + GROUP_PAD_BOTTOM;

      positionedGroups.add(new PositionedGroup(group, cursorX, groupsTopY, groupWidth, groupHeight));

      double rowY = groupsTopY + GROUP_HEADER_H + GROUP_PAD_TOP;
      for (int r = 0; r < layers.size(); r++) {
        final List<NodeCard> row = layers.get(r);
        double nodeX = cursorX + (groupWidth - rowWidths[r]) / 2.0;
        for (final NodeCard node : row) {
          final double[] sz = nodeSizes.get(node.id());
          final double nodeY = rowY + (rowHeights[r] - sz[1]) / 2.0;
          positionedNodeMap.put(node.id(), new PositionedNode(node, nodeX, nodeY, sz[0], sz[1]));
          nodeX += sz[0] + NODE_GAP_X;
        }
        rowY += rowHeights[r] + LAYER_GAP_Y;
      }

      maxGroupHeight = Math.max(maxGroupHeight, groupHeight);
      cursorX += groupWidth + GROUP_GAP_X;
    }

    final double uniformGroupHeight = maxGroupHeight;
    final List<PositionedGroup> alignedGroups = positionedGroups.stream()
        .map(g -> new PositionedGroup(g.group(), g.x(), g.y(), g.width(), uniformGroupHeight))
        .toList();

    final List<PositionedEdge> positionedEdges = routeOrthogonalEdges(diagram.edges(), positionedNodeMap);

    final double contentWidth = cursorX - GROUP_GAP_X + CANVAS_PAD_X;
    final double titleWidth = Math.max(
        measurer.width(diagram.title(), TITLE_FONT),
        measurer.width(diagram.summaryLine(), SUBTITLE_HEADER_FONT)) + CANVAS_PAD_X * 2;
    final double canvasWidth = Math.max(contentWidth, Math.max(titleWidth, 480));
    final double legendY = groupsTopY + uniformGroupHeight + 18;
    final double canvasHeight = legendY + LEGEND_HEIGHT + CANVAS_PAD_BOTTOM;

    return new LayoutResult(
        diagram,
        canvasWidth,
        canvasHeight,
        CANVAS_PAD_TOP,
        legendY,
        alignedGroups,
        List.copyOf(positionedNodeMap.values()),
        positionedEdges);
  }

  private static double[] measureNode(final NodeCard node, final TextMeasurer measurer) {
    final double titleW = measurer.width(node.title(), NODE_TITLE_FONT);
    final String metaLine = buildMetaLine(node);
    final double metaW = metaLine.isEmpty() ? 0 : measurer.width(metaLine, NODE_SUBTITLE_FONT);
    final double width = Math.max(NODE_MIN_W, Math.max(titleW, metaW) + NODE_PAD_X * 2);
    final double height = metaLine.isEmpty() ? NODE_HEADER_H : NODE_H_DOUBLE;
    return new double[] {width, height};
  }

  /**
   * Builds the secondary metadata line displayed beneath a node card's title from its subtitle
   * and {@code onReady} hook status.
   *
   * @param node the node card whose metadata line is formatted
   * @return formatted metadata line, or an empty string when neither subtitle nor {@code onReady} is present
   */
  public static String buildMetaLine(final NodeCard node) {
    final boolean hasSub = node.subtitle() != null && !node.subtitle().isBlank();
    if (hasSub && node.onReady()) {
      return node.subtitle() + " · onReady";
    }
    if (hasSub) {
      return node.subtitle();
    }
    return node.onReady() ? "onReady" : "";
  }

  private static Map<String, Integer> computeLayers(final Map<String, List<String>> outgoing) {
    final Set<String> backEdges = new HashSet<>();
    final Set<String> visited = new HashSet<>();
    final Set<String> active = new HashSet<>();
    for (final String node : outgoing.keySet()) {
      if (!visited.contains(node)) {
        dfsBackEdges(node, outgoing, visited, active, backEdges);
      }
    }

    final Map<String, Integer> inDegree = new HashMap<>();
    for (final String node : outgoing.keySet()) {
      inDegree.put(node, 0);
    }
    for (final Map.Entry<String, List<String>> entry : outgoing.entrySet()) {
      final String from = entry.getKey();
      for (final String to : entry.getValue()) {
        if (!backEdges.contains(from + "->" + to)) {
          inDegree.merge(to, 1, Integer::sum);
        }
      }
    }

    final Map<String, Integer> layer = new HashMap<>();
    final Deque<String> queue = new ArrayDeque<>();
    for (final Map.Entry<String, Integer> entry : inDegree.entrySet()) {
      if (entry.getValue() == 0) {
        queue.add(entry.getKey());
        layer.put(entry.getKey(), 0);
      }
    }

    while (!queue.isEmpty()) {
      final String current = queue.poll();
      final int currentLayer = layer.getOrDefault(current, 0);
      for (final String target : outgoing.getOrDefault(current, List.of())) {
        if (backEdges.contains(current + "->" + target)) {
          continue;
        }
        layer.merge(target, currentLayer + 1, Math::max);
        final int remaining = inDegree.merge(target, -1, Integer::sum);
        if (remaining == 0) {
          queue.add(target);
        }
      }
    }

    for (final String node : outgoing.keySet()) {
      layer.putIfAbsent(node, 0);
    }
    return layer;
  }

  private static void dfsBackEdges(
      final String node,
      final Map<String, List<String>> outgoing,
      final Set<String> visited,
      final Set<String> active,
      final Set<String> backEdges) {
    visited.add(node);
    active.add(node);
    for (final String next : outgoing.getOrDefault(node, List.of())) {
      if (active.contains(next)) {
        backEdges.add(node + "->" + next);
      } else if (!visited.contains(next)) {
        dfsBackEdges(next, outgoing, visited, active, backEdges);
      }
    }
    active.remove(node);
  }

  private static void minimizeCrossings(
      final List<List<NodeCard>> layers,
      final Map<String, List<String>> outgoing,
      final Map<String, List<String>> incoming) {
    if (layers.size() <= 1) {
      return;
    }
    for (int pass = 0; pass < 3; pass++) {
      for (int r = 1; r < layers.size(); r++) {
        orderByBarycenter(layers.get(r), layers.get(r - 1), incoming);
      }
      for (int r = layers.size() - 2; r >= 0; r--) {
        orderByBarycenter(layers.get(r), layers.get(r + 1), outgoing);
      }
    }
  }

  private static void orderByBarycenter(
      final List<NodeCard> targetRow,
      final List<NodeCard> referenceRow,
      final Map<String, List<String>> neighbors) {
    final Map<String, Integer> refPos = new HashMap<>();
    for (int i = 0; i < referenceRow.size(); i++) {
      refPos.put(referenceRow.get(i).id(), i);
    }

    final Map<String, Double> barycenters = new HashMap<>();
    for (int i = 0; i < targetRow.size(); i++) {
      final String id = targetRow.get(i).id();
      double sum = 0;
      int count = 0;
      for (final String neighbor : neighbors.getOrDefault(id, List.of())) {
        final Integer pos = refPos.get(neighbor);
        if (pos != null) {
          sum += pos;
          count++;
        }
      }
      barycenters.put(id, count > 0 ? sum / count : i);
    }

    targetRow.sort(Comparator.comparingDouble((NodeCard n) -> barycenters.get(n.id()))
        .thenComparing(NodeCard::title));
  }

  private static List<PositionedEdge> routeOrthogonalEdges(
      final List<EdgeLink> edges,
      final Map<String, PositionedNode> nodes) {
    final Map<String, List<EdgeLink>> outEdges = new HashMap<>();
    final Map<String, List<EdgeLink>> inEdges = new HashMap<>();
    for (final EdgeLink edge : edges) {
      if (nodes.containsKey(edge.fromId()) && nodes.containsKey(edge.toId())) {
        outEdges.computeIfAbsent(edge.fromId(), ignored -> new ArrayList<>()).add(edge);
        inEdges.computeIfAbsent(edge.toId(), ignored -> new ArrayList<>()).add(edge);
      }
    }

    for (final List<EdgeLink> list : outEdges.values()) {
      list.sort(Comparator.comparingDouble(e -> nodes.get(e.toId()).centerX()));
    }
    for (final List<EdgeLink> list : inEdges.values()) {
      list.sort(Comparator.comparingDouble(e -> nodes.get(e.fromId()).centerX()));
    }

    // Track horizontal bus lanes per vertical band so parallel horizontal segments don't overlap
    final Map<Long, List<double[]>> busLanesByBand = new HashMap<>();
    final List<PositionedEdge> result = new ArrayList<>(edges.size());

    for (final EdgeLink edge : edges) {
      final PositionedNode from = nodes.get(edge.fromId());
      final PositionedNode to = nodes.get(edge.toId());
      if (from == null || to == null) {
        continue;
      }

      final List<EdgeLink> fromList = outEdges.get(edge.fromId());
      final List<EdgeLink> toList = inEdges.get(edge.toId());
      final int outIdx = fromList.indexOf(edge);
      final int inIdx = toList.indexOf(edge);

      final double x1 = portX(from, outIdx, fromList.size());
      final double x2 = portX(to, inIdx, toList.size());

      if (to.y() >= from.bottomY() - 2) {
        final double y1 = from.bottomY();
        final double y2 = to.y();

        if (Math.abs(x1 - x2) < 1.5) {
          final List<LayoutPoint> pts = List.of(new LayoutPoint(x1, y1), new LayoutPoint(x2, y2));
          result.add(new PositionedEdge(edge, pts, x1, (y1 + y2) / 2.0));
        } else {
          final double busY = allocateBusY(busLanesByBand, y1, y2, Math.min(x1, x2), Math.max(x1, x2));
          final List<LayoutPoint> pts = List.of(
              new LayoutPoint(x1, y1),
              new LayoutPoint(x1, busY),
              new LayoutPoint(x2, busY),
              new LayoutPoint(x2, y2));
          result.add(new PositionedEdge(edge, pts, (x1 + x2) / 2.0, busY));
        }
      } else if (from.y() >= to.bottomY() - 2) {
        // Upward / cycle edge: crisp orthogonal loop around the right side
        final double sx = from.x() + from.width();
        final double sy = from.y() + from.height() / 2.0;
        final double tx = to.x() + to.width();
        final double ty = to.y() + to.height() / 2.0;
        final double sideX = Math.max(sx, tx) + 22;
        final List<LayoutPoint> pts = List.of(
            new LayoutPoint(sx, sy),
            new LayoutPoint(sideX, sy),
            new LayoutPoint(sideX, ty),
            new LayoutPoint(tx, ty));
        result.add(new PositionedEdge(edge, pts, sideX, (sy + ty) / 2.0));
      } else {
        // Same-row / cross-module horizontal edge
        final boolean leftToRight = from.centerX() <= to.centerX();
        final double sx = leftToRight ? from.x() + from.width() : from.x();
        final double sy = from.y() + from.height() / 2.0;
        final double tx = leftToRight ? to.x() : to.x() + to.width();
        final double ty = to.y() + to.height() / 2.0;
        if (Math.abs(sy - ty) < 1.5) {
          final List<LayoutPoint> pts = List.of(new LayoutPoint(sx, sy), new LayoutPoint(tx, ty));
          result.add(new PositionedEdge(edge, pts, (sx + tx) / 2.0, sy - 8));
        } else {
          final double midX = (sx + tx) / 2.0;
          final List<LayoutPoint> pts = List.of(
              new LayoutPoint(sx, sy),
              new LayoutPoint(midX, sy),
              new LayoutPoint(midX, ty),
              new LayoutPoint(tx, ty));
          result.add(new PositionedEdge(edge, pts, midX, (sy + ty) / 2.0));
        }
      }
    }

    return result;
  }

  private static double allocateBusY(
      final Map<Long, List<double[]>> lanesByBand,
      final double y1,
      final double y2,
      final double minX,
      final double maxX) {
    final long bandKey = Math.round(y2 / 10.0);
    final List<double[]> used = lanesByBand.computeIfAbsent(bandKey, ignored -> new ArrayList<>());
    final double minY = y1 + 14.0;
    final double maxY = y2 - 18.0;
    final double centerY = (minY + maxY) / 2.0;

    if (maxY <= minY) {
      return (y1 + y2) / 2.0;
    }

    final double[] candidateOffsets = {0, -9, 9, -18, 18};
    for (final double offset : candidateOffsets) {
      final double candidateY = Math.max(minY, Math.min(maxY, centerY + offset));
      boolean overlaps = false;
      for (final double[] existing : used) {
        if (Math.abs(existing[0] - candidateY) < 6.0 && maxX >= existing[1] - 4 && minX <= existing[2] + 4) {
          overlaps = true;
          break;
        }
      }
      if (!overlaps) {
        used.add(new double[] {candidateY, minX, maxX});
        return candidateY;
      }
    }

    used.add(new double[] {centerY, minX, maxX});
    return centerY;
  }

  private static double portX(final PositionedNode node, final int index, final int total) {
    if (total <= 1) {
      return node.centerX();
    }
    final double usableWidth = Math.max(24, node.width() - 36);
    final double step = usableWidth / (total - 1);
    return node.x() + 18 + index * step;
  }
}
