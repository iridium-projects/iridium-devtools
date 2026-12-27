package io.iridium4j.graph.diagram.model;

import io.iridium4j.core.util.StringUtils;
import io.iridium4j.graph.model.BeanDependency;
import io.iridium4j.graph.model.BeanEdge;
import io.iridium4j.graph.model.BeanGraph;
import io.iridium4j.graph.model.BeanLookupKind;
import io.iridium4j.graph.model.BeanNode;
import io.iridium4j.graph.model.DependencyStatus;
import io.iridium4j.graph.model.GraphSummary;
import io.iridium4j.graph.model.ReadyHook;
import io.iridium4j.graph.model.UnresolvedDependency;

import java.awt.Color;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Factory converting a {@link BeanGraph} into a clean, module-grouped {@link Diagram}.
 */
public final class DiagramModel {

  private static final Pattern JAR_VERSION_SUFFIX = Pattern.compile("-[0-9].*$");

  private DiagramModel() {
  }

  /**
   * Converts a {@link BeanGraph} into a clean {@link Diagram} grouped by module.
   *
   * @param graph the bean graph to visualize
   * @return typed diagram model
   */
  public static Diagram from(final BeanGraph graph) {
    Objects.requireNonNull(graph, "graph must not be null");

    final String project = StringUtils.firstNonBlank(graph.project(), "iridium");

    final List<BeanNode> beans = graph.beans() != null ? graph.beans() : List.of();
    final List<BeanEdge> rawEdges = graph.edges() != null ? graph.edges() : List.of();
    final List<ReadyHook> readyHooks = graph.readyHooks() != null ? graph.readyHooks() : List.of();
    final List<UnresolvedDependency> unresolved = graph.unresolved() != null ? graph.unresolved() : List.of();
    final List<List<String>> cycles = graph.cycles() != null ? graph.cycles() : List.of();

    // Beans referenced by onReady hooks get a subtle badge instead of noisy crossing arrows
    final Set<String> onReadyBeans = new HashSet<>();
    for (final ReadyHook hook : readyHooks) {
      if (hook.referencedBeans() == null) {
        continue;
      }
      for (final BeanDependency dep : hook.referencedBeans()) {
        if (dep.resolvedBeans() != null) {
          onReadyBeans.addAll(dep.resolvedBeans());
        }
      }
    }

    // Group beans by module (derived from classpath source)
    final Map<String, List<NodeCard>> groupedNodes = new LinkedHashMap<>();
    final Map<String, Boolean> primaryFlags = new HashMap<>();
    final Map<String, BeanNode> beansByName = new HashMap<>();
    final Set<NodeKind> presentKinds = new HashSet<>();

    for (final BeanNode bean : beans) {
      beansByName.put(bean.name(), bean);
      final boolean isPrimary = !isJarSource(bean.source());
      final String moduleId = resolveModuleName(bean.source(), project);
      primaryFlags.putIfAbsent(moduleId, isPrimary);

      final NodeKind kind = NodeKind.fromBeanKind(bean.kind());
      presentKinds.add(kind);

      final String displayTitle = StringUtils.firstNonBlank(bean.simpleName(), bean.name());
      final String subtitle = buildSubtitle(bean, displayTitle);

      final NodeCard card = new NodeCard(
          bean.name(),
          displayTitle,
          subtitle,
          kind,
          moduleId,
          onReadyBeans.contains(bean.name()));

      groupedNodes.computeIfAbsent(moduleId, ignored -> new ArrayList<>()).add(card);
    }

    // Build cycle edge lookup
    final Set<String> cyclePairs = new HashSet<>();
    for (final List<String> cycle : cycles) {
      for (int i = 0; i + 1 < cycle.size(); i++) {
        cyclePairs.add(cycle.get(i) + "->" + cycle.get(i + 1));
      }
    }

    // Build edges
    final List<EdgeLink> edges = new ArrayList<>();
    for (final BeanEdge edge : rawEdges) {
      if (!beansByName.containsKey(edge.from()) || !beansByName.containsKey(edge.to())) {
        continue;
      }
      final boolean inCycle = cyclePairs.contains(edge.from() + "->" + edge.to());
      final EdgeStyle style;
      if (inCycle) {
        style = EdgeStyle.CYCLE;
      } else if (edge.lookup() == BeanLookupKind.OPTIONAL) {
        style = EdgeStyle.OPTIONAL;
      } else if (edge.lookup() == BeanLookupKind.ALL) {
        style = EdgeStyle.ALL;
      } else {
        style = EdgeStyle.REQUIRED;
      }

      final String label = buildEdgeLabel(edge, beansByName.get(edge.to()), inCycle);
      edges.add(new EdgeLink(edge.from(), edge.to(), style, label));
    }

    // Add unresolved dependency nodes
    if (!unresolved.isEmpty()) {
      final String issuesModuleId = "Unresolved";
      primaryFlags.putIfAbsent(issuesModuleId, false);
      int idx = 0;
      for (final UnresolvedDependency dep : unresolved) {
        final String uId = "__unresolved_" + idx++;
        final boolean isMissing = dep.status() == DependencyStatus.MISSING;
        final NodeKind kind = isMissing ? NodeKind.MISSING : NodeKind.AMBIGUOUS;
        presentKinds.add(kind);

        final String reqSimple = simpleTypeName(dep.requestedType());
        final String subtitle = isMissing ? "missing bean" : "ambiguous bean";
        groupedNodes.computeIfAbsent(issuesModuleId, ignored -> new ArrayList<>())
            .add(new NodeCard(uId, reqSimple, subtitle, kind, issuesModuleId, false));

        if (beansByName.containsKey(dep.bean())) {
          edges.add(new EdgeLink(
              dep.bean(),
              uId,
              isMissing ? EdgeStyle.MISSING : EdgeStyle.AMBIGUOUS,
              isMissing ? "missing" : "ambiguous"));
        }
        if (!isMissing && dep.candidates() != null) {
          for (final String candidate : dep.candidates()) {
            if (beansByName.containsKey(candidate)) {
              edges.add(new EdgeLink(uId, candidate, EdgeStyle.AMBIGUOUS, "candidate"));
            }
          }
        }
      }
    }

    // Sort groups: primary project module first, then alphabetical, Unresolved last
    final List<ModuleGroup> groups = new ArrayList<>(groupedNodes.size());
    for (final Map.Entry<String, List<NodeCard>> entry : groupedNodes.entrySet()) {
      final String id = entry.getKey();
      final List<NodeCard> cards = entry.getValue();
      cards.sort(Comparator.comparing(NodeCard::title).thenComparing(NodeCard::id));
      groups.add(new ModuleGroup(id, id, primaryFlags.getOrDefault(id, false), List.copyOf(cards)));
    }
    groups.sort((a, b) -> {
      if (a.primary() != b.primary()) {
        return a.primary() ? -1 : 1;
      }
      if ("Unresolved".equals(a.id()) != "Unresolved".equals(b.id())) {
        return "Unresolved".equals(a.id()) ? 1 : -1;
      }
      return a.title().compareToIgnoreCase(b.title());
    });

    final List<NodeKind> orderedKinds = new ArrayList<>();
    for (final NodeKind kind : NodeKind.values()) {
      if (presentKinds.contains(kind)) {
        orderedKinds.add(kind);
      }
    }

    final String summaryLine = buildSummaryLine(graph.summary(), beans.size(), edges.size());

    return new Diagram(
        project,
        summaryLine,
        List.copyOf(groups),
        List.copyOf(edges),
        List.copyOf(orderedKinds));
  }

  private static String buildSubtitle(final BeanNode bean, final String displayTitle) {
    final List<String> parts = new ArrayList<>(2);
    if (bean.supertypes() != null) {
      final List<String> interfaces = bean.supertypes().stream()
          .filter(st -> !StringUtils.blank(st) && !"java.lang.Record".equals(st))
          .map(DiagramModel::simpleTypeName)
          .distinct()
          .toList();
      if (!interfaces.isEmpty()) {
        parts.add(String.join(", ", interfaces));
      }
    }
    if (!displayTitle.equalsIgnoreCase(bean.name())) {
      parts.add(bean.name());
    }
    return String.join(" · ", parts);
  }

  private static String buildEdgeLabel(final BeanEdge edge, final BeanNode target, final boolean inCycle) {
    final List<String> parts = new ArrayList<>(2);
    if (inCycle) {
      parts.add("cycle");
    } else if (edge.lookup() == BeanLookupKind.OPTIONAL) {
      parts.add("optional");
    } else if (edge.lookup() == BeanLookupKind.ALL) {
      parts.add("*");
    }

    final String reqSimple = simpleTypeName(edge.requestedType());
    if (target != null && !reqSimple.isEmpty() && !reqSimple.equals(target.simpleName())) {
      parts.add(reqSimple);
    }
    return String.join(" ", parts);
  }

  private static String buildSummaryLine(final GraphSummary summary, final int beanCount, final int edgeCount) {
    if (summary == null) {
      return beanCount + " beans · " + edgeCount + " dependencies";
    }
    final StringBuilder sb = new StringBuilder();
    sb.append(summary.beanCount()).append(summary.beanCount() == 1 ? " bean" : " beans");
    sb.append(" · ").append(summary.edgeCount()).append(summary.edgeCount() == 1 ? " dependency" : " dependencies");
    sb.append(" · ").append(summary.registrarCount()).append(summary.registrarCount() == 1 ? " module" : " modules");
    if (summary.cycleCount() > 0) {
      sb.append(" · ").append(summary.cycleCount()).append(" cycle(s)");
    }
    if (summary.unresolvedCount() > 0) {
      sb.append(" · ").append(summary.unresolvedCount()).append(" unresolved");
    }
    if (summary.duplicateCount() > 0) {
      sb.append(" · ").append(summary.duplicateCount()).append(" duplicate(s)");
    }
    return sb.toString();
  }

  private static boolean isJarSource(final String source) {
    return source != null && source.trim().endsWith(".jar");
  }

  private static String resolveModuleName(final String source, final String project) {
    if (!isJarSource(source)) {
      return project;
    }
    final String fileName = Path.of(source.trim()).getFileName().toString();
    final String withoutExt = StringUtils.stripSuffix(fileName, ".jar");
    final String moduleName = JAR_VERSION_SUFFIX.matcher(withoutExt).replaceFirst("");
    return moduleName.isBlank() ? withoutExt : moduleName;
  }

  private static String simpleTypeName(final String fqn) {
    return StringUtils.blank(fqn) ? "" : StringUtils.simpleName(fqn);
  }

  /**
   * Formats an AWT {@link Color} as an uppercase hexadecimal RGB string (for example, {@code #3B5B8A}).
   *
   * @param color the color to format
   * @return hexadecimal RGB string prefixed with {@code #}
   */
  static String toHex(final Color color) {
    return String.format("#%02X%02X%02X", color.getRed(), color.getGreen(), color.getBlue());
  }
}
