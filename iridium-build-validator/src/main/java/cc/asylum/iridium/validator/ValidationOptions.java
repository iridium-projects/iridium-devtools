package cc.asylum.iridium.validator;

import lombok.NonNull;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable configuration options for a build-time validation run.
 *
 * @param profiles           active {@code iridium.profiles} names
 * @param properties         explicit properties supplied by the build tool
 * @param ignoredConfigKeys  exact canonical keys or {@code prefix.*} wildcards to ignore
 * @param disabledSlots      slots explicitly disabled in the Gradle DSL
 * @param includeEnvironment whether to include {@code System.getenv()}
 * @param checkConfig        whether to run configuration validation
 * @param checkComponents    whether to run component/slot validation
 * @param checkBeans         whether to run bean graph validation
 * @param failOnError        whether errors fail the run
 * @param failOnWarning      whether warnings fail the run
 * @param reportFile         optional destination path for the JSON report
 */
public record ValidationOptions(
  @NonNull List<String> profiles,
  @NonNull Map<String, String> properties,
  @NonNull Set<String> ignoredConfigKeys,
  @NonNull Set<String> disabledSlots,
  boolean includeEnvironment,
  boolean checkConfig,
  boolean checkComponents,
  boolean checkBeans,
  boolean failOnError,
  boolean failOnWarning,
  Path reportFile
) {
  /**
   * Normalizes collection fields to immutable copies.
   */
  public ValidationOptions {
    profiles = List.copyOf(profiles);
    properties = Map.copyOf(properties);
    ignoredConfigKeys = Set.copyOf(ignoredConfigKeys);
    disabledSlots = Set.copyOf(disabledSlots);
  }
}
