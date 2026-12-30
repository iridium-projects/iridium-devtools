package io.iridium4j.graph;

import io.iridium4j.codegen.bean.BeanDependencySpec;
import io.iridium4j.codegen.bean.BeanMetadata;
import io.iridium4j.codegen.bean.BeanSpec;
import io.iridium4j.codegen.bean.ReadyHookSpec;
import io.iridium4j.graph.build.BeanGraphBuilder;
import io.iridium4j.graph.io.BeanGraphJson;
import io.iridium4j.graph.metadata.BeanDependencyDescriptor;
import io.iridium4j.graph.metadata.BeanDescriptor;
import io.iridium4j.graph.metadata.BeanGraphMetadataListener;
import io.iridium4j.graph.metadata.ModuleBeanMetadata;
import io.iridium4j.graph.metadata.ModuleBeanSource;
import io.iridium4j.graph.metadata.ReadyHookDescriptor;
import io.iridium4j.graph.model.BeanGraph;
import io.iridium4j.graph.model.BeanLookupKind;
import io.iridium4j.graph.model.BeanNode;
import io.iridium4j.graph.model.DependencyStatus;
import io.iridium4j.graph.model.DuplicateBean;
import io.iridium4j.graph.model.DuplicateBeanEntry;
import io.iridium4j.serialization.Serializers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BeanGraphTest {

  @Test
  void buildsMultiModuleGraphAndRoundTripsRecordJson(@TempDir final Path tempDir) throws IOException {
    final var appSource = new ModuleBeanSource(
        new ModuleBeanMetadata(
            "app.gen.BeanRegistrarGenerated",
            List.of(
                new BeanDescriptor("taskConfig", "app.TaskConfig", "config", List.of(), List.of()),
                new BeanDescriptor(
                    "taskService",
                    "app.TaskService",
                    "component",
                    List.of("app.Service"),
                    List.of(
                        new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "app.TaskConfig"),
                        new BeanDependencyDescriptor(BeanLookupKind.OPTIONAL, "app.Metrics"))),
                new BeanDescriptor(
                    "taskController",
                    "app.TaskController",
                    "component",
                    List.of(),
                    List.of(
                        new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "app.Service"),
                        new BeanDependencyDescriptor(BeanLookupKind.ALL, "ext.HealthIndicator")))),
            List.of(
                new ReadyHookDescriptor(List.of(
                    new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "app.TaskService"))))),
        "app-classes");

    final var extSource = new ModuleBeanSource(
        new ModuleBeanMetadata(
            "ext.gen.BeanRegistrarGenerated",
            List.of(
                new BeanDescriptor(
                    "dbHealth",
                    "ext.DbHealthIndicator",
                    "component",
                    List.of("ext.HealthIndicator"),
                    List.of())),
            List.of()),
        "ext.jar");

    final BeanGraph graph = BeanGraphBuilder.build("demo", List.of(appSource, extSource));

    assertEquals("demo", graph.project());
    assertEquals(2, graph.registrars().size());
    assertEquals(4, graph.summary().beanCount());
    assertEquals(3, graph.summary().edgeCount());
    assertEquals(1, graph.summary().readyHookCount());
    assertEquals(0, graph.summary().cycleCount());
    assertEquals(0, graph.summary().unresolvedCount());
    assertEquals(0, graph.summary().duplicateCount());
    assertTrue(graph.duplicates().isEmpty());
    assertEquals(List.of("taskController"), graph.summary().rootBeans());
    assertEquals(List.of("taskConfig", "dbHealth"), graph.summary().leafBeans());

    final BeanNode serviceNode = graph.beans().stream()
        .filter(bean -> bean.name().equals("taskService"))
        .findFirst()
        .orElseThrow();
    assertEquals(List.of("taskController"), serviceNode.dependents());
    assertEquals(2, serviceNode.dependencies().size());
    assertEquals(DependencyStatus.OPTIONAL_EMPTY, serviceNode.dependencies().get(1).status());

    final Path jsonFile = tempDir.resolve("build/bean-graph.json");
    BeanGraphJson.write(graph, jsonFile);
    final BeanGraph roundTripped = BeanGraphJson.fromJson(Files.readString(jsonFile, StandardCharsets.UTF_8));
    assertEquals(graph, roundTripped);
  }

  @Test
  void detectsCyclesMissingAndAmbiguousDependencies() {
    final var source = new ModuleBeanSource(
        new ModuleBeanMetadata(
            "app.gen.BeanRegistrarGenerated",
            List.of(
                new BeanDescriptor(
                    "alpha",
                    "app.Alpha",
                    "component",
                    List.of("app.Shared"),
                    List.of(new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "app.Beta"))),
                new BeanDescriptor(
                    "beta",
                    "app.Beta",
                    "component",
                    List.of("app.Shared"),
                    List.of(new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "app.Alpha"))),
                new BeanDescriptor(
                    "consumer",
                    "app.Consumer",
                    "component",
                    List.of(),
                    List.of(
                        new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "app.Shared"),
                        new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "app.Missing"))),
                new BeanDescriptor("standalone", "app.Standalone", "component", List.of(), List.of())),
            List.of()),
        "broken-classes");

    final BeanGraph graph = BeanGraphBuilder.build("broken", List.of(source));

    assertEquals(1, graph.summary().cycleCount());
    assertEquals(List.of("alpha", "beta", "alpha"), graph.cycles().getFirst());
    assertEquals(2, graph.summary().unresolvedCount());

    assertTrue(graph.unresolved().stream().anyMatch(u ->
        u.bean().equals("consumer")
            && u.lookup() == BeanLookupKind.SINGLE
            && u.requestedType().equals("app.Shared")
            && u.status() == DependencyStatus.AMBIGUOUS
            && u.candidates().equals(List.of("alpha", "beta"))));

    assertTrue(graph.unresolved().stream().anyMatch(u ->
        u.bean().equals("consumer")
            && u.lookup() == BeanLookupKind.SINGLE
            && u.requestedType().equals("app.Missing")
            && u.status() == DependencyStatus.MISSING
            && u.candidates().isEmpty()));
  }

  @Test
  void listenerRenderedJsonDeserializesIntoModuleMetadata() {
    final BeanMetadata metadata = new BeanMetadata();
    metadata.addBean(new BeanSpec(
        "taskService",
        "app.TaskService",
        "component",
        List.of("app.Service"),
        List.of(new BeanDependencySpec("SINGLE", "app.TaskConfig"))));
    metadata.addReadyHook(new ReadyHookSpec(List.of(new BeanDependencySpec("SINGLE", "app.EventBus"))));

    final String json = BeanGraphMetadataListener.renderJson("app.gen.BeanRegistrarGenerated", metadata);
    final ModuleBeanMetadata parsed = Serializers.json().deserialize(json, ModuleBeanMetadata.class).unwrap();

    assertEquals("app.gen.BeanRegistrarGenerated", parsed.registrar());
    assertEquals(1, parsed.beans().size());
    assertEquals("taskService", parsed.beans().getFirst().name());
    assertEquals(BeanLookupKind.SINGLE, parsed.beans().getFirst().dependencies().getFirst().lookup());
    assertEquals(1, parsed.readyHooks().size());
  }

  @Test
  void detectsCrossModuleDuplicateBeanNamesAndRoundTripsJson(@TempDir final Path tempDir) throws IOException {
    final var appSource = new ModuleBeanSource(
        new ModuleBeanMetadata(
            "app.gen.BeanRegistrarGenerated",
            List.of(new BeanDescriptor("ownerCheck", "app.OwnerCheck", "component", List.of("shared.Rule"), List.of())),
            List.of()),
        "app-classes");

    final var libSource = new ModuleBeanSource(
        new ModuleBeanMetadata(
            "lib.gen.BeanRegistrarGenerated",
            List.of(new BeanDescriptor("ownerCheck", "lib.OwnerCheck", "factory", List.of("shared.Rule"), List.of())),
            List.of()),
        "lib.jar");

    final BeanGraph graph = BeanGraphBuilder.build("dup-demo", List.of(appSource, libSource));

    assertEquals(1, graph.summary().duplicateCount());
    assertEquals(1, graph.duplicates().size());
    final DuplicateBean duplicate = graph.duplicates().getFirst();
    assertEquals("ownerCheck", duplicate.name());
    assertEquals(
        List.of(
            new DuplicateBeanEntry("app.OwnerCheck", "component", "app.gen.BeanRegistrarGenerated", "app-classes"),
            new DuplicateBeanEntry("lib.OwnerCheck", "factory", "lib.gen.BeanRegistrarGenerated", "lib.jar")),
        duplicate.entries());

    final Path jsonFile = tempDir.resolve("dup-graph.json");
    BeanGraphJson.write(graph, jsonFile);
    final BeanGraph roundTripped = BeanGraphJson.fromJson(Files.readString(jsonFile, StandardCharsets.UTF_8));
    assertEquals(graph, roundTripped);
  }

  @Test
  void ignoresIdenticalMultiModuleSyntheticBeansButReportsMismatchedOrNonSyntheticCollisions() {
    final var moduleA = new ModuleBeanSource(
        new ModuleBeanMetadata(
            "modA.gen.BeanRegistrarGenerated",
            List.of(
                new BeanDescriptor("eventBus", "io.iridium4j.core.event.EventBus", "synthetic", List.of(), List.of()),
                new BeanDescriptor("customBus", "io.iridium4j.core.event.EventBus", "synthetic", List.of(), List.of()),
                new BeanDescriptor("mismatchSynth", "modA.BusA", "synthetic", List.of(), List.of())),
            List.of()),
        "mod-a.jar");

    final var moduleB = new ModuleBeanSource(
        new ModuleBeanMetadata(
            "modB.gen.BeanRegistrarGenerated",
            List.of(
                new BeanDescriptor("eventBus", "io.iridium4j.core.event.EventBus", "synthetic", List.of(), List.of()),
                new BeanDescriptor("customBus", "modB.CustomBus", "component", List.of(), List.of()),
                new BeanDescriptor("mismatchSynth", "modB.BusB", "synthetic", List.of(), List.of())),
            List.of()),
        "mod-b.jar");

    final BeanGraph graph = BeanGraphBuilder.build("synthetic-check", List.of(moduleA, moduleB));

    assertEquals(2, graph.summary().duplicateCount());
    assertTrue(graph.duplicates().stream().noneMatch(d -> d.name().equals("eventBus")));
    assertTrue(graph.duplicates().stream().anyMatch(d -> d.name().equals("customBus")));
    assertTrue(graph.duplicates().stream().anyMatch(d -> d.name().equals("mismatchSynth")));
  }

  @Test
  void shadowsDefaultBeansWhenNonDefaultImplementationExistsWithoutAmbiguityOrDuplicate() {
    final var defaultModule = new ModuleBeanSource(
        new ModuleBeanMetadata(
            "cache.gen.BeanRegistrarGenerated",
            List.of(
                new BeanDescriptor("inMemoryCache", "cache.InMemoryCache", "default", List.of("cache.CacheBackend"), List.of()),
                new BeanDescriptor("sharedName", "cache.DefaultShared", "default", List.of("cache.Shared"), List.of())),
            List.of()),
        "iridium-cache.jar");

    final var appModule = new ModuleBeanSource(
        new ModuleBeanMetadata(
            "app.gen.BeanRegistrarGenerated",
            List.of(
                new BeanDescriptor("redisCache", "app.RedisCache", "component", List.of("cache.CacheBackend"), List.of()),
                new BeanDescriptor("sharedName", "app.CustomShared", "component", List.of("cache.Shared"), List.of()),
                new BeanDescriptor(
                    "consumer",
                    "app.Consumer",
                    "component",
                    List.of(),
                    List.of(
                        new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "cache.CacheBackend"),
                        new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "cache.Shared")))),
            List.of()),
        "app-classes");

    final BeanGraph graph = BeanGraphBuilder.build("default-override", List.of(appModule, defaultModule));

    assertEquals(0, graph.summary().duplicateCount());
    assertEquals(0, graph.summary().unresolvedCount());
    final BeanNode consumer = graph.beans().stream()
        .filter(b -> b.name().equals("consumer"))
        .findFirst()
        .orElseThrow();
    assertEquals(List.of("redisCache"), consumer.dependencies().get(0).resolvedBeans());
    assertEquals(List.of("sharedName"), consumer.dependencies().get(1).resolvedBeans());
  }
}
