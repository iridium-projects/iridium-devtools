package cc.asylum.iridium.openapi.generator.config;

import java.util.Locale;

/**
 * Controls how OpenAPI operations are partitioned into generated interfaces.
 */
public enum ApiGrouping {

  /** Groups operations by their first OpenAPI tag. */
  TAG,
  /** Groups operations by their first non-variable path segment. */
  PATH,
  /** Places every operation in a single interface. */
  SINGLE;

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
    return switch (raw.trim().toLowerCase(Locale.ROOT)) {
      case "tag" -> TAG;
      case "path" -> PATH;
      case "single" -> SINGLE;
      default -> throw new IllegalArgumentException(
          "Unknown grouping strategy '" + raw + "' (expected tag, path, or single)");
    };
  }
}
