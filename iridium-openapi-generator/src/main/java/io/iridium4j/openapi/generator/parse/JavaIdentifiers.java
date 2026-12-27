package io.iridium4j.openapi.generator.parse;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Converts OpenAPI identifiers, paths, and references into valid Java names.
 */
public final class JavaIdentifiers {

  private static final Pattern WORD_SPLIT = Pattern.compile("[^A-Za-z0-9]+");
  private static final Set<String> JAVA_KEYWORDS = Set.of(
    "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class",
    "const", "continue", "default", "do", "double", "else", "enum", "extends", "final",
    "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int",
    "interface", "long", "native", "new", "package", "private", "protected", "public",
    "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this",
    "throw", "throws", "transient", "try", "void", "volatile", "while", "var", "record",
    "sealed", "permits", "yield", "true", "false", "null");

  private JavaIdentifiers() {
  }

  /**
   * Converts a raw OpenAPI identifier or path segment into a valid PascalCase Java type name.
   *
   * @param raw input text to convert, or {@code null}/blank
   * @return valid PascalCase Java identifier, defaulting to {@code Value} when no word characters are present
   */
  public static String toPascalCase(final String raw) {
    if (raw == null || raw.isBlank()) {
      return "Value";
    }

    final StringBuilder builder = new StringBuilder();
    for (final String part : WORD_SPLIT.split(raw)) {
      JavaIdentifiers.appendCapitalized(builder, part);
    }

    final String result = builder.toString();
    return result.isEmpty() ? "Value" : guardLeadingDigit(result);
  }

  /**
   * Converts a raw OpenAPI identifier into a sanitized camelCase Java member or parameter name.
   *
   * @param raw input text to convert, or {@code null}/blank
   * @return valid camelCase Java identifier
   */
  public static String toCamelCase(final String raw) {
    final String pascal = toPascalCase(raw);
    final String camel = Character.toLowerCase(pascal.charAt(0)) + pascal.substring(1);
    return sanitize(camel);
  }

  /**
   * Converts a raw OpenAPI enum literal into a valid uppercase Java enum constant name.
   *
   * @param raw enum literal value, or {@code null}/blank
   * @return valid Java enum constant identifier, defaulting to {@code UNKNOWN} when empty
   */
  public static String toEnumConstant(final String raw) {
    if (raw == null || raw.isBlank()) {
      return "UNKNOWN";
    }

    final String normalized = WORD_SPLIT.matcher(raw.trim()).replaceAll("_");
    final String trimmed = trimUnderscores(normalized).toUpperCase(Locale.ROOT);
    if (trimmed.isEmpty()) {
      return "UNKNOWN";
    }

    return Character.isDigit(trimmed.charAt(0)) ? "_" + trimmed : trimmed;
  }

  /**
   * Ensures an identifier is a valid Java name by prefixing leading digits and escaping reserved keywords.
   *
   * @param identifier candidate Java identifier, or {@code null}/blank
   * @return safe Java identifier, defaulting to {@code value} when blank
   */
  public static String sanitize(final String identifier) {
    if (identifier == null || identifier.isBlank()) {
      return "value";
    }

    final String safe = guardLeadingDigit(identifier);
    return JAVA_KEYWORDS.contains(safe) ? safe + "_" : safe;
  }

  /**
   * Extracts the trailing component name from an OpenAPI {@code $ref} pointer.
   *
   * @param ref OpenAPI reference string (for example, {@code #/components/schemas/Order}), or {@code null}/blank
   * @return substring after the last {@code /}, or an empty string if {@code ref} is {@code null} or blank
   */
  public static String refSimpleName(final String ref) {
    if (ref == null || ref.isBlank()) {
      return "";
    }

    final int slash = ref.lastIndexOf('/');
    return slash >= 0 ? ref.substring(slash + 1) : ref;
  }

  private static void appendCapitalized(final StringBuilder builder, final String part) {
    if (part.isEmpty()) {
      return;
    }

    builder.append(Character.toUpperCase(part.charAt(0)));
    if (part.length() > 1) {
      builder.append(part.substring(1));
    }
  }

  private static String guardLeadingDigit(final String value) {
    return Character.isDigit(value.charAt(0)) ? "_" + value : value;
  }

  private static String trimUnderscores(final String value) {
    int start = 0;
    int end = value.length();
    while (start < end && value.charAt(start) == '_') {
      start++;
    }
    while (end > start && value.charAt(end - 1) == '_') {
      end--;
    }
    return value.substring(start, end);
  }
}
