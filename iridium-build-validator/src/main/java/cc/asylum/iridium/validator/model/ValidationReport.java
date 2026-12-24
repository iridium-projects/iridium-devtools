package cc.asylum.iridium.validator.model;

import cc.asylum.iridium.serialization.Serializable;
import lombok.NonNull;

import java.util.List;

/**
 * Complete build-time validation report for an Iridium application.
 *
 * @param project project name
 * @param issues  all detected issues
 * @param summary aggregate counts and pass/fail status
 */
@Serializable(Serializable.Format.JSON)
public record ValidationReport(
  String project,
  @NonNull List<ValidationIssue> issues,
  ValidationSummary summary
) {

  /**
   * Normalizes issues to an immutable list.
   */
  public ValidationReport {
    issues = List.copyOf(issues);
  }
}
