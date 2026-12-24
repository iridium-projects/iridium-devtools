package cc.asylum.iridium.validator;

import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.validator.model.Severity;
import cc.asylum.iridium.validator.model.ValidationIssue;
import cc.asylum.iridium.validator.model.ValidationReport;
import cc.asylum.iridium.validator.model.ValidationSummary;
import cc.asylum.iridium.validator.rule.ValidationCase;
import cc.asylum.iridium.validator.rule.ValidationCaseProvider;
import cc.asylum.iridium.validator.rule.ValidationCollector;
import cc.asylum.iridium.validator.rule.ValidationHandler;
import cc.asylum.iridium.validator.scan.ApplicationScanner;
import cc.asylum.iridium.validator.scan.ValidationContext;

import java.util.ArrayList;
import java.util.List;

/**
 * Orchestrates application scanning, DI-registered {@link ValidationCaseProvider}s,
 * matching {@link ValidationHandler} rules, and reporting.
 */
@Component
public final class BuildValidator {

  private final ApplicationScanner scanner;
  private final List<ValidationCaseProvider> caseProviders;
  private final List<ValidationHandler> handlers;
  private final ValidationReporter reporter;

  /**
   * Creates the validator with constructor-injected collaborators.
   *
   * @param scanner       scans the target application classpath
   * @param caseProviders all registered validation case providers
   * @param handlers      all registered validation rule handlers
   * @param reporter      prints and writes the validation report
   */
  public BuildValidator(
    final ApplicationScanner scanner,
    final List<ValidationCaseProvider> caseProviders,
    final List<ValidationHandler> handlers,
    final ValidationReporter reporter
  ) {
    this.scanner = scanner;
    this.caseProviders = caseProviders;
    this.handlers = handlers;
    this.reporter = reporter;
  }

  /**
   * Runs all enabled case providers and matching handlers against the target
   * application exposed by {@code appClassLoader}.
   *
   * @param projectName    project name
   * @param appClassLoader isolated application class loader
   * @param options        validation options
   * @return generated validation report
   */
  public ValidationReport validate(
    final String projectName,
    final ClassLoader appClassLoader,
    final ValidationOptions options
  ) {
    final ValidationContext context = scanner.scan(projectName, appClassLoader, options);
    final List<ValidationIssue> allIssues = new ArrayList<>();
    final int[] counts = new int[3];

    for (final ValidationCaseProvider provider : caseProviders) {
      if (!provider.isEnabled(options)) {
        continue;
      }
      final ValidationCase validationCase = provider.create(context);
      final ValidationCollector collector = this.evaluateCase(validationCase);
      allIssues.addAll(collector.issues());
      counts[validationCase.category().ordinal()] += collector.checkedCount();
    }

    final int errors = this.countBySeverity(allIssues, Severity.ERROR);
    final int warnings = this.countBySeverity(allIssues, Severity.WARNING);
    final ValidationSummary summary = new ValidationSummary(
      errors,
      warnings,
      counts[0],
      counts[1],
      counts[2],
      errors == 0
    );

    final ValidationReport report = new ValidationReport(projectName, allIssues, summary);
    reporter.report(report, options.reportFile())
      .ifErr(error -> {
        throw new IllegalStateException("Failed to write validation report", error);
      });
    return report;
  }

  /**
   * Returns all DI-registered case providers.
   *
   * @return immutable list of case providers
   */
  public List<ValidationCaseProvider> caseProviders() {
    return List.copyOf(caseProviders);
  }

  /**
   * Returns all DI-registered validation handlers.
   *
   * @return immutable list of handlers
   */
  public List<ValidationHandler> handlers() {
    return List.copyOf(handlers);
  }

  private ValidationCollector evaluateCase(final ValidationCase validationCase) {
    final ValidationCollector collector = new ValidationCollector(validationCase.baseCheckedCount());
    handlers.stream()
      .filter(handler -> handler.supports(validationCase))
      .forEach(handler -> handler.handle(validationCase, collector));

    return collector;
  }

  private int countBySeverity(final List<ValidationIssue> issues, final Severity severity) {
    return (int) issues.stream().filter(issue -> issue.severity() == severity).count();
  }
}
