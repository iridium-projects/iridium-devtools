package io.iridium4j.openapi.generator.parse;

import io.iridium4j.openapi.generator.config.VendorExtensions;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Finds all component schemas referenced directly or transitively by XML media types.
 */
final class XmlUsageCollector {

  private XmlUsageCollector() {
  }

  /**
   * Collects the names of all component schemas referenced directly or transitively by XML request
   * or response media types.
   *
   * @param openApi parsed OpenAPI specification to scan
   * @return ordered set of component schema names that participate in XML payloads
   */
  static Set<String> collect(final OpenAPI openApi) {
    final Set<String> xmlSchemas = new LinkedHashSet<>();
    if (openApi.getPaths() == null) {
      return xmlSchemas;
    }

    final Map<String, Schema> components = openApi.getComponents() == null || openApi.getComponents().getSchemas() == null
        ? Map.of()
        : openApi.getComponents().getSchemas();

    for (final PathItem pathItem : openApi.getPaths().values()) {
      collectPathItem(openApi, pathItem, components, xmlSchemas);
    }

    return xmlSchemas;
  }

  private static void collectPathItem(
      final OpenAPI openApi,
      final PathItem pathItem,
      final Map<String, Schema> components,
      final Set<String> xmlSchemas) {
    for (final Operation operation : pathItem.readOperations()) {
      collectRequestBody(openApi, operation.getRequestBody(), components, xmlSchemas);
      collectResponses(openApi, operation, components, xmlSchemas);
    }
  }

  private static void collectRequestBody(
      final OpenAPI openApi,
      final RequestBody requestBody,
      final Map<String, Schema> components,
      final Set<String> xmlSchemas) {
    final RequestBody resolved = ComponentRefResolver.resolveRequestBody(openApi, requestBody);
    if (resolved == null) {
      return;
    }
    collectContent(resolved.getContent(), components, xmlSchemas);
  }

  private static void collectResponses(
      final OpenAPI openApi,
      final Operation operation,
      final Map<String, Schema> components,
      final Set<String> xmlSchemas) {
    if (operation.getResponses() == null) {
      return;
    }
    for (final ApiResponse response : operation.getResponses().values()) {
      final ApiResponse resolved = ComponentRefResolver.resolveResponse(openApi, response);
      if (resolved != null) {
        collectContent(resolved.getContent(), components, xmlSchemas);
      }
    }
  }

  private static void collectContent(
      final Content content,
      final Map<String, Schema> components,
      final Set<String> xmlSchemas) {
    if (content == null) {
      return;
    }
    for (final Map.Entry<String, MediaType> entry : content.entrySet()) {
      if (isXmlMediaType(entry.getKey())) {
        collectSchema(entry.getValue().getSchema(), components, xmlSchemas);
      }
    }
  }

  private static void collectSchema(
      final Schema<?> schema,
      final Map<String, Schema> components,
      final Set<String> xmlSchemas) {
    if (schema == null) {
      return;
    }
    if (schema.get$ref() != null) {
      final String name = JavaIdentifiers.refSimpleName(schema.get$ref());
      if (xmlSchemas.add(name)) {
        collectSchema(components.get(name), components, xmlSchemas);
      }
      return;
    }
    collectSchema(schema.getItems(), components, xmlSchemas);
    collectProperties(schema, components, xmlSchemas);
  }

  private static void collectProperties(
      final Schema<?> schema,
      final Map<String, Schema> components,
      final Set<String> xmlSchemas) {
    final Map<String, Schema> properties = schema.getProperties();
    if (properties == null) {
      return;
    }
    for (final Schema<?> property : properties.values()) {
      collectSchema(property, components, xmlSchemas);
    }
  }

  /**
   * Checks whether the given media type string represents an XML payload (case-insensitively containing {@code xml}).
   *
   * @param mediaType MIME media type string, or {@code null}
   * @return {@code true} if {@code mediaType} is non-null and denotes an XML media type
   */
  static boolean isXmlMediaType(final String mediaType) {
    return mediaType != null
        && mediaType.toLowerCase(Locale.ROOT).contains(VendorExtensions.XML_MEDIA_TOKEN);
  }
}
