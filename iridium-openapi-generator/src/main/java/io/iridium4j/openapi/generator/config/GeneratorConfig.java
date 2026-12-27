package io.iridium4j.openapi.generator.config;

import lombok.NonNull;
import org.apache.commons.lang3.StringUtils;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/**
 * Immutable configuration passed to {@code OpenApiGenerator}.
 *
 * @param inputSpec          path to the OpenAPI YAML or JSON specification
 * @param outputDir          target directory for generated Java sources
 * @param apiPackage         package receiving generated API interfaces
 * @param modelPackage       package receiving generated model types
 * @param mode               generation mode ({@link GenerationMode#SERVER}, {@link GenerationMode#CLIENT}, or {@link GenerationMode#BOTH})
 * @param grouping           grouping strategy for operations
 * @param interfaceSuffix    suffix appended to generated interface names
 * @param generateModels     whether schema models should be emitted
 * @param validation         whether Iridium validation annotations should be emitted
 * @param openApiAnnotations whether {@code @OpenApiTag}/{@code @OpenApi} annotations should be emitted
 * @param blocking           whether generated server interfaces should be marked {@code @Blocking} globally
 * @param allowedRemoteHosts optional allow-list of {@code host[:port]} patterns permitted for external HTTP(S) {@code $ref} resolution
 * @param downloadTimeout    maximum wall-clock duration allowed for parsing and external reference resolution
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
  boolean blocking,
  @NonNull List<String> allowedRemoteHosts,
  Duration downloadTimeout) {

  /** Default total timeout for parsing and external {@code $ref} resolution. */
  public static final Duration DEFAULT_DOWNLOAD_TIMEOUT = Duration.ofSeconds(15);

  /** System property fallback read when {@code downloadTimeout} is omitted. */
  public static final String DOWNLOAD_TIMEOUT_SYSTEM_PROPERTY = "iridium.openapi.downloadTimeoutSeconds";

  /**
   * Normalizes record components, defaulting a blank interface suffix to
   * {@code VendorExtensions.DEFAULT_INTERFACE_SUFFIX} and resolving default
   * security limits.
   */
  public GeneratorConfig {
    interfaceSuffix = StringUtils.isBlank(interfaceSuffix) ? VendorExtensions.DEFAULT_INTERFACE_SUFFIX : interfaceSuffix.trim();
    allowedRemoteHosts = normalizeAllowedRemoteHosts(allowedRemoteHosts);
    downloadTimeout = resolveDownloadTimeout(downloadTimeout);
  }

  /**
   * Backward-compatible constructor defaulting {@code allowedRemoteHosts} to an
   * empty list (all remote {@code $ref} URLs blocked) and {@code downloadTimeout}
   * to the system property fallback or {@link #DEFAULT_DOWNLOAD_TIMEOUT}.
   */
  public GeneratorConfig(
    final Path inputSpec,
    final Path outputDir,
    final String apiPackage,
    final String modelPackage,
    final GenerationMode mode,
    final ApiGrouping grouping,
    final String interfaceSuffix,
    final boolean generateModels,
    final boolean validation,
    final boolean openApiAnnotations,
    final boolean blocking
  ) {
    this(
      inputSpec,
      outputDir,
      apiPackage,
      modelPackage,
      mode,
      grouping,
      interfaceSuffix,
      generateModels,
      validation,
      openApiAnnotations,
      blocking,
      List.of(),
      null
    );
  }

  /**
   * Builds a configuration resolving {@code apiPackage} and {@code modelPackage}
   * from {@code basePackage} when omitted, with remote {@code $ref} resolution
   * disabled and default download timeout.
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
    return from(
        inputSpec,
        outputDir,
        basePackage,
        apiPackage,
        modelPackage,
        mode,
        grouping,
        interfaceSuffix,
        generateModels,
        validation,
        openApiAnnotations,
        blocking,
        List.of(),
        null);
  }

  /**
   * Builds a configuration resolving {@code apiPackage} and {@code modelPackage}
   * from {@code basePackage} when omitted, including explicit remote-host
   * allow-list and download timeout settings.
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
      final boolean blocking,
      final List<String> allowedRemoteHosts,
      final Duration downloadTimeout) {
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
        blocking,
        allowedRemoteHosts == null ? List.of() : allowedRemoteHosts,
        downloadTimeout);
  }

  private static List<String> normalizeAllowedRemoteHosts(final List<String> rawHosts) {
    return rawHosts.stream()
        .filter(host -> !StringUtils.isBlank(host))
        .map(String::trim)
        .distinct()
        .toList();
  }

  private static Duration resolveDownloadTimeout(final Duration configured) {
    if (configured != null) {
      if (configured.isZero() || configured.isNegative()) {
        throw new IllegalArgumentException("downloadTimeout must be positive, got: " + configured);
      }
      return configured;
    }

    final String prop = System.getProperty(DOWNLOAD_TIMEOUT_SYSTEM_PROPERTY);
    if (StringUtils.isBlank(prop)) {
      return DEFAULT_DOWNLOAD_TIMEOUT;
    }

    final long seconds;
    try {
      seconds = Long.parseLong(prop.trim());
    } catch (final NumberFormatException exception) {
      throw new IllegalArgumentException(
          "Invalid value for -D" + DOWNLOAD_TIMEOUT_SYSTEM_PROPERTY + ": '" + prop + "'",
          exception);
    }

    if (seconds <= 0) {
      throw new IllegalArgumentException(
          "-D" + DOWNLOAD_TIMEOUT_SYSTEM_PROPERTY + " must be > 0, got: " + seconds);
    }
    return Duration.ofSeconds(seconds);
  }
}
