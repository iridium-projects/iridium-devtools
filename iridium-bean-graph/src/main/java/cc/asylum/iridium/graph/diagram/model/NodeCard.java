package cc.asylum.iridium.graph.diagram.model;

/**
 * A single bean or unresolved-dependency card in the diagram.
 *
 * @param id unique node identifier
 * @param title primary card title (bean simple class name)
 * @param subtitle optional secondary metadata line (e.g. implemented interfaces)
 * @param kind visual kind controlling accent color
 * @param moduleId owning module group identifier
 * @param onReady whether this bean is referenced by an {@code onReady} hook
 */
public record NodeCard(
    String id,
    String title,
    String subtitle,
    NodeKind kind,
    String moduleId,
    boolean onReady
) {
}
