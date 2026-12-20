package cc.asylum.iridium.graph.diagram.layout;

import cc.asylum.iridium.graph.diagram.model.ModuleGroup;

/**
 * Positioned module group box.
 */
public record PositionedGroup(
    ModuleGroup group,
    double x,
    double y,
    double width,
    double height
) {
}
