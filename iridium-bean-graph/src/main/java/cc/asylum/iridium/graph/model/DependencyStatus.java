package cc.asylum.iridium.graph.model;

/**
 * Resolution outcome for a declared bean dependency.
 */
public enum DependencyStatus {
  /** Resolved to the expected bean(s). */
  RESOLVED,
  /** Optional dependency with no matching bean. */
  OPTIONAL_EMPTY,
  /** Required single dependency with no matching bean. */
  MISSING,
  /** Single or optional dependency matched more than one bean. */
  AMBIGUOUS
}
