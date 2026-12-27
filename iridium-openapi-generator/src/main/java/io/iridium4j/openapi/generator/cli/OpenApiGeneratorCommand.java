package io.iridium4j.openapi.generator.cli;

import io.iridium4j.openapi.generator.config.ApiGrouping;
import io.iridium4j.openapi.generator.config.GenerationMode;
import io.iridium4j.openapi.generator.config.GeneratorConfig;
import io.iridium4j.openapi.generator.emit.GenerationResult;
import io.iridium4j.openapi.generator.emit.OpenApiGenerator;
import lombok.extern.slf4j.Slf4j;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * Command-line entry point invoked by {@code IridiumOpenApiGenerateTask}.
 */
@Slf4j
@Command(
    name = "iridium-openapi-generator",
    mixinStandardHelpOptions = true,
    description = "Generates Iridium controller interfaces and models from an OpenAPI specification.")
public final class OpenApiGeneratorCommand implements Callable<Integer> {

  @Spec
  private CommandSpec commandSpec;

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

  @Option(
      names = "--allow-remote-host",
      description = "Allowed remote host[:port] pattern for external HTTP(S) $ref resolution (repeatable).")
  private List<String> allowedRemoteHosts = new ArrayList<>();

  @Option(
      names = "--download-timeout-seconds",
      defaultValue = "15",
      description = "Maximum wall-clock duration in seconds for parsing and external $ref resolution.")
  private long downloadTimeoutSeconds;

  @Override
  public Integer call() {
    final Duration resolvedTimeout = this.resolveTimeoutOption();
    final GeneratorConfig config = GeneratorConfig.from(
        this.spec,
        this.output,
        this.basePackage,
        this.apiPackage,
        this.modelPackage,
        GenerationMode.parse(this.mode),
        ApiGrouping.parse(this.grouping),
        this.interfaceSuffix,
        this.generateModels,
        this.validation,
        this.openApiAnnotations,
        this.blocking,
        this.allowedRemoteHosts,
        resolvedTimeout);

    final GenerationResult result = OpenApiGenerator.generate(config);
    log.info(
        "Generated {} server interface(s), {} client interface(s), and {} model(s) into {}",
        result.serverInterfaces(),
        result.clientInterfaces(),
        result.models(),
        config.outputDir());
    return 0;
  }

  private Duration resolveTimeoutOption() {
    if (this.commandSpec != null
        && this.commandSpec.commandLine().getParseResult() != null
        && this.commandSpec.commandLine().getParseResult().hasMatchedOption("--download-timeout-seconds")) {
      return Duration.ofSeconds(this.downloadTimeoutSeconds);
    }

    return null;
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
