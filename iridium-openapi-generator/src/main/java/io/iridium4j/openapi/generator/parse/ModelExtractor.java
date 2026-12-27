package io.iridium4j.openapi.generator.parse;

import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.openapi.generator.config.VendorExtensions;
import io.iridium4j.openapi.generator.model.EnumModel;
import io.iridium4j.openapi.generator.model.FieldConstraints;
import io.iridium4j.openapi.generator.model.ModelField;
import io.iridium4j.openapi.generator.model.ModelType;
import io.iridium4j.openapi.generator.model.RecordModel;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Schema;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Extracts Java {@link ModelType} definitions from OpenAPI {@code components.schemas}.
 */
final class ModelExtractor {

  private ModelExtractor() {
  }

  /**
   * Extracts all record and enum model definitions declared under {@code components.schemas}.
   *
   * @param openApi      parsed OpenAPI specification
   * @param typeResolver resolver mapping OpenAPI schemas to Forgery {@link TypeRef} types
   * @param xmlSchemas   schema names referenced directly or transitively by XML media types
   * @return list of extracted model definitions, or an empty list if no schemas are defined
   */
  static List<ModelType> extract(
      final OpenAPI openApi,
      final SchemaTypeResolver typeResolver,
      final Set<String> xmlSchemas) {
    if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
      return List.of();
    }

    final List<ModelType> models = new ArrayList<>();
    for (final Map.Entry<String, Schema> entry : openApi.getComponents().getSchemas().entrySet()) {
      final ModelType model = extractModel(entry.getKey(), entry.getValue(), typeResolver, xmlSchemas);
      if (model != null) {
        models.add(model);
      }
    }
    return models;
  }

  private static ModelType extractModel(
      final String rawName,
      final Schema<?> schema,
      final SchemaTypeResolver typeResolver,
      final Set<String> xmlSchemas) {
    if (schema == null) {
      return null;
    }

    final String name = JavaIdentifiers.toPascalCase(rawName);
    if (isStringEnum(schema)) {
      final List<String> values = schema.getEnum().stream().map(String::valueOf).toList();
      return new EnumModel(name, schema.getDescription(), values);
    }

    final boolean supportsXml = xmlSchemas.contains(rawName) || declaresXmlFormat(schema);
    final List<ModelField> fields = extractFields(schema, typeResolver);
    return new RecordModel(name, schema.getDescription(), supportsXml, fields);
  }

  private static boolean isStringEnum(final Schema<?> schema) {
    final String type = SchemaTypeResolver.schemaType(schema);
    return (type == null || "string".equals(type))
        && schema.getEnum() != null
        && !schema.getEnum().isEmpty();
  }

  private static List<ModelField> extractFields(
      final Schema<?> schema,
      final SchemaTypeResolver typeResolver) {
    final Map<String, Schema> properties = schema.getProperties();
    if (properties == null || properties.isEmpty()) {
      return List.of();
    }

    final Set<String> requiredNames = schema.getRequired() == null
        ? Set.of()
        : new HashSet<>(schema.getRequired());
    final List<ModelField> fields = new ArrayList<>(properties.size());

    for (final Map.Entry<String, Schema> entry : properties.entrySet()) {
      final String propName = entry.getKey();
      final Schema<?> propSchema = entry.getValue();
      final boolean required = requiredNames.contains(propName);
      final TypeRef type = typeResolver.resolve(propSchema, required);
      final FieldConstraints constraints = extractConstraints(propSchema, type, required);
      fields.add(new ModelField(
          propName,
          JavaIdentifiers.toCamelCase(propName),
          type,
          propSchema.getDescription(),
          required,
          constraints));
    }

    return fields;
  }

  private static FieldConstraints extractConstraints(
      final Schema<?> schema,
      final TypeRef type,
      final boolean required) {
    final boolean isString = TypeRef.STRING.equals(type);
    final boolean escapeHtml = readFlag(schema, VendorExtensions.IRIDIUM_ESCAPE_HTML, VendorExtensions.ESCAPE_HTML);
    final boolean explicitNotBlank = readFlag(schema, VendorExtensions.IRIDIUM_NOT_BLANK, VendorExtensions.NOT_BLANK);
    final Integer minSize = firstNonNull(schema.getMinLength(), schema.getMinItems());
    final Integer maxSize = firstNonNull(schema.getMaxLength(), schema.getMaxItems());

    final boolean notBlank = isString && (explicitNotBlank || (required && minSize != null && minSize >= 1));
    final boolean notNull = required && !notBlank && !type.isPrimitive();
    final Long min = toLong(schema.getMinimum());
    final Long max = toLong(schema.getMaximum());
    final boolean email = isString && VendorExtensions.EMAIL_FORMAT.equalsIgnoreCase(schema.getFormat());
    final String pattern = schema.getPattern();

    return new FieldConstraints(escapeHtml, notBlank, notNull, minSize, maxSize, min, max, email, pattern);
  }

  /**
   * Reads a boolean vendor extension flag from the given schema's extension map.
   *
   * @param schema      OpenAPI schema whose extensions are inspected
   * @param primaryKey  preferred extension key
   * @param fallbackKey fallback extension key checked when {@code primaryKey} is absent
   * @return {@code true} if the resolved extension value is truthy
   */
  static boolean readFlag(final Schema<?> schema, final String primaryKey, final String fallbackKey) {
    return readFlag(schema.getExtensions(), primaryKey, fallbackKey);
  }

  /**
   * Reads a boolean vendor extension flag from a raw extension map, checking {@code primaryKey} before {@code fallbackKey}.
   *
   * @param extensions  extension map to inspect, or {@code null}
   * @param primaryKey  preferred extension key
   * @param fallbackKey fallback extension key checked when {@code primaryKey} is absent
   * @return {@code true} if the resolved extension value is {@code Boolean.TRUE} or parses to {@code true}
   */
  static boolean readFlag(
      final Map<String, Object> extensions,
      final String primaryKey,
      final String fallbackKey) {
    if (extensions == null) {
      return false;
    }
    final Object value = extensions.containsKey(primaryKey)
        ? extensions.get(primaryKey)
        : extensions.get(fallbackKey);
    return value instanceof Boolean flag ? flag : Boolean.parseBoolean(String.valueOf(value));
  }

  private static boolean declaresXmlFormat(final Schema<?> schema) {
    final Map<String, Object> extensions = schema.getExtensions();
    if (extensions == null) {
      return false;
    }
    final Object raw = extensions.get(VendorExtensions.IRIDIUM_FORMATS);
    if (!(raw instanceof List<?> formats)) {
      return false;
    }
    return formats.stream()
        .map(String::valueOf)
        .anyMatch(format -> format.equalsIgnoreCase(VendorExtensions.XML_MEDIA_TOKEN));
  }

  private static Integer firstNonNull(final Integer first, final Integer second) {
    return first != null ? first : second;
  }

  private static Long toLong(final BigDecimal value) {
    return value == null ? null : value.longValue();
  }
}
