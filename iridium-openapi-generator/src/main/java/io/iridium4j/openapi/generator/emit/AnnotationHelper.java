package io.iridium4j.openapi.generator.emit;

import io.iridium4j.forgery.model.AnnotationUse;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.forgery.type.AnnotationUseBuilder;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/**
 * Convenience helpers for building Forgery {@link AnnotationUse} nodes cleanly.
 */
final class AnnotationHelper {

  private static final String GENERATED_AUTHOR = "iridium-openapi-generator";

  private AnnotationHelper() {
  }

  /**
   * Builds an {@code @Generated} annotation stamped with this generator's author name and current UTC timestamp.
   *
   * @return configured {@code @Generated} annotation use
   */
  static AnnotationUse generated() {
    return AnnotationHelper.build(
      IridiumTypes.GENERATED,
      builder -> {
        final var timestamp = Instant.now();

        builder.member("author", GENERATED_AUTHOR);
        builder.member("date", timestamp.toString());
      }
    );
  }

  /**
   * Creates an {@link AnnotationUse} of the given type and applies the provided builder configurator.
   *
   * @param type      annotation type reference
   * @param configure callback that populates annotation members on the builder
   * @return built annotation use
   */
  static AnnotationUse build(
    final TypeRef type,
    final Consumer<AnnotationUseBuilder> configure
  ) {
    final AnnotationUseBuilder builder = new AnnotationUseBuilder(type);

    configure.accept(builder);
    return builder.build();
  }

  /**
   * Creates a single-member {@link AnnotationUse} whose {@code value} attribute is set to the given value.
   *
   * @param type  annotation type reference
   * @param value value assigned to the annotation's {@code value} member
   * @return built annotation use
   */
  static AnnotationUse value(
    final TypeRef type,
    final Object value
  ) {
    return AnnotationHelper.build(type, builder -> builder.member("value", value));
  }

  /**
   * Creates an annotation enum-constant value reference.
   *
   * @param enumType     enum type reference
   * @param constantName name of the enum constant
   * @return enum value wrapper for use in annotation members
   */
  static AnnotationUse.EnumValue enumValue(
    final TypeRef enumType,
    final String constantName
  ) {
    return new AnnotationUse.EnumValue(enumType, constantName);
  }

  /**
   * Adds a string member to the annotation builder only when {@code value} is non-null and non-blank.
   *
   * @param builder target annotation builder
   * @param member  annotation member name
   * @param value   candidate string value, or {@code null}/blank to skip
   */
  static void putIfNotBlank(
    final AnnotationUseBuilder builder,
    final String member,
    final String value
  ) {
    if (value != null && !value.isBlank()) {
      builder.member(member, value);
    }
  }
}
