package cc.asylum.iridium.openapi.generator.model;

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

    final String normalized = raw.trim();

    for (final ParameterLocation location : values()) {
      if (location.openApiName.equalsIgnoreCase(normalized)) {
        return location;
      }
    }

    throw new IllegalArgumentException("Unsupported OpenAPI parameter location: " + raw);
  }
}
