package io.iridium4j.openapi.generator.emit;

import io.iridium4j.forgery.Forgery;
import io.iridium4j.forgery.SourceFile;
import io.iridium4j.forgery.member.RecordComponentBuilder;
import io.iridium4j.forgery.model.AnnotationUse;
import io.iridium4j.forgery.type.RecordBuilder;
import io.iridium4j.openapi.generator.config.GeneratorConfig;
import io.iridium4j.openapi.generator.model.EnumModel;
import io.iridium4j.openapi.generator.model.FieldConstraints;
import io.iridium4j.openapi.generator.model.ModelField;
import io.iridium4j.openapi.generator.model.ModelType;
import io.iridium4j.openapi.generator.model.RecordModel;
import io.iridium4j.openapi.generator.parse.JavaIdentifiers;

import java.util.List;

/**
 * Emits Java records and enums for OpenAPI schema definitions.
 */
final class ModelEmitter {

  private static final String FORMAT_JSON = "JSON";
  private static final String FORMAT_XML = "XML";

  private ModelEmitter() {
  }

  /**
   * Emits a Forgery {@link SourceFile} defining a Java {@code record} or {@code enum} for the given model.
   *
   * @param model  extracted record or enum model to emit
   * @param config generator configuration supplying package and validation settings
   * @return generated Java source file for the model type
   */
  static SourceFile emit(final ModelType model, final GeneratorConfig config) {
    return switch (model) {
      case final RecordModel record -> emitRecord(record, config);
      case final EnumModel enumModel -> emitEnum(enumModel, config);
    };
  }

  private static SourceFile emitRecord(final RecordModel model, final GeneratorConfig config) {
    return Forgery.file(config.modelPackage(), file -> file.record_(model.name(), record -> {
      record.public_();
      if (model.description() != null && !model.description().isBlank()) {
        record.javadoc(model.description());
      }

      record.annotation(AnnotationHelper.generated());
      record.annotation(serializableAnnotation(model.supportsXml()));
      addFields(record, model.fields(), model.supportsXml(), config.validation());
    }));
  }

  private static SourceFile emitEnum(final EnumModel model, final GeneratorConfig config) {
    return Forgery.file(config.modelPackage(), file -> file.enum_(model.name(), enumBuilder -> {
      enumBuilder.public_();
      if (model.description() != null && !model.description().isBlank()) {
        enumBuilder.javadoc(model.description());
      }

      enumBuilder.annotation(AnnotationHelper.generated());
      for (final String value : model.values()) {
        enumBuilder.constant(JavaIdentifiers.toEnumConstant(value));
      }
    }));
  }

  private static void addFields(
    final RecordBuilder record,
    final List<ModelField> fields,
    final boolean supportsXml,
    final boolean validation) {
    for (final ModelField field : fields) {
      record.component(field.type(), field.javaName(), component -> configureField(component, field, supportsXml, validation));
    }
  }

  private static void configureField(
    final RecordComponentBuilder component,
    final ModelField field,
    final boolean supportsXml,
    final boolean validation) {
    if (field.description() != null && !field.description().isBlank()) {
      component.javadoc(field.description());
    }

    if (!field.name().equals(field.javaName())) {
      component.annotation(AnnotationHelper.value(IridiumTypes.AVAJE_JSON_PROPERTY, field.name()));
      if (supportsXml) {
        component.annotation(AnnotationHelper.value(IridiumTypes.JACKSON_JSON_PROPERTY, field.name()));
      }
    }

    if (validation) {
      applyValidationAnnotations(component, field.constraints());
    }
  }

  private static AnnotationUse serializableAnnotation(final boolean supportsXml) {
    if (!supportsXml) {
      return AnnotationUse.of(IridiumTypes.SERIALIZABLE);
    }

    final List<AnnotationUse.EnumValue> formats = List.of(
      AnnotationHelper.enumValue(IridiumTypes.SERIALIZABLE_FORMAT, FORMAT_JSON),
      AnnotationHelper.enumValue(IridiumTypes.SERIALIZABLE_FORMAT, FORMAT_XML)
    );

    return AnnotationHelper.value(IridiumTypes.SERIALIZABLE, formats);
  }

  private static void applyValidationAnnotations(
    final RecordComponentBuilder component,
    final FieldConstraints constraints) {
    if (constraints.escapeHtml()) {
      component.annotation(IridiumTypes.ESCAPE_HTML);
    }

    if (constraints.notBlank()) {
      component.annotation(IridiumTypes.NOT_BLANK);
    } else if (constraints.notNull()) {
      component.annotation(IridiumTypes.NOT_NULL);
    }

    if (constraints.hasSize()) {
      component.annotation(sizeAnnotation(constraints));
    }

    if (constraints.positive()) {
      component.annotation(IridiumTypes.POSITIVE);
    } else if (constraints.positiveOrZero()) {
      component.annotation(IridiumTypes.POSITIVE_OR_ZERO);
    } else if (constraints.min() != null) {
      component.annotation(AnnotationHelper.value(IridiumTypes.MIN, constraints.min()));
    }

    if (constraints.negative()) {
      component.annotation(IridiumTypes.NEGATIVE);
    } else if (constraints.negativeOrZero()) {
      component.annotation(IridiumTypes.NEGATIVE_OR_ZERO);
    } else if (constraints.max() != null) {
      component.annotation(AnnotationHelper.value(IridiumTypes.MAX, constraints.max()));
    }

    if (constraints.email()) {
      component.annotation(IridiumTypes.EMAIL);
    }

    if (constraints.pattern() != null && !constraints.pattern().isBlank()) {
      component.annotation(AnnotationHelper.build(IridiumTypes.PATTERN, builder -> {
        builder.member("regexp", constraints.pattern());
      }));
    }
  }

  private static AnnotationUse sizeAnnotation(final FieldConstraints constraints) {
    return AnnotationHelper.build(IridiumTypes.SIZE, builder -> {
      if (constraints.minSize() != null) {
        builder.member("min", constraints.minSize());
      }

      if (constraints.maxSize() != null) {
        builder.member("max", constraints.maxSize());
      }
    });
  }
}
