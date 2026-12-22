package cc.asylum.iridium.openapi.generator.config;

import java.util.Locale;

/**
 * Controls how OpenAPI operations are partitioned into generated interfaces.
 */
public enum ApiGrouping {

  /**
   * Groups operations by their first OpenAPI tag.
   */
  TAG("tag"),

  /**
   * Groups operations by their first non-variable path segment.
   */
  PATH("path"),

  /**
   * Places every operation in a single interface.
   */
  SINGLE("single");

  private final String parsed;

  ApiGrouping(final String parsed) {
    this.parsed = parsed;
  }

  /**
   * Parses a grouping strategy case-insensitively.
   *
   * @param raw the grouping name
   * @return the matching strategy
   */
  public static ApiGrouping parse(final String raw) {
    if (raw == null || raw.isBlank()) {
      return TAG;
    }

    final String normalized = raw.trim();

    for (final ApiGrouping grouping : values()) {
      if (grouping.parsed.equalsIgnoreCase(normalized)) {
        return grouping;
      }
    }

    throw new IllegalArgumentException("Unknown grouping strategy '" + raw + "' (expected tag, path, or single)");
  }
}
