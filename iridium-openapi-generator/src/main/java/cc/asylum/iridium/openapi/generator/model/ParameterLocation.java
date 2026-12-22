package cc.asylum.iridium.openapi.generator.model;

import java.util.Locale;

/**
 * Supported OpenAPI parameter locations.
 */
public enum ParameterLocation {

  PATH("path"),
  QUERY("query"),
  HEADER("header"),
  COOKIE("cookie");

  private final String openApiName;

  ParameterLocation(final String openApiName) {
    this.openApiName = openApiName;
  }

  public String openApiName() {
    return openApiName;
  }

  public static ParameterLocation parse(final String raw) {
    if (raw == null || raw.isBlank()) {
      return QUERY;
    }
    return switch (raw.trim().toLowerCase(Locale.ROOT)) {
      case "path" -> PATH;
      case "query" -> QUERY;
      case "header" -> HEADER;
      case "cookie" -> COOKIE;
      default -> throw new IllegalArgumentException("Unsupported OpenAPI parameter location: " + raw);
    };
  }
}
