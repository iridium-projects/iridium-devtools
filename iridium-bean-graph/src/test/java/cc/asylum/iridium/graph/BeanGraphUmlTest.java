package cc.asylum.iridium.graph;

import cc.asylum.iridium.graph.build.BeanGraphBuilder;
import cc.asylum.iridium.graph.cli.BeanGraphCommand;
import cc.asylum.iridium.graph.diagram.BeanGraphUml;
import cc.asylum.iridium.graph.diagram.DiagramFormat;
import cc.asylum.iridium.graph.diagram.model.Diagram;
import cc.asylum.iridium.graph.diagram.model.DiagramModel;
import cc.asylum.iridium.graph.diagram.model.EdgeStyle;
import cc.asylum.iridium.graph.diagram.model.NodeKind;
import cc.asylum.iridium.graph.io.BeanGraphJson;
import cc.asylum.iridium.graph.metadata.BeanDependencyDescriptor;
import cc.asylum.iridium.graph.metadata.BeanDescriptor;
import cc.asylum.iridium.graph.metadata.ModuleBeanMetadata;
import cc.asylum.iridium.graph.metadata.ModuleBeanSource;
import cc.asylum.iridium.graph.metadata.ReadyHookDescriptor;
import cc.asylum.iridium.graph.model.BeanGraph;
import cc.asylum.iridium.graph.model.BeanLookupKind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BeanGraphUmlTest {

  private static final byte[] PNG_SIGNATURE = new byte[] {
      (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
  };

  @Test
  void buildsModuleGroupedDiagramAndRendersSvgAndPngAlongsideJson(@TempDir final Path tempDir) throws IOException {
    final BeanGraph graph = sampleGraph();

    final Diagram model = DiagramModel.from(graph);
    assertEquals("demo", model.title());
    assertEquals(2, model.groups().size());
    assertEquals("demo", model.groups().get(0).title());
    assertEquals("ext", model.groups().get(1).title());
    assertTrue(model.groups().get(0).nodes().stream().anyMatch(n -> n.id().equals("taskService") && n.onReady()));

    final Path jsonFile = tempDir.resolve("build/bean-graph.json");
    BeanGraphJson.write(graph, jsonFile);

    final List<Path> written = BeanGraphUml.writeAlongside(
        graph,
        jsonFile,
        List.of(DiagramFormat.SVG, DiagramFormat.PNG));

    final Path svgFile = tempDir.resolve("build/bean-graph.svg");
    final Path pngFile = tempDir.resolve("build/bean-graph.png");

    assertEquals(List.of(svgFile, pngFile), written);
    assertTrue(Files.exists(svgFile));
    assertTrue(Files.exists(pngFile));

    final String svg = Files.readString(svgFile, StandardCharsets.UTF_8);
    assertTrue(svg.contains("<svg"), "Expected valid SVG output");
    assertTrue(svg.contains("TaskService"), "Expected bean name in SVG");
    assertTrue(svg.contains("TaskController"), "Expected bean name in SVG");
    assertTrue(svg.contains("onReady"), "Expected onReady badge in SVG");

    final byte[] pngBytes = Files.readAllBytes(pngFile);
    assertTrue(pngBytes.length > PNG_SIGNATURE.length, "Expected non-empty PNG output");
    for (int i = 0; i < PNG_SIGNATURE.length; i++) {
      assertEquals(PNG_SIGNATURE[i], pngBytes[i], "PNG header mismatch at byte " + i);
    }
  }

  @Test
  void rendersCyclesMissingAndAmbiguousDependencies(@TempDir final Path tempDir) throws IOException {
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
                        new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "app.Missing")))),
            List.of()),
        "broken-classes");

    final BeanGraph graph = BeanGraphBuilder.build("broken", List.of(source));
    final Diagram model = DiagramModel.from(graph);

    assertTrue(model.edges().stream().anyMatch(e -> e.style() == EdgeStyle.CYCLE));
    assertTrue(model.edges().stream().anyMatch(e -> e.style() == EdgeStyle.MISSING));
    assertTrue(model.edges().stream().anyMatch(e -> e.style() == EdgeStyle.AMBIGUOUS));
    assertTrue(model.presentKinds().contains(NodeKind.MISSING));
    assertTrue(model.presentKinds().contains(NodeKind.AMBIGUOUS));

    final Path svgFile = tempDir.resolve("broken.svg");
    final Path pngFile = tempDir.resolve("broken.png");
    BeanGraphUml.write(graph, svgFile, DiagramFormat.SVG);
    BeanGraphUml.write(graph, pngFile, DiagramFormat.PNG);

    final String svg = Files.readString(svgFile, StandardCharsets.UTF_8);
    assertTrue(svg.contains("<svg"));
    assertTrue(svg.contains("Missing"));
    assertTrue(Files.size(pngFile) > PNG_SIGNATURE.length);
  }

  @Test
  void cliConvertsExistingJsonFileToSvgAndPng(@TempDir final Path tempDir) throws IOException {
    final BeanGraph graph = sampleGraph();
    final Path jsonFile = tempDir.resolve("bean-graph.json");
    BeanGraphJson.write(graph, jsonFile);

    final int exitCode = new CommandLine(new BeanGraphCommand()).execute(
        "--input", jsonFile.toString(),
        "--format", "svg,png");

    assertEquals(0, exitCode);
    assertTrue(Files.exists(tempDir.resolve("bean-graph.svg")));
    assertTrue(Files.exists(tempDir.resolve("bean-graph.png")));
  }

  @Test
  void handlesEmptyGraph() throws IOException {
    final BeanGraph empty = BeanGraphBuilder.build("empty", List.of());
    final byte[] svgBytes = BeanGraphUml.render(empty, DiagramFormat.SVG);
    final String svg = new String(svgBytes, StandardCharsets.UTF_8);
    assertTrue(svg.contains("<svg"));
    assertTrue(svg.contains("No beans discovered."));

    final byte[] pngBytes = BeanGraphUml.render(empty, DiagramFormat.PNG);
    assertTrue(pngBytes.length > PNG_SIGNATURE.length);
  }

  private static BeanGraph sampleGraph() {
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
        "ext-1.0.0.jar");

    return BeanGraphBuilder.build("demo", List.of(appSource, extSource));
  }
}
