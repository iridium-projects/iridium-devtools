package io.iridium4j.openapi.generator.parse;

import io.iridium4j.forgery.model.PrimitiveRef;
import io.iridium4j.forgery.model.TypeRef;
import io.swagger.v3.oas.models.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Resolves OpenAPI {@link Schema} nodes into Forgery {@link TypeRef} types.
 */
final class SchemaTypeResolver {

  private static final TypeRef LOCAL_DATE = TypeRef.of(LocalDate.class);
  private static final TypeRef OFFSET_DATE_TIME = TypeRef.of(OffsetDateTime.class);
  private static final TypeRef UUID_TYPE = TypeRef.of(UUID.class);
  private static final TypeRef BIG_DECIMAL = TypeRef.of(BigDecimal.class);
  private static final TypeRef BYTE_ARRAY = TypeRef.BYTE.array();

  private final String modelPackage;

  /**
   * Creates a schema type resolver targeting the given generated model package.
   *
   * @param modelPackage Java package name used when resolving {@code $ref} schema references
   */
  SchemaTypeResolver(final String modelPackage) {
    this.modelPackage = modelPackage;
  }

  /**
   * Resolves an OpenAPI schema node to its corresponding Forgery {@link TypeRef}.
   *
   * @param schema             OpenAPI schema to resolve, or {@code null}
   * @param primitivePreferred whether primitive Java types should be preferred over boxed wrappers
   * @return resolved Java type reference, defaulting to {@link TypeRef#OBJECT} when unspecified
   */
  TypeRef resolve(final Schema<?> schema, final boolean primitivePreferred) {
    if (schema == null) {
      return TypeRef.OBJECT;
    }
    if (schema.get$ref() != null) {
      final String name = JavaIdentifiers.toPascalCase(JavaIdentifiers.refSimpleName(schema.get$ref()));
      return TypeRef.of(modelPackage + "." + name);
    }

    final String type = schemaType(schema);
    if (type == null) {
      return resolveUntyped(schema);
    }

    return switch (type) {
      case "string" -> resolveString(schema.getFormat());
      case "integer" -> resolveInteger(schema.getFormat(), primitivePreferred);
      case "number" -> resolveNumber(schema.getFormat(), primitivePreferred);
      case "boolean" -> primitivePreferred ? TypeRef.BOOLEAN : TypeRef.of(Boolean.class);
      case "array" -> resolveArray(schema);
      case "object" -> resolveObject(schema);
      default -> TypeRef.OBJECT;
    };
  }

  /**
   * Converts a primitive {@link TypeRef} to its boxed wrapper type, returning non-primitive types unchanged.
   *
   * @param type candidate type reference
   * @return boxed reference type, or {@code type} itself if it is not primitive
   */
  static TypeRef box(final TypeRef type) {
    if (!(type instanceof PrimitiveRef primitive)) {
      return type;
    }
    return switch (primitive.name()) {
      case "boolean" -> TypeRef.of(Boolean.class);
      case "byte" -> TypeRef.of(Byte.class);
      case "short" -> TypeRef.of(Short.class);
      case "int" -> TypeRef.of(Integer.class);
      case "long" -> TypeRef.of(Long.class);
      case "char" -> TypeRef.of(Character.class);
      case "float" -> TypeRef.of(Float.class);
      case "double" -> TypeRef.of(Double.class);
      default -> type;
    };
  }

  /**
   * Returns the effective non-null OpenAPI type name for a schema, supporting both OpenAPI 3.0 {@code type}
   * and OpenAPI 3.1 {@code types}.
   *
   * @param schema OpenAPI schema to inspect
   * @return primary non-{@code null} type token, or {@code null} if untyped
   */
  static String schemaType(final Schema<?> schema) {
    if (schema.getType() != null) {
      return schema.getType();
    }
    final Set<String> types = schema.getTypes();
    if (types == null || types.isEmpty()) {
      return null;
    }
    return types.stream()
        .filter(t -> !"null".equals(t))
        .findFirst()
        .orElse(null);
  }

  private TypeRef resolveUntyped(final Schema<?> schema) {
    if (schema.getItems() != null) {
      return resolveArray(schema);
    }
    if (schema.getAdditionalProperties() instanceof Schema<?>) {
      return resolveObject(schema);
    }
    return TypeRef.OBJECT;
  }

  private static TypeRef resolveString(final String format) {
    if (format == null) {
      return TypeRef.STRING;
    }
    return switch (format) {
      case "date" -> LOCAL_DATE;
      case "date-time" -> OFFSET_DATE_TIME;
      case "uuid" -> UUID_TYPE;
      case "byte", "binary" -> BYTE_ARRAY;
      default -> TypeRef.STRING;
    };
  }

  private static TypeRef resolveInteger(final String format, final boolean primitivePreferred) {
    if ("int64".equals(format)) {
      return primitivePreferred ? TypeRef.LONG : TypeRef.of(Long.class);
    }
    return primitivePreferred ? TypeRef.INT : TypeRef.of(Integer.class);
  }

  private static TypeRef resolveNumber(final String format, final boolean primitivePreferred) {
    if ("float".equals(format)) {
      return primitivePreferred ? TypeRef.FLOAT : TypeRef.of(Float.class);
    }
    if ("double".equals(format)) {
      return primitivePreferred ? TypeRef.DOUBLE : TypeRef.of(Double.class);
    }
    return BIG_DECIMAL;
  }

  private TypeRef resolveArray(final Schema<?> schema) {
    final TypeRef element = box(resolve(schema.getItems(), false));
    final Class<?> collectionType = Boolean.TRUE.equals(schema.getUniqueItems()) ? Set.class : List.class;
    return TypeRef.parameterized(collectionType, element);
  }

  private TypeRef resolveObject(final Schema<?> schema) {
    if (schema.getAdditionalProperties() instanceof Schema<?> valueSchema) {
      return TypeRef.parameterized(Map.class, TypeRef.STRING, box(resolve(valueSchema, false)));
    }
    return TypeRef.parameterized(Map.class, TypeRef.STRING, TypeRef.OBJECT);
  }
}
