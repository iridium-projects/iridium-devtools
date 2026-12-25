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

  static AnnotationUse build(
    final TypeRef type,
    final Consumer<AnnotationUseBuilder> configure
  ) {
    final AnnotationUseBuilder builder = new AnnotationUseBuilder(type);

    configure.accept(builder);
    return builder.build();
  }

  static AnnotationUse value(
    final TypeRef type,
    final Object value
  ) {
    return AnnotationHelper.build(type, builder -> builder.member("value", value));
  }

  static AnnotationUse.EnumValue enumValue(
    final TypeRef enumType,
    final String constantName
  ) {
    return new AnnotationUse.EnumValue(enumType, constantName);
  }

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
