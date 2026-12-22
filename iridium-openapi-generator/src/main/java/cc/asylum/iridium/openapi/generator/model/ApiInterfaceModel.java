package cc.asylum.iridium.openapi.generator.model;

import java.util.List;

/**
 * Model describing a generated API interface grouping related operations.
 */
public record ApiInterfaceModel(
    String name,
    String tagName,
    String tagDescription,
    String basePath,
    boolean blocking,
    List<ApiOperationModel> operations) {
}
