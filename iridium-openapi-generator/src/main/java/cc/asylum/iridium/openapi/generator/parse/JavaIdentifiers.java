package cc.asylum.iridium.openapi.generator.parse;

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

  public static String toCamelCase(final String raw) {
    final String pascal = toPascalCase(raw);
    final String camel = Character.toLowerCase(pascal.charAt(0)) + pascal.substring(1);
    return sanitize(camel);
  }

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

  public static String sanitize(final String identifier) {
    if (identifier == null || identifier.isBlank()) {
      return "value";
    }

    final String safe = guardLeadingDigit(identifier);
    return JAVA_KEYWORDS.contains(safe) ? safe + "_" : safe;
  }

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
