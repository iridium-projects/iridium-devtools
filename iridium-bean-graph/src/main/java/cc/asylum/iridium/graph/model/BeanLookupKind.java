package cc.asylum.iridium.graph.model;

/**
 * Lookup strategy used when resolving a bean dependency from the pool.
 */
public enum BeanLookupKind {
  /** Single required bean lookup ({@code pool.get(Type.class)}). */
  SINGLE,
  /** Optional single bean lookup ({@code pool.find(Type.class)}). */
  OPTIONAL,
  /** Multi-bean collection lookup ({@code pool.all(Type.class)}). */
  ALL
}
