package cc.asylum.iridium.validator.config;

import cc.asylum.iridium.config.source.Keys;
import cc.asylum.iridium.config.source.Sources;
import cc.asylum.iridium.core.component.Component;

import java.util.List;
import java.util.Set;

/**
 * Shared key matching collaborator for configuration validation handlers.
 */
@Component
public final class ConfigConditions {

  /**
   * Returns whether every conditional prefix is present in {@code sources}.
   *
   * @param sources             loaded configuration sources
   * @param conditionalPrefixes parent prefixes that must be present
   * @return {@code true} when all conditional prefixes are present
   */
  public boolean conditionsMet(final Sources sources, final List<String> conditionalPrefixes) {
    return conditionalPrefixes.stream().allMatch(sources::present);
  }

  /**
   * Returns whether {@code key} matches any ignored key or wildcard pattern.
   *
   * @param key             configuration key to check
   * @param ignoredPatterns exact keys or {@code prefix.*} wildcards
   * @return {@code true} when the key should be skipped
   */
  public boolean isIgnored(final String key, final Set<String> ignoredPatterns) {
    if (ignoredPatterns.isEmpty() || key == null) {
      return false;
    }

    final String canonicalKey = Keys.canonical(key);
    return ignoredPatterns.stream().anyMatch(pattern -> this.matchesPattern(canonicalKey, pattern));
  }

  /**
   * Returns whether {@code canonicalKey} equals or is nested under any prefix.
   *
   * @param canonicalKey      canonicalized configuration key
   * @param canonicalPrefixes canonicalized prefixes
   * @return {@code true} when any prefix matches
   */
  public boolean underAnyPrefix(final String canonicalKey, final Set<String> canonicalPrefixes) {
    return canonicalPrefixes.stream().anyMatch(prefix -> this.matchesPrefix(canonicalKey, prefix));
  }

  private boolean matchesPattern(final String canonicalKey, final String pattern) {
    if (pattern == null || pattern.isBlank()) {
      return false;
    }

    final String trimmed = pattern.trim();
    if (trimmed.endsWith(".*")) {
      return this.matchesPrefix(canonicalKey, Keys.canonical(trimmed.substring(0, trimmed.length() - 2)));
    }

    return Keys.canonical(trimmed).equals(canonicalKey);
  }

  private boolean matchesPrefix(final String canonicalKey, final String canonicalPrefix) {
    return canonicalKey.equals(canonicalPrefix)
      || canonicalKey.startsWith(canonicalPrefix + ".")
      || canonicalKey.startsWith(canonicalPrefix + "[");
  }
}
