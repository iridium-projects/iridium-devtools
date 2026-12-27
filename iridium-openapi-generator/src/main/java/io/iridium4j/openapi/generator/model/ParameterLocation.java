package io.iridium4j.openapi.generator.model;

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

  /**
   * Returns the lowercase OpenAPI specification token for this parameter location (for example, {@code query}).
   *
   * @return OpenAPI {@code in} location name
   */
  public String openApiName() {
    return openApiName;
  }

  /**
   * Parses an OpenAPI parameter location string, defaulting to {@link #QUERY} when {@code raw} is {@code null} or blank.
   *
   * @param raw raw OpenAPI {@code in} value, or {@code null}/blank
   * @return matching {@link ParameterLocation}
   */
  public static ParameterLocation parse(final String raw) {
    if (raw == null || raw.isBlank()) {
      return QUERY;
    }

    final String normalized = raw.trim();

    for (final ParameterLocation location : values()) {
      if (location.openApiName.equalsIgnoreCase(normalized)) {
        return location;
      }
    }

    throw new IllegalArgumentException("Unsupported OpenAPI parameter location: " + raw);
  }
}
