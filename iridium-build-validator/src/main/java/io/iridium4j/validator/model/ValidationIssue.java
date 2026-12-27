package io.iridium4j.validator.model;

import io.iridium4j.serialization.Serializable;

/**
 * A single diagnostic finding produced by build-time validation.
 *
 * @param severity error or warning severity
 * @param category validation area ({@code CONFIG}, {@code COMPONENT}, or {@code BEAN})
 * @param code     stable machine-readable issue code
 * @param message  concise description of the issue
 * @param location offending key, slot, bean, or owner
 * @param hint     actionable remediation hint, or {@code null}
 */
@Serializable(Serializable.Format.JSON)
public record ValidationIssue(
  Severity severity,
  ValidationCategory category,
  Code code,
  String message,
  String location,
  String hint
) {

  /**
   * Stable machine-readable codes identifying specific build validation issues.
   */
  public enum Code {
    COMPONENT_MISSING_SLOT,
    COMPONENT_DUPLICATE_SLOT,
    CONFIG_LOAD_FAILED,
    CONFIG_MISSING_OBJECT,
    CONFIG_MISSING_KEY,
    CONFIG_INVALID_VALUE,
    CONFIG_UNKNOWN_KEY,
    BEAN_MISSING_DEPENDENCY,
    BEAN_AMBIGUOUS_DEPENDENCY,
    BEAN_CIRCULAR_DEPENDENCY,
    BEAN_DUPLICATE_NAME,
    BEAN_DUPLICATE_REGISTRAR
  }
}
