package cc.asylum.iridium.reloading;

import java.lang.classfile.Annotation;
import java.lang.classfile.ClassFile;
import java.lang.classfile.attribute.RuntimeVisibleAnnotationsAttribute;
import java.lang.constant.ClassDesc;

final class TestClassBytes {

  static final String GENERATED_DESCRIPTOR = "Lcc/asylum/iridium/codegen/Generated;";

  private TestClassBytes() {
  }

  static byte[] plain(final String binaryName) {
    return ClassFile.of().build(ClassDesc.of(binaryName), builder -> {});
  }

  static byte[] generated(final String binaryName) {
    return annotated(binaryName, GENERATED_DESCRIPTOR);
  }

  static byte[] annotated(final String binaryName, final String annotationDescriptor) {
    return ClassFile.of().build(
        ClassDesc.of(binaryName),
        builder -> builder.with(RuntimeVisibleAnnotationsAttribute.of(
            Annotation.of(ClassDesc.ofDescriptor(annotationDescriptor))
        ))
    );
  }
}
