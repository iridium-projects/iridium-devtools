package io.iridium4j.graph.diagram.layout;

import io.iridium4j.graph.diagram.model.ModuleGroup;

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
