package cc.asylum.iridium.reloading;

import java.nio.file.Path;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChangeClassifierTest {

  @Test
  void detectsGeneratedClassesFromAnnotation() {
    assertTrue(ChangeClassifier.isGeneratedClass(TestClassBytes.generated("com.example.gen.web.WebRegistrarGenerated")));
    assertTrue(ChangeClassifier.isGeneratedClass(TestClassBytes.generated("com.example.CustomName")));
    assertFalse(ChangeClassifier.isGeneratedClass(TestClassBytes.annotated("com.example.OldClass", "Ljava/lang/Deprecated;")));
    assertFalse(ChangeClassifier.isGeneratedClass(TestClassBytes.plain("com.example.gen.web.WebRegistrarGenerated")));
    assertFalse(ChangeClassifier.isGeneratedClass(TestClassBytes.plain("com.example.TaskValidator")));
    assertFalse(ChangeClassifier.isGeneratedClass(null));
    assertFalse(ChangeClassifier.isGeneratedClass(new byte[0]));
    assertFalse(ChangeClassifier.isGeneratedClass(new byte[] {1, 2, 3}));
  }

  @Test
  void classifiesServiceDescriptorsAndBuildMetadata() {
    final Path service = Path.of("META-INF/services/com.example.Spi");
    final Path windowsService = Path.of("sub\\META-INF\\services\\com.example.Spi");
    final Path beanGraph = Path.of("META-INF/iridium/bean-graph.json");
    final Path gradleMeta = Path.of("sub\\META-INF\\gradle\\incremental.annotation.processors");
    final Path resource = Path.of("application.yml");

    assertTrue(ChangeClassifier.isServiceDescriptor(service));
    assertTrue(ChangeClassifier.isServiceDescriptor(windowsService));
    assertFalse(ChangeClassifier.isServiceDescriptor(resource));

    assertTrue(ChangeClassifier.isBuildMetadata(beanGraph));
    assertTrue(ChangeClassifier.isBuildMetadata(gradleMeta));
    assertFalse(ChangeClassifier.isBuildMetadata(service));
    assertFalse(ChangeClassifier.isBuildMetadata(resource));

    assertTrue(ChangeClassifier.hasServiceDescriptor(Set.of(beanGraph, service)));
    assertFalse(ChangeClassifier.hasServiceDescriptor(Set.of(beanGraph, gradleMeta)));
  }

  @Test
  void requiresRestartOnlyForRuntimeResources() {
    assertFalse(ChangeClassifier.requiresRestart(Set.of()));
    assertFalse(ChangeClassifier.requiresRestart(Set.of(
        Path.of("META-INF/services/com.example.Spi"),
        Path.of("META-INF/iridium/bean-graph.json"),
        Path.of("META-INF/gradle/incremental.annotation.processors")
    )));
    assertTrue(ChangeClassifier.requiresRestart(Set.of(Path.of("templates/index.html"))));
    assertTrue(ChangeClassifier.requiresRestart(Set.of(
        Path.of("META-INF/services/com.example.Spi"),
        Path.of("static/app.js")
    )));
  }
}
