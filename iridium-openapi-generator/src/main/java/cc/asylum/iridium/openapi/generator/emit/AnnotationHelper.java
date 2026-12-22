package cc.asylum.iridium.openapi.generator.emit;

import cc.asylum.forgery.model.AnnotationUse;
import cc.asylum.forgery.model.TypeRef;
import cc.asylum.forgery.type.AnnotationUseBuilder;

import java.util.List;
import java.util.function.Consumer;

/**
 * Convenience helpers for building Forgery {@link AnnotationUse} nodes cleanly.
 */
final class AnnotationHelper {

  private AnnotationHelper() {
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
