package io.iridium4j.openapi.generator.cli;

import io.iridium4j.openapi.generator.config.ApiGrouping;
import io.iridium4j.openapi.generator.config.GenerationMode;
import io.iridium4j.openapi.generator.config.GeneratorConfig;
import io.iridium4j.openapi.generator.emit.GenerationResult;
import io.iridium4j.openapi.generator.emit.OpenApiGenerator;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.nio.file.Path;
import java.util.concurrent.Callable;

/**
 * Command-line entry point invoked by {@code IridiumOpenApiGenerateTask}.
 */
@Command(
    name = "iridium-openapi-generator",
    mixinStandardHelpOptions = true,
    description = "Generates Iridium controller interfaces and models from an OpenAPI specification.")
public final class OpenApiGeneratorCommand implements Callable<Integer> {

  @Option(names = "--spec", required = true, description = "Path to the OpenAPI YAML or JSON file.")
  private Path spec;

  @Option(names = "--output", required = true, description = "Output directory for generated Java sources.")
  private Path output;

  @Option(names = "--base-package", description = "Base package for generated api and model packages.")
  private String basePackage;

  @Option(names = "--api-package", description = "Package for generated API interfaces.")
  private String apiPackage;

  @Option(names = "--model-package", description = "Package for generated model records and enums.")
  private String modelPackage;

  @Option(names = "--mode", defaultValue = "server", description = "Generation mode: server, client, or both.")
  private String mode;

  @Option(names = "--grouping", defaultValue = "tag", description = "Operation grouping: tag, path, or single.")
  private String grouping;

  @Option(names = "--interface-suffix", defaultValue = "Api", description = "Suffix appended to interface names.")
  private String interfaceSuffix;

  @Option(names = "--generate-models", arity = "1", defaultValue = "true", description = "Generate model types.")
  private boolean generateModels;

  @Option(names = "--validation", arity = "1", defaultValue = "true", description = "Emit validation annotations.")
  private boolean validation;

  @Option(names = "--openapi-annotations", arity = "1", defaultValue = "false", description = "Emit @OpenApi annotations.")
  private boolean openApiAnnotations;

  @Option(names = "--blocking", arity = "1", defaultValue = "false", description = "Annotate interfaces with @Blocking.")
  private boolean blocking;

  @Override
  public Integer call() {
    final GeneratorConfig config = GeneratorConfig.from(
        this.spec,
        this.output,
        this.basePackage,
        this.apiPackage,
        this.modelPackage,
        GenerationMode.parse(mode),
        ApiGrouping.parse(grouping),
        this.interfaceSuffix,
        this.generateModels,
        this.validation,
        this.openApiAnnotations,
        this.blocking);

    final GenerationResult result = OpenApiGenerator.generate(config);
    System.out.printf(
        "Generated %d server interface(s), %d client interface(s), and %d model(s) into %s%n",
        result.serverInterfaces(),
        result.clientInterfaces(),
        result.models(),
        config.outputDir());
    return 0;
  }

  /**
   * Executes the OpenAPI generator CLI with the given arguments and exits with the command status code.
   *
   * @param args command-line arguments
   */
  public static void main(final String[] args) {
    final int exitCode = new CommandLine(new OpenApiGeneratorCommand()).execute(args);
    System.exit(exitCode);
  }
}
