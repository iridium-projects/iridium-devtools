package cc.asylum.iridium.graph.diagram;

import cc.asylum.iridium.graph.diagram.layout.DiagramLayout;
import cc.asylum.iridium.graph.diagram.layout.LayoutResult;
import cc.asylum.iridium.graph.diagram.model.DiagramModel;
import cc.asylum.iridium.graph.diagram.render.PngRenderer;
import cc.asylum.iridium.graph.diagram.render.SvgRenderer;
import cc.asylum.iridium.graph.io.BeanGraphJson;
import cc.asylum.iridium.graph.model.BeanGraph;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Generates clean, module-grouped UML dependency diagrams directly from a
 * {@link BeanGraph} in pure Java (SVG via XML DOM and PNG via Java 2D).
 */
public final class BeanGraphUml {

  private BeanGraphUml() {
  }

  /**
   * Renders the given {@link BeanGraph} to the requested {@link DiagramFormat}.
   *
   * @param graph the bean graph to render
   * @param format target diagram format
   * @return rendered bytes (UTF-8 SVG XML or PNG binary)
   * @throws IOException if rendering fails
   */
  public static byte[] render(final BeanGraph graph, final DiagramFormat format) throws IOException {
    Objects.requireNonNull(graph, "graph must not be null");
    Objects.requireNonNull(format, "format must not be null");

    final LayoutResult layout = DiagramLayout.compute(DiagramModel.from(graph));
    return renderLayout(layout, format);
  }

  /**
   * Renders the given {@link BeanGraph} and writes it to {@code output}.
   *
   * @param graph the bean graph
   * @param output destination file path
   * @param format diagram format to render
   * @return the written path
   * @throws IOException if rendering or writing fails
   */
  public static Path write(final BeanGraph graph, final Path output, final DiagramFormat format) throws IOException {
    Objects.requireNonNull(output, "output must not be null");
    final Path parent = output.getParent();
    if (parent != null) {
      Files.createDirectories(parent);
    }
    Files.write(output, render(graph, format));
    return output;
  }

  /**
   * Writes one or more UML diagram files alongside the given JSON output path.
   * For example, {@code build/bean-graph.json} produces {@code build/bean-graph.svg}
   * and {@code build/bean-graph.png}.
   *
   * @param graph the bean graph
   * @param jsonOutput the JSON file path used as the base name
   * @param formats diagram formats to generate
   * @return list of written diagram file paths in order
   * @throws IOException if rendering or writing fails
   */
  public static List<Path> writeAlongside(
      final BeanGraph graph,
      final Path jsonOutput,
      final Collection<DiagramFormat> formats) throws IOException {
    Objects.requireNonNull(graph, "graph must not be null");
    Objects.requireNonNull(jsonOutput, "jsonOutput must not be null");
    Objects.requireNonNull(formats, "formats must not be null");

    if (formats.isEmpty()) {
      return List.of();
    }

    // Compute layout once and serialize to all requested formats
    final LayoutResult layout = DiagramLayout.compute(DiagramModel.from(graph));
    final List<Path> written = new ArrayList<>(formats.size());
    for (final DiagramFormat format : formats) {
      final Path target = siblingPath(jsonOutput, format);
      final Path parent = target.getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      Files.write(target, renderLayout(layout, format));
      written.add(target);
    }
    return written;
  }

  /**
   * Reads an existing {@code bean-graph.json} file and converts it into UML diagrams.
   *
   * @param jsonInput path to the existing bean graph JSON file
   * @param outputBase base file path for generated diagrams (defaults to {@code jsonInput})
   * @param formats diagram formats to generate
   * @return list of written diagram file paths
   * @throws IOException if reading, rendering, or writing fails
   */
  public static List<Path> convertJsonFile(
      final Path jsonInput,
      final Path outputBase,
      final Collection<DiagramFormat> formats) throws IOException {
    Objects.requireNonNull(jsonInput, "jsonInput must not be null");
    final String json = Files.readString(jsonInput, StandardCharsets.UTF_8);
    final BeanGraph graph = BeanGraphJson.fromJson(json);
    return writeAlongside(graph, outputBase != null ? outputBase : jsonInput, formats);
  }

  /**
   * Derives the sibling diagram path for a given JSON output path and format.
   * Replaces a trailing {@code .json} extension with {@code .<format>}, or appends
   * {@code .<format>} otherwise.
   *
   * @param jsonOutput base JSON path
   * @param format target diagram format
   * @return sibling path in the same directory
   */
  public static Path siblingPath(final Path jsonOutput, final DiagramFormat format) {
    Objects.requireNonNull(jsonOutput, "jsonOutput must not be null");
    Objects.requireNonNull(format, "format must not be null");

    final String fileName = jsonOutput.getFileName().toString();
    final String baseName = fileName.endsWith(".json")
        ? fileName.substring(0, fileName.length() - ".json".length())
        : fileName;
    final String diagramFileName = baseName + "." + format.extension();
    final Path parent = jsonOutput.getParent();
    return parent != null ? parent.resolve(diagramFileName) : Path.of(diagramFileName);
  }

  private static byte[] renderLayout(final LayoutResult layout, final DiagramFormat format) throws IOException {
    return switch (format) {
      case SVG -> SvgRenderer.render(layout);
      case PNG -> PngRenderer.render(layout);
    };
  }
}
