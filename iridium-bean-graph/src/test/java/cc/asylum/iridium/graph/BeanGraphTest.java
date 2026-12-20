package cc.asylum.iridium.graph;

import cc.asylum.iridium.codegen.bean.BeanDependencySpec;
import cc.asylum.iridium.codegen.bean.BeanMetadata;
import cc.asylum.iridium.codegen.bean.BeanSpec;
import cc.asylum.iridium.codegen.bean.ReadyHookSpec;
import cc.asylum.iridium.graph.build.BeanGraphBuilder;
import cc.asylum.iridium.graph.io.BeanGraphJson;
import cc.asylum.iridium.graph.metadata.BeanDependencyDescriptor;
import cc.asylum.iridium.graph.metadata.BeanDescriptor;
import cc.asylum.iridium.graph.metadata.BeanGraphMetadataListener;
import cc.asylum.iridium.graph.metadata.ModuleBeanMetadata;
import cc.asylum.iridium.graph.metadata.ModuleBeanSource;
import cc.asylum.iridium.graph.metadata.ReadyHookDescriptor;
import cc.asylum.iridium.graph.model.BeanGraph;
import cc.asylum.iridium.graph.model.BeanLookupKind;
import cc.asylum.iridium.graph.model.BeanNode;
import cc.asylum.iridium.graph.model.DependencyStatus;
import cc.asylum.iridium.serialization.Serializers;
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
}
