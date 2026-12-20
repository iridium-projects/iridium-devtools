package cc.asylum.iridium.graph.diagram.model;

import java.util.List;

/**
 * Complete typed diagram model ready for layout.
 *
 * @param title diagram heading
 * @param summaryLine compact metrics summary line
 * @param groups module groups ordered for display
 * @param edges directed dependency links
 * @param presentKinds node kinds present in the diagram (used for the legend)
 */
public record Diagram(
    String title,
    String summaryLine,
    List<ModuleGroup> groups,
    List<EdgeLink> edges,
    List<NodeKind> presentKinds
) {
}
