package cc.asylum.iridium.openapi.generator.parse;

import cc.asylum.iridium.openapi.generator.config.VendorExtensions;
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

  static Set<String> collect(final OpenAPI openApi) {
    final Set<String> xmlSchemas = new LinkedHashSet<>();
    if (openApi.getPaths() == null) {
      return xmlSchemas;
    }

    final Map<String, Schema> components = openApi.getComponents() == null || openApi.getComponents().getSchemas() == null
        ? Map.of()
        : openApi.getComponents().getSchemas();

    for (final PathItem pathItem : openApi.getPaths().values()) {
      collectPathItem(pathItem, components, xmlSchemas);
    }

    return xmlSchemas;
  }

  private static void collectPathItem(
      final PathItem pathItem,
      final Map<String, Schema> components,
      final Set<String> xmlSchemas) {
    for (final Operation operation : pathItem.readOperations()) {
      collectRequestBody(operation.getRequestBody(), components, xmlSchemas);
      collectResponses(operation, components, xmlSchemas);
    }
  }

  private static void collectRequestBody(
      final RequestBody requestBody,
      final Map<String, Schema> components,
      final Set<String> xmlSchemas) {
    if (requestBody == null) {
      return;
    }
    collectContent(requestBody.getContent(), components, xmlSchemas);
  }

  private static void collectResponses(
      final Operation operation,
      final Map<String, Schema> components,
      final Set<String> xmlSchemas) {
    if (operation.getResponses() == null) {
      return;
    }
    for (final ApiResponse response : operation.getResponses().values()) {
      collectContent(response.getContent(), components, xmlSchemas);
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

  static boolean isXmlMediaType(final String mediaType) {
    return mediaType != null
        && mediaType.toLowerCase(Locale.ROOT).contains(VendorExtensions.XML_MEDIA_TOKEN);
  }
}
