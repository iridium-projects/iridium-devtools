package cc.asylum.iridium.graph.diagram.model;

import java.util.List;

/**
 * A visual container grouping beans belonging to the same module or JAR.
 *
 * @param id group identifier
 * @param title displayed module heading
 * @param primary whether this group represents the main application module
 * @param nodes bean cards in this group
 */
public record ModuleGroup(
    String id,
    String title,
    boolean primary,
    List<NodeCard> nodes
) {
}
