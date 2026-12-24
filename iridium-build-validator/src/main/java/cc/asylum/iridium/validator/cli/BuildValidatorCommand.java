package cc.asylum.iridium.validator.cli;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.core.util.StringUtils;
import cc.asylum.iridium.validator.BuildValidator;
import cc.asylum.iridium.validator.ValidationOptions;
import cc.asylum.iridium.validator.model.ValidationReport;
import cc.asylum.iridium.validator.model.ValidationSummary;
import cc.asylum.iridium.validator.scan.AppClassLoader;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;

/**
 * CLI entry point invoked by the {@code iridiumValidate} Gradle task.
 * Bootstraps the validator tool's own {@link BeanPool} and delegates to the
 * DI-wired {@link BuildValidator} bean.
 */
@Command(
  name = "iridium-build-validator",
  mixinStandardHelpOptions = true,
  description = "Validates Iridium configuration values, component slots, and bean graphs at build time."
)
public final class BuildValidatorCommand implements Callable<Integer> {

  @Option(names = {"-p", "--project"}, description = "Project name for the report.", defaultValue = "iridium")
  private String projectName;

  @Option(
    names = "--app-classpath-file",
    required = true,
    description = "Path to a UTF-8 file listing application runtimeClasspath entries, one per line."
  )
  private Path appClasspathFile;

  @Option(names = {"-r", "--report"}, description = "Optional destination path for the JSON validation report.")
  private Path reportFile;

  @Option(names = "--profiles", description = "Comma-separated active iridium.profiles names.")
  private String profilesOption;

  @Option(names = "--property", description = "Explicit key=value property override (repeatable).")
  private List<String> propertyEntries = new ArrayList<>();

  @Option(names = "--ignore-config-key", description = "Config key or prefix.* wildcard to ignore (repeatable).")
  private List<String> ignoredConfigKeys = new ArrayList<>();

  @Option(names = "--disabled-slot", description = "Component slot disabled in Gradle config (repeatable).")
  private List<String> disabledSlots = new ArrayList<>();

  @Option(names = "--include-env", description = "Include current OS environment variables.", defaultValue = "true", arity = "1")
  private boolean includeEnvironment = true;

  @Option(names = "--check-config", description = "Run configuration validation.", defaultValue = "true", arity = "1")
  private boolean checkConfig = true;

  @Option(names = "--check-components", description = "Run component/slot validation.", defaultValue = "true", arity = "1")
  private boolean checkComponents = true;

  @Option(names = "--check-beans", description = "Run bean graph validation.", defaultValue = "true", arity = "1")
  private boolean checkBeans = true;

  @Option(names = "--fail-on-error", description = "Return non-zero exit code on errors.", defaultValue = "true", arity = "1")
  private boolean failOnError = true;

  @Option(names = "--fail-on-warning", description = "Return non-zero exit code on warnings.", defaultValue = "false", arity = "1")
  private boolean failOnWarning = false;

  /**
   * Executes the CLI with the given arguments.
   *
   * @param args command-line arguments
   */
  public static void main(final String[] args) {
    final int exitCode = new CommandLine(new BuildValidatorCommand()).execute(args);
    if (exitCode != 0) {
      System.exit(exitCode);
    }
  }

  @Override
  public Integer call() throws Exception {
    BeanPool.initialize();
    final BuildValidator validator = BeanPool.instance().get(BuildValidator.class);

    final URL[] appUrls = this.readAppClasspathUrls(appClasspathFile);
    final List<String> profiles = profilesOption == null || profilesOption.isBlank()
      ? List.of()
      : StringUtils.split(profilesOption, ',');
    final ValidationOptions options = new ValidationOptions(
      profiles,
      this.parseProperties(propertyEntries),
      new LinkedHashSet<>(ignoredConfigKeys),
      new LinkedHashSet<>(disabledSlots),
      includeEnvironment,
      checkConfig,
      checkComponents,
      checkBeans,
      failOnError,
      failOnWarning,
      reportFile);

    final ValidationReport report;
    try (AppClassLoader appLoader = new AppClassLoader(appUrls, BuildValidatorCommand.class.getClassLoader())) {
      report = validator.validate(projectName, appLoader, options);
    }

    final ValidationSummary summary = report.summary();
    if ((failOnError && summary.errorCount() > 0) || (failOnWarning && summary.warningCount() > 0)) {
      return 1;
    }
    return 0;
  }

  private Map<String, String> parseProperties(final List<String> entries) {
    final Map<String, String> result = new LinkedHashMap<>();
    if (entries == null) {
      return result;
    }
    for (final String entry : entries) {
      if (entry == null) {
        continue;
      }
      final int eq = entry.indexOf('=');
      if (eq > 0) {
        result.put(entry.substring(0, eq).trim(), entry.substring(eq + 1));
      }
    }
    return result;
  }

  private URL[] readAppClasspathUrls(final Path listFile) throws IOException {
    final List<URL> urls = new ArrayList<>();
    final Set<Path> seen = new LinkedHashSet<>();
    for (final String line : Files.readAllLines(listFile, StandardCharsets.UTF_8)) {
      final String trimmed = line.trim();
      if (trimmed.isEmpty()) {
        continue;
      }
      final Path path = Path.of(trimmed);
      if (Files.exists(path) && seen.add(path.toAbsolutePath().normalize())) {
        urls.add(path.toUri().toURL());
      }
    }
    return urls.toArray(URL[]::new);
  }
}
