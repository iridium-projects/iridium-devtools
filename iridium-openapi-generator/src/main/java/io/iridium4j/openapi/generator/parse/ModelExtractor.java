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
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Extracts Java {@link ModelType} definitions from OpenAPI {@code components.schemas}.
 */
@Slf4j
final class ModelExtractor {

  private static final BigDecimal INT_MIN = BigDecimal.valueOf(Integer.MIN_VALUE);
  private static final BigDecimal INT_MAX = BigDecimal.valueOf(Integer.MAX_VALUE);
  private static final BigDecimal LONG_MIN = BigDecimal.valueOf(Long.MIN_VALUE);
  private static final BigDecimal LONG_MAX = BigDecimal.valueOf(Long.MAX_VALUE);

  private static final TypeRef INTEGER_BOXED = TypeRef.of(Integer.class);
  private static final TypeRef LONG_BOXED = TypeRef.of(Long.class);

  private ModelExtractor() {
  }

  /**
   * Extracts all record and enum model definitions declared under {@code components.schemas}.
   *
   * @param openApi      parsed OpenAPI specification
   * @param typeResolver resolver mapping OpenAPI schemas to Forgery {@link TypeRef} types
   * @param xmlSchemas   schema names referenced directly or transitively by XML media types
   * @param validation   whether strict validation enforcement is active
   * @return list of extracted model definitions, or an empty list if no schemas are defined
   */
  @SuppressWarnings("rawtypes")
  static List<ModelType> extract(
      final OpenAPI openApi,
      final SchemaTypeResolver typeResolver,
      final Set<String> xmlSchemas,
      final boolean validation) {
    if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
      return List.of();
    }

    final List<ModelType> models = new ArrayList<>();
    for (final Map.Entry<String, Schema> entry : openApi.getComponents().getSchemas().entrySet()) {
      final ModelType model = extractModel(entry.getKey(), entry.getValue(), typeResolver, xmlSchemas, validation);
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
      final Set<String> xmlSchemas,
      final boolean validation) {
    if (schema == null) {
      return null;
    }

    final String name = JavaIdentifiers.toPascalCase(rawName);
    if (isStringEnum(schema)) {
      final List<String> values = schema.getEnum().stream().map(String::valueOf).toList();
      return new EnumModel(name, schema.getDescription(), values);
    }

    if (validation) {
      checkTopLevelUnsupportedConstraints(rawName, schema);
      warnStructuralKeywords("schema '" + rawName + "'", schema);
    }

    final boolean supportsXml = xmlSchemas.contains(rawName) || declaresXmlFormat(schema);
    final List<ModelField> fields = extractFields(rawName, schema, typeResolver, validation);
    return new RecordModel(name, schema.getDescription(), supportsXml, fields);
  }

  private static void checkTopLevelUnsupportedConstraints(final String schemaName, final Schema<?> schema) {
    final String location = "schema '" + schemaName + "'";
    if (schema.getEnum() != null && !schema.getEnum().isEmpty()) {
      throw unsupportedConstraint(location, "non-string enum");
    }
    if (schema.getConst() != null) {
      throw unsupportedConstraint(location, "const");
    }
    if (schema.getMultipleOf() != null) {
      throw unsupportedConstraint(location, "multipleOf");
    }
  }

  private static boolean isStringEnum(final Schema<?> schema) {
    final String type = SchemaTypeResolver.schemaType(schema);
    return (type == null || "string".equals(type))
        && schema.getEnum() != null
        && !schema.getEnum().isEmpty();
  }

  @SuppressWarnings("rawtypes")
  private static List<ModelField> extractFields(
      final String schemaName,
      final Schema<?> schema,
      final SchemaTypeResolver typeResolver,
      final boolean validation) {
    final Map<String, Schema> properties = schema.getProperties();
    if (properties == null || properties.isEmpty()) {
      return List.of();
    }

    final Set<String> requiredNames = schema.getRequired() == null
        ? Set.of()
        : new HashSet<>(schema.getRequired());
    final List<ModelField> fields = new ArrayList<>(properties.size());
    final Map<String, String> seenJavaNames = new LinkedHashMap<>();

    for (final Map.Entry<String, Schema> entry : properties.entrySet()) {
      final String propName = entry.getKey();
      final Schema<?> propSchema = entry.getValue();
      final String javaName = JavaIdentifiers.toCamelCase(propName);
      final String colliding = seenJavaNames.putIfAbsent(javaName, propName);
      if (colliding != null) {
        throw new IllegalArgumentException(
            "Schema '" + schemaName + "' has colliding Java field name '" + javaName
                + "' for OpenAPI properties '" + colliding + "' and '" + propName + "'");
      }

      final boolean required = requiredNames.contains(propName);
      final boolean primitivePreferred = !validation && required;
      final TypeRef type = typeResolver.resolve(propSchema, primitivePreferred);
      final FieldConstraints constraints = extractConstraints(schemaName, propName, propSchema, type, required, validation);
      fields.add(new ModelField(
          propName,
          javaName,
          type,
          propSchema.getDescription(),
          required,
          constraints));
    }

    return fields;
  }

  private static FieldConstraints extractConstraints(
      final String schemaName,
      final String propName,
      final Schema<?> schema,
      final TypeRef type,
      final boolean required,
      final boolean validation) {
    final String location = "schema '" + schemaName + "." + propName + "'";
    if (validation) {
      checkPropertyUnsupportedConstraints(location, schema);
      warnStructuralKeywords(location, schema);
    }

    final boolean isString = TypeRef.STRING.equals(type);
    final boolean escapeHtml = readFlag(schema, VendorExtensions.IRIDIUM_ESCAPE_HTML, VendorExtensions.ESCAPE_HTML);
    final boolean explicitNotBlank = readFlag(schema, VendorExtensions.IRIDIUM_NOT_BLANK, VendorExtensions.NOT_BLANK);
    final Integer minSize = firstNonNull(schema.getMinLength(), schema.getMinItems());
    final Integer maxSize = firstNonNull(schema.getMaxLength(), schema.getMaxItems());

    final boolean notBlank = isString && (explicitNotBlank || (required && minSize != null && minSize >= 1));
    final boolean notNull = required && !notBlank && !type.isPrimitive();

    final NumericBounds bounds = resolveNumericBounds(location, schema, type, validation);
    final boolean email = isString && VendorExtensions.EMAIL_FORMAT.equalsIgnoreCase(schema.getFormat());
    final String pattern = schema.getPattern();

    return new FieldConstraints(
        escapeHtml,
        notBlank,
        notNull,
        minSize,
        maxSize,
        bounds.min(),
        bounds.max(),
        bounds.positive(),
        bounds.negative(),
        bounds.positiveOrZero(),
        bounds.negativeOrZero(),
        email,
        pattern);
  }

  private static void checkPropertyUnsupportedConstraints(final String location, final Schema<?> schema) {
    if (schema.getMultipleOf() != null) {
      throw unsupportedConstraint(location, "multipleOf");
    }
    if (schema.getConst() != null) {
      throw unsupportedConstraint(location, "const");
    }
    if (schema.getEnum() != null && !schema.getEnum().isEmpty()) {
      final String kind = isStringEnum(schema) ? "inline enum" : "non-string enum";
      throw unsupportedConstraint(location, kind);
    }
    if (schema.getItems() != null && schema.getItems().get$ref() == null) {
      final List<String> itemConstraints = collectScalarConstraintNames(schema.getItems());
      if (!itemConstraints.isEmpty()) {
        throw unsupportedConstraint(location + "[] (items)", String.join(", ", itemConstraints));
      }
    }
    if (schema.getAdditionalProperties() instanceof final Schema<?> valueSchema && valueSchema.get$ref() == null) {
      final List<String> mapConstraints = collectScalarConstraintNames(valueSchema);
      if (!mapConstraints.isEmpty()) {
        throw unsupportedConstraint(location + " (additionalProperties value)", String.join(", ", mapConstraints));
      }
    }
  }

  private static void warnStructuralKeywords(final String location, final Schema<?> schema) {
    final List<String> unenforced = new ArrayList<>();
    if (Boolean.FALSE.equals(schema.getAdditionalProperties())) {
      unenforced.add("additionalProperties: false");
    }
    if (schema.getMinProperties() != null) {
      unenforced.add("minProperties");
    }
    if (schema.getMaxProperties() != null) {
      unenforced.add("maxProperties");
    }
    if (Boolean.TRUE.equals(schema.getReadOnly())) {
      unenforced.add("readOnly");
    }
    if (Boolean.TRUE.equals(schema.getWriteOnly())) {
      unenforced.add("writeOnly");
    }
    if (!unenforced.isEmpty()) {
      log.warn(
          "OpenAPI {} declares structural keyword(s) not enforced by bean validation: {}",
          location,
          String.join(", ", unenforced));
    }
  }

  /**
   * Collects OpenAPI scalar/collection constraint keyword names declared directly
   * on {@code schema}.
   *
   * @param schema schema to inspect, or {@code null}
   * @return list of declared constraint keyword names
   */
  static List<String> collectScalarConstraintNames(final Schema<?> schema) {
    if (schema == null) {
      return List.of();
    }

    final List<String> found = new ArrayList<>();
    if (schema.getMinimum() != null) {
      found.add("minimum");
    }
    if (schema.getMaximum() != null) {
      found.add("maximum");
    }
    if (Boolean.TRUE.equals(schema.getExclusiveMinimum()) || schema.getExclusiveMinimumValue() != null) {
      found.add("exclusiveMinimum");
    }
    if (Boolean.TRUE.equals(schema.getExclusiveMaximum()) || schema.getExclusiveMaximumValue() != null) {
      found.add("exclusiveMaximum");
    }
    if (schema.getMinLength() != null) {
      found.add("minLength");
    }
    if (schema.getMaxLength() != null) {
      found.add("maxLength");
    }
    if (schema.getPattern() != null && !schema.getPattern().isBlank()) {
      found.add("pattern");
    }
    if (schema.getMinItems() != null) {
      found.add("minItems");
    }
    if (schema.getMaxItems() != null) {
      found.add("maxItems");
    }
    if (schema.getMultipleOf() != null) {
      found.add("multipleOf");
    }
    if (schema.getEnum() != null && !schema.getEnum().isEmpty()) {
      found.add("enum");
    }
    if (schema.getConst() != null) {
      found.add("const");
    }
    if (VendorExtensions.EMAIL_FORMAT.equalsIgnoreCase(schema.getFormat())) {
      found.add("format: email");
    }
    return found;
  }

  private static NumericBounds resolveNumericBounds(
      final String location,
      final Schema<?> schema,
      final TypeRef type,
      final boolean validation) {
    final Bound lower = extractLowerBound(schema);
    final Bound upper = extractUpperBound(schema);
    if (lower == null && upper == null) {
      return NumericBounds.NONE;
    }

    if (lower != null && upper != null) {
      final int cmp = lower.value().compareTo(upper.value());
      if (cmp > 0 || (cmp == 0 && (lower.exclusive() || upper.exclusive()))) {
        if (validation) {
          throw new IllegalArgumentException(
              "Impossible numeric range on " + location + ": minimum exceeds maximum");
        }
        return NumericBounds.NONE;
      }
    }

    final boolean integerType = isIntegerType(schema, type);
    final boolean int64 = isInt64(schema, type);

    Long min = null;
    Long max = null;
    boolean positive = false;
    boolean negative = false;
    boolean positiveOrZero = false;
    boolean negativeOrZero = false;

    if (lower != null) {
      final ResolvedBound resolved = resolveLowerBound(location, lower, integerType, int64, validation);
      min = resolved.exactValue();
      positive = resolved.strictZero();
      positiveOrZero = resolved.inclusiveZero();
    }

    if (upper != null) {
      final ResolvedBound resolved = resolveUpperBound(location, upper, integerType, int64, validation);
      max = resolved.exactValue();
      negative = resolved.strictZero();
      negativeOrZero = resolved.inclusiveZero();
    }

    return new NumericBounds(min, max, positive, negative, positiveOrZero, negativeOrZero);
  }

  private static ResolvedBound resolveLowerBound(
      final String location,
      final Bound lower,
      final boolean integerType,
      final boolean int64,
      final boolean validation) {
    final BigDecimal normalized = lower.value().stripTrailingZeros();
    final boolean isZero = normalized.compareTo(BigDecimal.ZERO) == 0;

    if (integerType) {
      if (normalized.scale() > 0) {
        if (validation) {
          throw unrepresentableBound(location, "minimum", lower.value(), lower.exclusive());
        }
        return ResolvedBound.NONE;
      }
      final BigDecimal adjusted = lower.exclusive() ? normalized.add(BigDecimal.ONE) : normalized;
      final Long exact = toExactIntegerBound(location, "minimum", adjusted, int64, validation);
      if (exact == null) {
        return ResolvedBound.NONE;
      }
      if (!lower.exclusive() && exact == 0L) {
        return new ResolvedBound(null, false, true);
      }
      return new ResolvedBound(exact, false, false);
    }

    if (isZero) {
      return lower.exclusive()
          ? new ResolvedBound(null, true, false)
          : new ResolvedBound(null, false, true);
    }

    if (!lower.exclusive() && normalized.scale() <= 0) {
      final Long exact = toExactLong(location, "minimum", normalized, validation);
      return exact == null ? ResolvedBound.NONE : new ResolvedBound(exact, false, false);
    }

    if (validation) {
      throw unrepresentableBound(location, "minimum", lower.value(), lower.exclusive());
    }
    return ResolvedBound.NONE;
  }

  private static ResolvedBound resolveUpperBound(
      final String location,
      final Bound upper,
      final boolean integerType,
      final boolean int64,
      final boolean validation) {
    final BigDecimal normalized = upper.value().stripTrailingZeros();
    final boolean isZero = normalized.compareTo(BigDecimal.ZERO) == 0;

    if (integerType) {
      if (normalized.scale() > 0) {
        if (validation) {
          throw unrepresentableBound(location, "maximum", upper.value(), upper.exclusive());
        }
        return ResolvedBound.NONE;
      }
      final BigDecimal adjusted = upper.exclusive() ? normalized.subtract(BigDecimal.ONE) : normalized;
      final Long exact = toExactIntegerBound(location, "maximum", adjusted, int64, validation);
      if (exact == null) {
        return ResolvedBound.NONE;
      }
      if (!upper.exclusive() && exact == 0L) {
        return new ResolvedBound(null, false, true);
      }
      return new ResolvedBound(exact, false, false);
    }

    if (isZero) {
      return upper.exclusive()
          ? new ResolvedBound(null, true, false)
          : new ResolvedBound(null, false, true);
    }

    if (!upper.exclusive() && normalized.scale() <= 0) {
      final Long exact = toExactLong(location, "maximum", normalized, validation);
      return exact == null ? ResolvedBound.NONE : new ResolvedBound(exact, false, false);
    }

    if (validation) {
      throw unrepresentableBound(location, "maximum", upper.value(), upper.exclusive());
    }
    return ResolvedBound.NONE;
  }

  private static Long toExactIntegerBound(
      final String location,
      final String keyword,
      final BigDecimal value,
      final boolean int64,
      final boolean validation) {
    final BigDecimal minAllowed = int64 ? LONG_MIN : INT_MIN;
    final BigDecimal maxAllowed = int64 ? LONG_MAX : INT_MAX;
    if (value.compareTo(minAllowed) < 0 || value.compareTo(maxAllowed) > 0) {
      if (validation) {
        throw new IllegalArgumentException(
            "OpenAPI " + keyword + " " + value.toPlainString() + " on " + location
                + " is out of range for " + (int64 ? "int64" : "int32")
                + " (disable validation or adjust the schema bound)");
      }
      return null;
    }

    return toExactLong(location, keyword, value, validation);
  }

  private static Long toExactLong(
      final String location,
      final String keyword,
      final BigDecimal value,
      final boolean validation) {
    try {
      return value.stripTrailingZeros().longValueExact();
    } catch (final ArithmeticException exception) {
      if (validation) {
        throw new IllegalArgumentException(
            "OpenAPI " + keyword + " " + value.toPlainString() + " on " + location
                + " cannot be represented losslessly by @Min/@Max (disable validation or use custom checks)",
            exception);
      }
      return null;
    }
  }

  private static Bound extractLowerBound(final Schema<?> schema) {
    final BigDecimal minVal = schema.getMinimum();
    final boolean minExclFlag = Boolean.TRUE.equals(schema.getExclusiveMinimum());
    final BigDecimal minExclVal = schema.getExclusiveMinimumValue();

    if (minVal != null && minExclVal != null) {
      return minExclVal.compareTo(minVal) >= 0
          ? new Bound(minExclVal, true)
          : new Bound(minVal, minExclFlag);
    }
    if (minExclVal != null) {
      return new Bound(minExclVal, true);
    }
    if (minVal != null) {
      return new Bound(minVal, minExclFlag);
    }
    return null;
  }

  private static Bound extractUpperBound(final Schema<?> schema) {
    final BigDecimal maxVal = schema.getMaximum();
    final boolean maxExclFlag = Boolean.TRUE.equals(schema.getExclusiveMaximum());
    final BigDecimal maxExclVal = schema.getExclusiveMaximumValue();

    if (maxVal != null && maxExclVal != null) {
      return maxExclVal.compareTo(maxVal) <= 0
          ? new Bound(maxExclVal, true)
          : new Bound(maxVal, maxExclFlag);
    }
    if (maxExclVal != null) {
      return new Bound(maxExclVal, true);
    }
    if (maxVal != null) {
      return new Bound(maxVal, maxExclFlag);
    }
    return null;
  }

  private static boolean isIntegerType(final Schema<?> schema, final TypeRef type) {
    return "integer".equals(SchemaTypeResolver.schemaType(schema))
        || TypeRef.INT.equals(type)
        || TypeRef.LONG.equals(type)
        || INTEGER_BOXED.equals(type)
        || LONG_BOXED.equals(type);
  }

  private static boolean isInt64(final Schema<?> schema, final TypeRef type) {
    return "int64".equals(schema.getFormat())
        || TypeRef.LONG.equals(type)
        || LONG_BOXED.equals(type);
  }

  private static IllegalArgumentException unrepresentableBound(
      final String location,
      final String keyword,
      final BigDecimal value,
      final boolean exclusive) {
    final String label = exclusive ? "exclusive " + keyword : keyword;
    return new IllegalArgumentException(
        "OpenAPI " + label + " " + value.toPlainString() + " on " + location
            + " cannot be represented losslessly by Iridium validation annotations "
            + "(set validation = false or enforce in controller logic)");
  }

  private static IllegalArgumentException unsupportedConstraint(final String location, final String constraint) {
    return new IllegalArgumentException(
        "OpenAPI constraint '" + constraint + "' on " + location
            + " is not enforced by generated Iridium validation annotations "
            + "(set validation = false or enforce in controller logic)");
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

  private record Bound(BigDecimal value, boolean exclusive) {
  }

  private record ResolvedBound(Long exactValue, boolean strictZero, boolean inclusiveZero) {
    private static final ResolvedBound NONE = new ResolvedBound(null, false, false);
  }

  private record NumericBounds(
      Long min,
      Long max,
      boolean positive,
      boolean negative,
      boolean positiveOrZero,
      boolean negativeOrZero) {
    private static final NumericBounds NONE = new NumericBounds(null, null, false, false, false, false);
  }
}
