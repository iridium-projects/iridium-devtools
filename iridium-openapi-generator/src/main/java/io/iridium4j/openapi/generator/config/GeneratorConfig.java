package io.iridium4j.openapi.generator.config;

import lombok.NonNull;
import org.apache.commons.lang3.StringUtils;

import java.nio.file.Path;

/**
 * Immutable configuration passed to {@code OpenApiGenerator}.
 *
 * @param inputSpec path to the OpenAPI YAML or JSON specification
 * @param outputDir target directory for generated Java sources
 * @param apiPackage package receiving generated API interfaces
 * @param modelPackage package receiving generated model types
 * @param mode generation mode ({@link GenerationMode#SERVER}, {@link GenerationMode#CLIENT}, or {@link GenerationMode#BOTH})
 * @param grouping grouping strategy for operations
 * @param interfaceSuffix suffix appended to generated interface names
 * @param generateModels whether schema models should be emitted
 * @param validation whether Iridium validation annotations should be emitted
 * @param openApiAnnotations whether {@code @OpenApiTag}/{@code @OpenApi} annotations should be emitted
 * @param blocking whether generated server interfaces should be marked {@code @Blocking} globally
 */
public record GeneratorConfig(
  @NonNull Path inputSpec,
  @NonNull Path outputDir,
  @NonNull String apiPackage,
  @NonNull String modelPackage,
  @NonNull GenerationMode mode,
  @NonNull ApiGrouping grouping,
  String interfaceSuffix,
  boolean generateModels,
  boolean validation,
  boolean openApiAnnotations,
  boolean blocking) {

  /**
   * Normalizes record components, defaulting a blank interface suffix to
   * {@code VendorExtensions.DEFAULT_INTERFACE_SUFFIX}.
   */
  public GeneratorConfig {
    interfaceSuffix = StringUtils.isBlank(interfaceSuffix) ? VendorExtensions.DEFAULT_INTERFACE_SUFFIX : interfaceSuffix.trim();
  }

  /**
   * Builds a configuration resolving {@code apiPackage} and {@code modelPackage}
   * from {@code basePackage} when omitted.
   */
  public static GeneratorConfig from(
      final Path inputSpec,
      final Path outputDir,
      final String basePackage,
      final String apiPackage,
      final String modelPackage,
      final GenerationMode mode,
      final ApiGrouping grouping,
      final String interfaceSuffix,
      final boolean generateModels,
      final boolean validation,
      final boolean openApiAnnotations,
      final boolean blocking) {
    final String effectiveBase = StringUtils.isBlank(basePackage) ? VendorExtensions.DEFAULT_BASE_PACKAGE : basePackage.trim();
    final String resolvedApi = StringUtils.isBlank(apiPackage)
        ? effectiveBase + "." + VendorExtensions.DEFAULT_API_SUBPACKAGE
        : apiPackage.trim();

    final String resolvedModel = StringUtils.isBlank(modelPackage)
        ? effectiveBase + "." + VendorExtensions.DEFAULT_MODEL_SUBPACKAGE
        : modelPackage.trim();

    return new GeneratorConfig(
        inputSpec,
        outputDir,
        resolvedApi,
        resolvedModel,
        mode,
        grouping,
        interfaceSuffix,
        generateModels,
        validation,
        openApiAnnotations,
        blocking);
  }
}
