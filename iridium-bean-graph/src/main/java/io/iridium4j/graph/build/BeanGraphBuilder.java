package io.iridium4j.graph.build;

import io.iridium4j.core.util.ClassLoaderUtils;
import io.iridium4j.core.util.ResourceUtils;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.graph.metadata.BeanDependencyDescriptor;
import io.iridium4j.graph.metadata.BeanDescriptor;
import io.iridium4j.graph.metadata.BeanGraphMetadataListener;
import io.iridium4j.graph.metadata.ModuleBeanMetadata;
import io.iridium4j.graph.metadata.ModuleBeanSource;
import io.iridium4j.graph.metadata.ReadyHookDescriptor;
import io.iridium4j.graph.model.BeanDependency;
import io.iridium4j.graph.model.BeanEdge;
import io.iridium4j.graph.model.BeanGraph;
import io.iridium4j.graph.model.BeanNode;
import io.iridium4j.graph.model.DependencyStatus;
import io.iridium4j.graph.model.DuplicateBean;
import io.iridium4j.graph.model.DuplicateBeanEntry;
import io.iridium4j.graph.model.GraphSummary;
import io.iridium4j.graph.model.ReadyHook;
import io.iridium4j.graph.model.RegistrarInfo;
import io.iridium4j.graph.model.UnresolvedDependency;
import io.iridium4j.serialization.Serializers;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Builds a complete {@link BeanGraph} from {@code META-INF/iridium/bean-graph.json}
 * resources discovered on the classpath.
 */
public final class BeanGraphBuilder {

  private BeanGraphBuilder() {
  }

  /**
   * Discovers all {@code META-INF/iridium/bean-graph.json} resources on the
   * current classpath and builds the resolved {@link BeanGraph}.
   *
   * @param projectName the project name
   * @return the resolved bean graph
   */
  public static BeanGraph build(final String projectName) {
    return build(projectName, ClassLoaderUtils.current(BeanGraphBuilder.class));
  }

  /**
   * Discovers all {@code META-INF/iridium/bean-graph.json} resources visible to
   * the given class loader and builds the resolved {@link BeanGraph}.
   *
   * @param projectName the project name
   * @param classLoader the class loader to scan
   * @return the resolved bean graph
   */
  public static BeanGraph build(final String projectName, final ClassLoader classLoader) {
    final List<ModuleBeanSource> modules = new ArrayList<>();
    try {
      final Enumeration<URL> resources = classLoader.getResources(BeanGraphMetadataListener.RESOURCE_PATH);
      while (resources.hasMoreElements()) {
        final URL url = resources.nextElement();
        try (InputStream stream = url.openStream()) {
          final String json = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
          final ModuleBeanMetadata metadata = Serializers.json()
              .deserialize(json, ModuleBeanMetadata.class)
              .unwrap();
          modules.add(new ModuleBeanSource(metadata, ResourceUtils.resolveSource(url, BeanGraphMetadataListener.RESOURCE_PATH)));
        }
      }
    } catch (final IOException exception) {
      throw new UncheckedIOException("Failed to load " + BeanGraphMetadataListener.RESOURCE_PATH, exception);
    }
    return build(projectName, modules);
  }

  /**
   * Builds a resolved {@link BeanGraph} from the supplied module metadata
   * sources.
   *
   * @param projectName the project name
   * @param modules the module bean metadata sources to merge
   * @return the resolved bean graph
   */
  public static BeanGraph build(final String projectName, final Collection<ModuleBeanSource> modules) {
    final List<RegistrarInfo> registrars = new ArrayList<>();
    final Map<String, DiscoveredBean> beansByName = new LinkedHashMap<>();
    final Map<String, List<DiscoveredBean>> occurrencesByName = new LinkedHashMap<>();
    final List<DiscoveredReadyHook> discoveredHooks = new ArrayList<>();
    final Set<String> seenRegistrars = new LinkedHashSet<>();

    for (final ModuleBeanSource entry : modules) {
      final ModuleBeanMetadata metadata = entry.metadata();
      final String registrar = metadata.registrar();
      final String source = entry.source();
      if (seenRegistrars.add(registrar + "@" + source)) {
        registrars.add(new RegistrarInfo(registrar, source));
      }

      for (final BeanDescriptor bean : metadata.beans()) {
        final DiscoveredBean discovered = new DiscoveredBean(bean, registrar, source);
        final DiscoveredBean existing = beansByName.get(bean.name());
        if (existing == null
            || !"default".equals(bean.kind())
            || "default".equals(existing.descriptor().kind())) {
          beansByName.put(bean.name(), discovered);
        }
        occurrencesByName.computeIfAbsent(bean.name(), ignored -> new ArrayList<>()).add(discovered);
      }

      for (final ReadyHookDescriptor hook : metadata.readyHooks()) {
        discoveredHooks.add(new DiscoveredReadyHook(hook, registrar, source));
      }
    }

    final List<DuplicateBean> duplicates = detectDuplicates(occurrencesByName);
    return assemble(projectName, registrars, List.copyOf(beansByName.values()), discoveredHooks, duplicates);
  }

  private static List<DuplicateBean> detectDuplicates(final Map<String, List<DiscoveredBean>> occurrencesByName) {
    final List<DuplicateBean> duplicates = new ArrayList<>();
    for (final Map.Entry<String, List<DiscoveredBean>> entry : occurrencesByName.entrySet()) {
      final List<DiscoveredBean> occurrences = entry.getValue();
      if (occurrences.size() <= 1
          || isBenignSyntheticGroup(occurrences)
          || isBenignDefaultOverride(occurrences)) {
        continue;
      }

      final List<DuplicateBeanEntry> duplicateEntries = occurrences.stream()
          .map(occ -> new DuplicateBeanEntry(
              occ.descriptor().type(),
              occ.descriptor().kind(),
              occ.registrar(),
              occ.source()))
          .toList();
      duplicates.add(new DuplicateBean(entry.getKey(), duplicateEntries));
    }

    return List.copyOf(duplicates);
  }

  private static boolean isBenignSyntheticGroup(final List<DiscoveredBean> occurrences) {
    final String firstType = occurrences.getFirst().descriptor().type();
    for (final DiscoveredBean occurrence : occurrences) {
      if (!"synthetic".equals(occurrence.descriptor().kind())) {
        return false;
      }
      if (!Objects.equals(firstType, occurrence.descriptor().type())) {
        return false;
      }
    }

    return true;
  }

  private static boolean isBenignDefaultOverride(final List<DiscoveredBean> occurrences) {
    int defaultCount = 0;
    int nonDefaultCount = 0;
    for (final DiscoveredBean occurrence : occurrences) {
      if ("default".equals(occurrence.descriptor().kind())) {
        defaultCount++;
      } else {
        nonDefaultCount++;
      }
    }
    return defaultCount >= 1 && nonDefaultCount == 1;
  }

  private static BeanGraph assemble(
      final String projectName,
      final List<RegistrarInfo> registrars,
      final List<DiscoveredBean> discoveredBeans,
      final List<DiscoveredReadyHook> discoveredHooks,
      final List<DuplicateBean> duplicates
  ) {
    final List<BeanEdge> edges = new ArrayList<>();
    final Set<BeanEdge> edgeSet = new LinkedHashSet<>();
    final List<UnresolvedDependency> unresolved = new ArrayList<>();
    final Map<String, List<BeanDependency>> resolvedByBean = new LinkedHashMap<>();
    final Map<String, Set<String>> dependentsByBean = new LinkedHashMap<>();
    final Map<String, Set<String>> adjacency = new LinkedHashMap<>();

    for (final DiscoveredBean discovered : discoveredBeans) {
      final String name = discovered.descriptor().name();
      dependentsByBean.put(name, new LinkedHashSet<>());
      adjacency.put(name, new LinkedHashSet<>());
    }

    for (final DiscoveredBean discovered : discoveredBeans) {
      final BeanDescriptor bean = discovered.descriptor();
      final List<BeanDependency> resolvedDeps = new ArrayList<>();
      for (final BeanDependencyDescriptor dep : bean.dependencies()) {
        final BeanDependency resolved = resolveDependency(dep, discoveredBeans);
        resolvedDeps.add(resolved);

        if (resolved.status() == DependencyStatus.MISSING || resolved.status() == DependencyStatus.AMBIGUOUS) {
          unresolved.add(new UnresolvedDependency(
              bean.name(),
              dep.lookup(),
              dep.type(),
              resolved.status(),
              resolved.resolvedBeans()));
        }

        if (resolved.status() == DependencyStatus.RESOLVED) {
          for (final String target : resolved.resolvedBeans()) {
            final BeanEdge edge = new BeanEdge(bean.name(), target, dep.lookup(), dep.type());
            if (edgeSet.add(edge)) {
              edges.add(edge);
            }
            adjacency.get(bean.name()).add(target);
            dependentsByBean.get(target).add(bean.name());
          }
        }
      }
      resolvedByBean.put(bean.name(), List.copyOf(resolvedDeps));
    }

    final List<BeanNode> nodes = new ArrayList<>(discoveredBeans.size());
    final List<String> rootBeans = new ArrayList<>();
    final List<String> leafBeans = new ArrayList<>();

    for (final DiscoveredBean discovered : discoveredBeans) {
      final BeanDescriptor bean = discovered.descriptor();
      final List<String> dependents = List.copyOf(dependentsByBean.get(bean.name()));
      final List<BeanDependency> deps = resolvedByBean.get(bean.name());
      if (dependents.isEmpty()) {
        rootBeans.add(bean.name());
      }
      if (adjacency.get(bean.name()).isEmpty()) {
        leafBeans.add(bean.name());
      }
      nodes.add(new BeanNode(
          bean.name(),
          bean.type(),
          StringUtils.simpleName(bean.type()),
          StringUtils.packageName(bean.type()),
          bean.kind(),
          discovered.registrar(),
          discovered.source(),
          bean.supertypes(),
          deps,
          dependents));
    }

    final List<ReadyHook> readyHooks = new ArrayList<>(discoveredHooks.size());
    for (final DiscoveredReadyHook hook : discoveredHooks) {
      final List<BeanDependency> refs = hook.descriptor().dependencies().stream()
          .map(dep -> resolveDependency(dep, discoveredBeans))
          .toList();
      readyHooks.add(new ReadyHook(hook.registrar(), hook.source(), refs));
    }

    final List<List<String>> cycles = detectCycles(adjacency);
    final GraphSummary summary = new GraphSummary(
        nodes.size(),
        edges.size(),
        registrars.size(),
        readyHooks.size(),
        cycles.size(),
        unresolved.size(),
        duplicates.size(),
        List.copyOf(rootBeans),
        List.copyOf(leafBeans));

    return new BeanGraph(
        projectName,
        List.copyOf(registrars),
        List.copyOf(nodes),
        List.copyOf(edges),
        List.copyOf(readyHooks),
        cycles,
        List.copyOf(unresolved),
        duplicates,
        summary);
  }

  private static BeanDependency resolveDependency(
      final BeanDependencyDescriptor dep,
      final List<DiscoveredBean> beans
  ) {
    final List<DiscoveredBean> matchedBeans = new ArrayList<>();
    for (final DiscoveredBean candidate : beans) {
      if (matchesType(dep.type(), candidate.descriptor())) {
        matchedBeans.add(candidate);
      }
    }

    final boolean hasNonDefault = matchedBeans.stream()
        .anyMatch(candidate -> !"default".equals(candidate.descriptor().kind()));
    final List<String> matches = matchedBeans.stream()
        .filter(candidate -> !hasNonDefault || !"default".equals(candidate.descriptor().kind()))
        .map(candidate -> candidate.descriptor().name())
        .toList();

    final DependencyStatus status = switch (dep.lookup()) {
      case SINGLE -> {
        if (matches.isEmpty()) {
          yield DependencyStatus.MISSING;
        }
        yield matches.size() == 1 ? DependencyStatus.RESOLVED : DependencyStatus.AMBIGUOUS;
      }
      case OPTIONAL -> {
        if (matches.isEmpty()) {
          yield DependencyStatus.OPTIONAL_EMPTY;
        }
        yield matches.size() == 1 ? DependencyStatus.RESOLVED : DependencyStatus.AMBIGUOUS;
      }
      case ALL -> DependencyStatus.RESOLVED;
    };

    return new BeanDependency(dep.lookup(), dep.type(), List.copyOf(matches), status);
  }

  private static boolean matchesType(final String requestedType, final BeanDescriptor candidate) {
    if ("java.lang.Object".equals(requestedType)) {
      return true;
    }
    if (requestedType.equals(candidate.type())) {
      return true;
    }
    return candidate.supertypes().contains(requestedType);
  }

  private static List<List<String>> detectCycles(final Map<String, Set<String>> adjacency) {
    final Set<String> visited = new LinkedHashSet<>();
    final Set<String> onStack = new LinkedHashSet<>();
    final List<String> path = new ArrayList<>();
    final Set<String> seenKeys = new LinkedHashSet<>();
    final List<List<String>> cycles = new ArrayList<>();

    for (final String node : adjacency.keySet()) {
      if (!visited.contains(node)) {
        dfs(node, adjacency, visited, onStack, path, seenKeys, cycles);
      }
    }
    return List.copyOf(cycles);
  }

  private static void dfs(
      final String current,
      final Map<String, Set<String>> adjacency,
      final Set<String> visited,
      final Set<String> onStack,
      final List<String> path,
      final Set<String> seenKeys,
      final List<List<String>> cycles
  ) {
    visited.add(current);
    onStack.add(current);
    path.add(current);

    for (final String next : adjacency.getOrDefault(current, Set.of())) {
      if (onStack.contains(next)) {
        final int start = path.indexOf(next);
        if (start >= 0) {
          final List<String> ring = new ArrayList<>(path.subList(start, path.size()));
          final String key = canonicalCycleKey(ring);
          if (seenKeys.add(key)) {
            ring.add(next);
            cycles.add(List.copyOf(ring));
          }
        }
      } else if (!visited.contains(next)) {
        dfs(next, adjacency, visited, onStack, path, seenKeys, cycles);
      }
    }

    path.removeLast();
    onStack.remove(current);
  }

  private static String canonicalCycleKey(final List<String> ring) {
    if (ring.isEmpty()) {
      return "";
    }
    int minIndex = 0;
    for (int i = 1; i < ring.size(); i++) {
      if (ring.get(i).compareTo(ring.get(minIndex)) < 0) {
        minIndex = i;
      }
    }
    final StringBuilder sb = new StringBuilder();
    for (int i = 0; i < ring.size(); i++) {
      if (i > 0) {
        sb.append("->");
      }
      sb.append(ring.get((minIndex + i) % ring.size()));
    }
    return sb.toString();
  }
}
