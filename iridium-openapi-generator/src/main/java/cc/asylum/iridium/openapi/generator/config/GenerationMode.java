package cc.asylum.iridium.openapi.generator.config;

/**
 * Selects which interface types the generator emits from an OpenAPI document.
 */
public enum GenerationMode {

  /**
   * Generates {@code @RestController} server interfaces.
   */
  SERVER("server"),

  /**
   * Generates {@code @HttpClient} client interfaces.
   */
  CLIENT("client"),

  /**
   * Generates both server and client interfaces.
   */
  BOTH("both");

  private final String parsed;

  GenerationMode(final String parsed) {
    this.parsed = parsed;
  }

  /**
   * Parses a mode string case-insensitively.
   *
   * @param raw the mode name
   * @return the matching mode
   */
  public static GenerationMode parse(final String raw) {
    if (raw == null || raw.isBlank()) {
      return SERVER;
    }

    final String normalized = raw.trim();

    for (final GenerationMode mode : values()) {
      if (mode.parsed.equalsIgnoreCase(normalized)) {
        return mode;
      }
    }

    throw new IllegalArgumentException("Unknown generation mode '" + raw + "' (expected server, client, or both)");
  }

  /**
   * @return {@code true} when server interfaces should be generated
   */
  public boolean includesServer() {
    return this == SERVER || this == BOTH;
  }

  /**
   * @return {@code true} when client interfaces should be generated
   */
  public boolean includesClient() {
    return this == CLIENT || this == BOTH;
  }
}
