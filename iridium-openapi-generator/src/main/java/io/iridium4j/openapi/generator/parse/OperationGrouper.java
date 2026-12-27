package io.iridium4j.openapi.generator.parse;

import io.iridium4j.openapi.generator.config.ApiGrouping;
import io.iridium4j.openapi.generator.config.GeneratorConfig;
import io.iridium4j.openapi.generator.config.VendorExtensions;
import io.iridium4j.openapi.generator.model.ApiInterfaceModel;
import io.iridium4j.openapi.generator.model.ApiOperationModel;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.tags.Tag;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Groups extracted operations into {@link ApiInterfaceModel} definitions and
 * factors out each interface's longest common static path prefix.
 */
final class OperationGrouper {

  private OperationGrouper() {
  }

  /**
   * Partitions extracted operations into {@link ApiInterfaceModel} groups according to {@code config.grouping()}
   * and computes each interface's shared static base path.
   *
   * @param openApi    parsed OpenAPI specification providing tag descriptions
   * @param operations extracted operations to partition
   * @param config     generator configuration controlling grouping strategy, naming suffix, and blocking mode
   * @return list of grouped API interface models
   */
  static List<ApiInterfaceModel> group(
      final OpenAPI openApi,
      final List<ApiOperationModel> operations,
      final GeneratorConfig config) {
    final Map<String, String> tagDescriptions = indexTagDescriptions(openApi);
    final Map<String, List<ApiOperationModel>> buckets = partition(operations, config.grouping());
    final List<ApiInterfaceModel> interfaces = new ArrayList<>(buckets.size());

    for (final Map.Entry<String, List<ApiOperationModel>> entry : buckets.entrySet()) {
      interfaces.add(buildInterface(entry.getKey(), entry.getValue(), tagDescriptions, config));
    }
    return interfaces;
  }

  private static ApiInterfaceModel buildInterface(
      final String groupName,
      final List<ApiOperationModel> operations,
      final Map<String, String> tagDescriptions,
      final GeneratorConfig config) {
    final String interfaceName = JavaIdentifiers.toPascalCase(groupName) + config.interfaceSuffix();
    final List<String> commonPrefix = commonStaticPrefix(operations);
    final String basePath = commonPrefix.isEmpty() ? "" : "/" + String.join("/", commonPrefix);
    final List<ApiOperationModel> relativized = operations.stream()
        .map(op -> op.withRelativePath(stripPrefix(op.fullPath(), commonPrefix.size())))
        .toList();

    return new ApiInterfaceModel(
        interfaceName,
        groupName,
        tagDescriptions.get(groupName),
        basePath,
        config.blocking(),
        relativized);
  }

  private static Map<String, List<ApiOperationModel>> partition(
      final List<ApiOperationModel> operations,
      final ApiGrouping grouping) {
    final Map<String, List<ApiOperationModel>> buckets = new LinkedHashMap<>();
    for (final ApiOperationModel operation : operations) {
      final String key = groupKey(operation, grouping);
      buckets.computeIfAbsent(key, _ -> new ArrayList<>()).add(operation);
    }
    return buckets;
  }

  private static String groupKey(final ApiOperationModel operation, final ApiGrouping grouping) {
    return switch (grouping) {
      case SINGLE -> VendorExtensions.DEFAULT_GROUP_NAME;
      case TAG -> operation.tags().isEmpty()
          ? VendorExtensions.DEFAULT_GROUP_NAME
          : operation.tags().getFirst();
      case PATH -> firstStaticSegment(operation.fullPath());
    };
  }

  private static String firstStaticSegment(final String path) {
    final List<String> segments = splitPath(path);
    for (final String segment : segments) {
      if (!isVariable(segment)) {
        return segment;
      }
    }
    return VendorExtensions.DEFAULT_GROUP_NAME;
  }

  private static List<String> commonStaticPrefix(final List<ApiOperationModel> operations) {
    if (operations.isEmpty()) {
      return List.of();
    }
    final List<String> first = splitPath(operations.getFirst().fullPath());
    int limit = firstStaticCount(first);

    for (int i = 1; i < operations.size(); i++) {
      final List<String> current = splitPath(operations.get(i).fullPath());
      limit = sharedPrefixLength(first, current, limit);
    }
    return List.copyOf(first.subList(0, limit));
  }

  private static int firstStaticCount(final List<String> segments) {
    int count = 0;
    while (count < segments.size() && !isVariable(segments.get(count))) {
      count++;
    }
    return count;
  }

  private static int sharedPrefixLength(
      final List<String> reference,
      final List<String> candidate,
      final int currentLimit) {
    int max = Math.min(currentLimit, candidate.size());
    int index = 0;
    while (index < max && reference.get(index).equals(candidate.get(index))) {
      index++;
    }
    return index;
  }

  private static String stripPrefix(final String fullPath, final int prefixSegmentCount) {
    final List<String> segments = splitPath(fullPath);
    if (prefixSegmentCount >= segments.size()) {
      return "";
    }
    return "/" + String.join("/", segments.subList(prefixSegmentCount, segments.size()));
  }

  private static List<String> splitPath(final String path) {
    if (path == null || path.isBlank() || "/".equals(path)) {
      return List.of();
    }
    return Arrays.stream(path.split("/"))
        .filter(segment -> !segment.isEmpty())
        .toList();
  }

  private static boolean isVariable(final String segment) {
    return segment.startsWith("{") && segment.endsWith("}");
  }

  private static Map<String, String> indexTagDescriptions(final OpenAPI openApi) {
    if (openApi.getTags() == null) {
      return Map.of();
    }
    final Map<String, String> descriptions = new LinkedHashMap<>();
    for (final Tag tag : openApi.getTags()) {
      if (tag.getName() != null && tag.getDescription() != null) {
        descriptions.put(tag.getName(), tag.getDescription());
      }
    }
    return descriptions;
  }
}
