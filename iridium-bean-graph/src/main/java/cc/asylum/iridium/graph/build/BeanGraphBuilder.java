package cc.asylum.iridium.graph.build;

import cc.asylum.iridium.graph.metadata.BeanDependencyDescriptor;
import cc.asylum.iridium.graph.metadata.BeanDescriptor;
import cc.asylum.iridium.graph.metadata.BeanGraphMetadataListener;
import cc.asylum.iridium.graph.metadata.ModuleBeanMetadata;
import cc.asylum.iridium.graph.metadata.ModuleBeanSource;
import cc.asylum.iridium.graph.metadata.ReadyHookDescriptor;
import cc.asylum.iridium.graph.model.BeanDependency;
import cc.asylum.iridium.graph.model.BeanEdge;
import cc.asylum.iridium.graph.model.BeanGraph;
import cc.asylum.iridium.graph.model.BeanNode;
import cc.asylum.iridium.graph.model.DependencyStatus;
import cc.asylum.iridium.graph.model.GraphSummary;
import cc.asylum.iridium.graph.model.ReadyHook;
import cc.asylum.iridium.graph.model.RegistrarInfo;
import cc.asylum.iridium.graph.model.UnresolvedDependency;
import cc.asylum.iridium.serialization.Serializers;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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
    final ClassLoader loader = Thread.currentThread().getContextClassLoader();
    return build(projectName, loader != null ? loader : BeanGraphBuilder.class.getClassLoader());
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
          modules.add(new ModuleBeanSource(metadata, resolveSource(url)));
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
        beansByName.put(bean.name(), new DiscoveredBean(bean, registrar, source));
      }

      for (final ReadyHookDescriptor hook : metadata.readyHooks()) {
        discoveredHooks.add(new DiscoveredReadyHook(hook, registrar, source));
      }
    }

    return assemble(projectName, registrars, List.copyOf(beansByName.values()), discoveredHooks);
  }

  private static BeanGraph assemble(
      final String projectName,
      final List<RegistrarInfo> registrars,
      final List<DiscoveredBean> discoveredBeans,
      final List<DiscoveredReadyHook> discoveredHooks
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
          simpleName(bean.type()),
          packageName(bean.type()),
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
        summary);
  }

  private static BeanDependency resolveDependency(
      final BeanDependencyDescriptor dep,
      final List<DiscoveredBean> beans
  ) {
    final List<String> matches = new ArrayList<>();
    for (final DiscoveredBean candidate : beans) {
      if (matchesType(dep.type(), candidate.descriptor())) {
        matches.add(candidate.descriptor().name());
      }
    }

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

  private static String resolveSource(final URL resourceUrl) {
    final String raw = resourceUrl.toString();
    try {
      if ("jar".equals(resourceUrl.getProtocol())) {
        final int bang = raw.indexOf("!/");
        final String jarPart = bang > 4 ? raw.substring(4, bang) : raw;
        final Path path = Path.of(URI.create(jarPart));
        return path.getFileName() == null ? path.toString() : path.getFileName().toString();
      }
      if ("file".equals(resourceUrl.getProtocol())) {
        final Path file = Path.of(resourceUrl.toURI());
        final String suffix = BeanGraphMetadataListener.RESOURCE_PATH;
        final String normalized = file.toString().replace('\\', '/');
        if (normalized.endsWith("/" + suffix)) {
          return normalized.substring(0, normalized.length() - suffix.length() - 1);
        }
        return file.toString();
      }
    } catch (final Exception ignored) {
      // Fall through to raw URL string
    }
    return raw;
  }

  private static String simpleName(final String fqcn) {
    final int dot = fqcn.lastIndexOf('.');
    return dot < 0 ? fqcn : fqcn.substring(dot + 1);
  }

  private static String packageName(final String fqcn) {
    final int dot = fqcn.lastIndexOf('.');
    return dot < 0 ? "" : fqcn.substring(0, dot);
  }
}
