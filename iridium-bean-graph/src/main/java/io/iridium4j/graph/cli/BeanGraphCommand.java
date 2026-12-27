package io.iridium4j.graph.cli;

import io.iridium4j.core.util.StringUtils;
import io.iridium4j.graph.build.BeanGraphBuilder;
import io.iridium4j.graph.diagram.BeanGraphUml;
import io.iridium4j.graph.diagram.DiagramFormat;
import io.iridium4j.graph.io.BeanGraphJson;
import io.iridium4j.graph.model.BeanGraph;
import io.iridium4j.graph.model.GraphSummary;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;

/**
 * CLI command invoked by the Iridium Gradle plugin to generate a project's
 * bean graph JSON file and UML diagrams, or to convert an existing bean graph
 * JSON file into UML diagrams.
 */
@Command(
    name = "iridium-bean-graph",
    mixinStandardHelpOptions = true,
    description = "Maps all Iridium beans and their dependencies to a JSON graph and UML diagrams."
)
public final class BeanGraphCommand implements Callable<Integer> {

  @Option(
      names = {"-p", "--project"},
      description = "Project name recorded in the bean graph.",
      defaultValue = "iridium"
  )
  private String projectName;

  @Option(
      names = {"-i", "--input"},
      description = "Existing bean-graph.json file to convert to UML diagrams instead of scanning the classpath."
  )
  private Path input;

  @Option(
      names = {"-o", "--output"},
      description = "Destination path for the generated JSON file (or base path for diagrams when --input is used)."
  )
  private Path output;

  @Option(
      names = {"-f", "--format"},
      description = "Comma-separated UML diagram formats to generate alongside the JSON (svg, png, none).",
      defaultValue = "svg,png"
  )
  private String formatsOption;

  /**
   * Executes the CLI with the given arguments.
   *
   * @param args command-line arguments
   */
  public static void main(final String[] args) {
    final int exitCode = new CommandLine(new BeanGraphCommand()).execute(args);
    if (exitCode != 0) {
      System.exit(exitCode);
    }
  }

  @Override
  public Integer call() throws Exception {
    final List<DiagramFormat> formats = parseFormats(formatsOption);

    final BeanGraph graph;
    final Path baseOutput;

    if (input != null) {
      final String json = Files.readString(input, StandardCharsets.UTF_8);
      graph = BeanGraphJson.fromJson(json);
      baseOutput = output != null ? output : input;
    } else {
      if (output == null) {
        System.err.println("ERROR: --output is required unless --input is specified.");
        return 2;
      }
      graph = BeanGraphBuilder.build(projectName);
      BeanGraphJson.write(graph, output);
      baseOutput = output;

      final GraphSummary summary = graph.summary();
      System.out.printf(
          "Bean graph written to %s (%d beans, %d edges, %d registrars)%n",
          output,
          summary.beanCount(),
          summary.edgeCount(),
          summary.registrarCount());

      if (summary.cycleCount() > 0) {
        System.err.printf("WARNING: Detected %d circular bean dependency cycle(s).%n", summary.cycleCount());
      }
      if (summary.unresolvedCount() > 0) {
        System.err.printf("WARNING: Detected %d unresolved or ambiguous bean dependency(ies).%n", summary.unresolvedCount());
      }
      if (summary.duplicateCount() > 0) {
        System.err.printf("WARNING: Detected %d duplicate bean name collision(s).%n", summary.duplicateCount());
      }
    }

    if (!formats.isEmpty()) {
      final List<Path> writtenDiagrams = BeanGraphUml.writeAlongside(graph, baseOutput, formats);
      for (final Path diagram : writtenDiagrams) {
        System.out.printf("Bean graph UML diagram written to %s%n", diagram);
      }
    }

    return 0;
  }

  /**
   * Parses a comma-separated format option string into an ordered list of unique diagram formats,
   * ignoring {@code none} entries.
   *
   * @param option comma-separated format names, or {@code null}/blank
   * @return ordered list of parsed diagram formats
   */
  static List<DiagramFormat> parseFormats(final String option) {
    final List<String> tokens = StringUtils.split(option, ',');
    if (tokens.isEmpty()) {
      return List.of();
    }
    final Set<DiagramFormat> result = new LinkedHashSet<>();
    for (final String token : tokens) {
      final String normalized = token.toLowerCase(Locale.ROOT);
      if ("none".equals(normalized)) {
        continue;
      }
      result.add(DiagramFormat.parse(normalized));
    }
    return new ArrayList<>(result);
  }
}
