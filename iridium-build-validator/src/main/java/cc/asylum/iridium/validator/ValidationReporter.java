package cc.asylum.iridium.validator;

import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.core.result.Unit;
import cc.asylum.iridium.validator.model.Severity;
import cc.asylum.iridium.validator.model.ValidationIssue;
import cc.asylum.iridium.validator.model.ValidationReport;
import cc.asylum.iridium.validator.model.ValidationReportJson;
import cc.asylum.iridium.validator.model.ValidationSummary;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;

import java.nio.file.Path;

/**
 * Logs validation diagnostics via {@code iridium-log} and persists the JSON
 * report via {@code iridium-serialization}.
 */
@Slf4j
@Component
public final class ValidationReporter {

  private final ValidationReportJson reportJson;

  /**
   * Creates the reporter with an injected {@link ValidationReportJson}.
   *
   * @param reportJson JSON serializer and writer for validation reports
   */
  public ValidationReporter(final ValidationReportJson reportJson) {
    this.reportJson = reportJson;
  }

  /**
   * Logs the report and writes it to {@code reportFile} when non-null.
   *
   * @param report     validation report
   * @param reportFile optional JSON output path
   * @return unit result capturing report write errors
   */
  public Result<Unit, Exception> report(final ValidationReport report, final Path reportFile) {
    this.logReport(report);
    if (reportFile == null) {
      return Result.ok(Unit.INSTANCE);
    }
    return reportJson.write(report, reportFile);
  }

  private void logReport(final ValidationReport report) {
    final ValidationSummary summary = report.summary();
    report.issues().forEach(this::logIssue);

    log.info(
      "Iridium validation ({}): {} error(s), {} warning(s) [checked {} config key(s), {} slot(s), {} bean(s)]",
      report.project(),
      summary.errorCount(),
      summary.warningCount(),
      summary.checkedConfigKeys(),
      summary.checkedSlots(),
      summary.checkedBeans()
    );
  }

  private void logIssue(final ValidationIssue issue) {
    final Level level = issue.severity() == Severity.ERROR ? Level.ERROR : Level.WARN;
    if (issue.hint() != null && !issue.hint().isBlank()) {
      log.atLevel(level).log(
        "[{}:{}] {} ({}) | Hint: {}",
        issue.category(),
        issue.code(),
        issue.message(),
        issue.location(),
        issue.hint()
      );
      return;
    }

    log.atLevel(level).log(
      "[{}:{}] {} ({})",
      issue.category(),
      issue.code(),
      issue.message(),
      issue.location()
    );
  }
}
