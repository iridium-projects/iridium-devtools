package cc.asylum.iridium.graph;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.nio.file.Path;
import java.util.concurrent.Callable;

/**
 * CLI command invoked by the Iridium Gradle plugin to generate a project's
 * bean graph JSON file.
 */
@Command(
    name = "iridium-bean-graph",
    mixinStandardHelpOptions = true,
    description = "Maps all Iridium beans and their dependencies to a JSON graph."
)
public final class BeanGraphCommand implements Callable<Integer> {

  @Option(
      names = {"-p", "--project"},
      description = "Project name recorded in the bean graph.",
      defaultValue = "iridium"
  )
  private String projectName;

  @Option(
      names = {"-o", "--output"},
      description = "Destination path for the generated JSON file.",
      required = true
  )
  private Path output;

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
    final BeanGraph graph = BeanGraphBuilder.build(projectName);
    BeanGraphJson.write(graph, output);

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
    return 0;
  }
}
