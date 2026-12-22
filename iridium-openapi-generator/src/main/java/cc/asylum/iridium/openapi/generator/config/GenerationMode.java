package cc.asylum.iridium.openapi.generator.config;

import java.util.Locale;

/**
 * Selects which interface types the generator emits from an OpenAPI document.
 */
public enum GenerationMode {

  /** Generates {@code @RestController} server interfaces. */
  SERVER,
  /** Generates {@code @HttpClient} client interfaces. */
  CLIENT,
  /** Generates both server and client interfaces. */
  BOTH;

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
    return switch (raw.trim().toLowerCase(Locale.ROOT)) {
      case "server" -> SERVER;
      case "client" -> CLIENT;
      case "both" -> BOTH;
      default -> throw new IllegalArgumentException(
          "Unknown generation mode '" + raw + "' (expected server, client, or both)");
    };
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
