package cc.asylum.iridium.openapi.generator.emit;

import cc.asylum.forgery.Forgery;
import cc.asylum.forgery.SourceFile;
import cc.asylum.forgery.spi.Backends;
import cc.asylum.iridium.openapi.generator.config.GeneratorConfig;
import cc.asylum.iridium.openapi.generator.model.ApiInterfaceModel;
import cc.asylum.iridium.openapi.generator.model.ApiSpec;
import cc.asylum.iridium.openapi.generator.model.ModelType;
import cc.asylum.iridium.openapi.generator.parse.OpenApiSpecParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;

/**
 * Orchestrates OpenAPI parsing and Forgery Java source emission.
 */
public final class OpenApiGenerator {

  private OpenApiGenerator() {
  }

  /**
   * Parses the configured OpenAPI specification and writes generated Java source files.
   *
   * @param config the generator configuration
   * @return summary counts of generated artifacts
   */
  public static GenerationResult generate(final GeneratorConfig config) {
    final ApiSpec spec = OpenApiSpecParser.parse(config);
    final Forgery.Bound forgery = Forgery.using(Backends.load());
    ensureOutputDir(config);

    int serverCount = 0;
    int clientCount = 0;
    int modelCount = 0;

    if (config.mode().includesServer()) {
      serverCount = emitServerApis(forgery, spec, config);
    }

    if (config.mode().includesClient()) {
      clientCount = emitClientApis(forgery, spec, config);
    }

    if (config.generateModels()) {
      modelCount = emitModels(forgery, spec, config);
    }

    return new GenerationResult(serverCount, clientCount, modelCount);
  }

  private static int emitServerApis(
      final Forgery.Bound forgery,
      final ApiSpec spec,
      final GeneratorConfig config) {
    for (final ApiInterfaceModel api : spec.apis()) {
      OpenApiGenerator.writeSource(forgery, ServerApiEmitter.emit(api, config), config);
    }

    return spec.apis().size();
  }

  private static int emitClientApis(
      final Forgery.Bound forgery,
      final ApiSpec spec,
      final GeneratorConfig config) {
    for (final ApiInterfaceModel api : spec.apis()) {
      OpenApiGenerator.writeSource(forgery, ClientApiEmitter.emit(api, spec.serverUrl(), config), config);
    }

    return spec.apis().size();
  }

  private static int emitModels(
      final Forgery.Bound forgery,
      final ApiSpec spec,
      final GeneratorConfig config) {
    for (final ModelType model : spec.models()) {
      OpenApiGenerator.writeSource(forgery, ModelEmitter.emit(model, config), config);
    }

    return spec.models().size();
  }

  private static void ensureOutputDir(final GeneratorConfig config) {
    try {
      Files.createDirectories(config.outputDir());
    } catch (final IOException error) {
      throw new UncheckedIOException("Failed to create output directory: " + config.outputDir(), error);
    }
  }

  private static void writeSource(
      final Forgery.Bound forgery,
      final SourceFile sourceFile,
      final GeneratorConfig config) {
    try {
      forgery.writeTo(sourceFile, config.outputDir());
    } catch (final IOException error) {
      throw new UncheckedIOException("Failed to write generated source to: " + config.outputDir(), error);
    }
  }
}
