package io.iridium4j.openapi.generator.model;

/**
 * Validation and sanitization constraints extracted from an OpenAPI schema property.
 */
public record FieldConstraints(
  boolean escapeHtml,
  boolean notBlank,
  boolean notNull,
  Integer minSize,
  Integer maxSize,
  Long min,
  Long max,
  boolean positive,
  boolean negative,
  boolean positiveOrZero,
  boolean negativeOrZero,
  boolean email,
  String pattern) {

  public static final FieldConstraints NONE = new FieldConstraints(
    false,
    false,
    false,
    null,
    null,
    null,
    null,
    false,
    false,
    false,
    false,
    false,
    null);

  /**
   * Returns whether either a minimum or maximum size constraint is configured.
   *
   * @return {@code true} if {@link #minSize()} or {@link #maxSize()} is non-null
   */
  public boolean hasSize() {
    return minSize != null || maxSize != null;
  }
}
