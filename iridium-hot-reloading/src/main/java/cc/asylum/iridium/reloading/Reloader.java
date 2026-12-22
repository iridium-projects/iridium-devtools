package cc.asylum.iridium.reloading;

import java.io.IOException;
import java.lang.instrument.ClassDefinition;
import java.lang.instrument.Instrumentation;
import java.lang.instrument.UnmodifiableClassException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import cc.asylum.iridium.Iridium;
import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.core.util.Strings;
import lombok.extern.slf4j.Slf4j;

/**
 * Redefines loaded classes from their compiled bytecode in batches using the
 * instrumentation API and rebinds framework wiring when generated classes or
 * service descriptors change.
 */
@Slf4j
public final class Reloader {

  /**
   * Outcome of a reload batch.
   */
  public enum Outcome {
    NO_OP,
    RELOADED,
    RESTART_REQUIRED,
    FAILED
  }

  private static final Set<String> CONFIG_FILES = Set.of(
      "application.yml",
      "application.yaml",
      "application.properties"
  );

  private final Instrumentation instrumentation;
  private final Runnable onRestartRequired;
  private final Runnable rebindAction;

  public Reloader(final Instrumentation instrumentation) {
    this(instrumentation, () -> {}, Reloader::reloadApplication);
  }

  public Reloader(final Instrumentation instrumentation, final Runnable onRestartRequired) {
    this(instrumentation, onRestartRequired, Reloader::reloadApplication);
  }

  Reloader(
      final Instrumentation instrumentation,
      final Runnable onRestartRequired,
      final Runnable rebindAction
  ) {
    this.instrumentation = instrumentation;
    this.onRestartRequired = onRestartRequired;
    this.rebindAction = rebindAction;
  }

  /**
   * Reloads a single class from its class file.
   *
   * @param classFile the compiled class file to read
   * @param binaryName the binary name of the class to redefine
   * @return the outcome of the reload attempt
   */
  public Outcome reload(final Path classFile, final String binaryName) {
    return this.reloadBatch(Map.of(binaryName, classFile), Set.of());
  }

  /**
   * Reloads a batch of changed classes and resources atomically.
   *
   * @param changedClasses map of binary class name to compiled class file
   * @param changedResources set of changed resource paths (relative to resource root)
   * @return the outcome of the reload batch
   */
  public Outcome reloadBatch(
      final Map<String, Path> changedClasses,
      final Set<Path> changedResources
  ) {
    if (hasConfigChange(changedResources)) {
      log.info("configuration resource changed; restart required");
      this.onRestartRequired.run();
      return Outcome.RESTART_REQUIRED;
    }

    final List<ClassDefinition> definitions = new ArrayList<>();
    boolean needsRebind = hasServiceDescriptorChange(changedResources);

    for (final var entry : changedClasses.entrySet()) {
      final var binaryName = entry.getKey();
      final var classFile = entry.getValue();

      if (!Files.isRegularFile(classFile)) {
        continue;
      }

      final Class<?> clazz;
      try {
        clazz = Class.forName(binaryName);
      } catch (final ClassNotFoundException ignored) {
        continue;
      }

      final byte[] bytes;
      try {
        bytes = Files.readAllBytes(classFile);
      } catch (final IOException exception) {
        log.error("failed to read {}", classFile.getFileName(), exception);
        return Outcome.FAILED;
      }

      definitions.add(new ClassDefinition(clazz, bytes));

      if (generated(binaryName)) {
        needsRebind = true;
      }
    }

    if (definitions.isEmpty() && !needsRebind) {
      return Outcome.NO_OP;
    }

    if (!definitions.isEmpty() && !this.redefineBatch(definitions)) {
      return Outcome.RESTART_REQUIRED;
    }

    if (needsRebind) {
      this.rebind();
    }

    return Outcome.RELOADED;
  }

  private boolean redefineBatch(final List<ClassDefinition> definitions) {
    try {
      this.instrumentation.redefineClasses(definitions.toArray(ClassDefinition[]::new));
      if (definitions.size() == 1) {
        log.info("reloaded class {}", definitions.getFirst().getDefinitionClass().getName());
      } else {
        log.info("reloaded {} classes", definitions.size());
      }
      return true;
    } catch (final UnsupportedOperationException | UnmodifiableClassException exception) {
      log.warn("cannot hot-redefine {} class(es): {}", definitions.size(), exception.getMessage());
      this.onRestartRequired.run();
      return false;
    } catch (final ClassNotFoundException exception) {
      log.error("class missing during batch redefinition", exception);
      return false;
    }
  }

  private static void reloadApplication() {
    BeanPool.instance().find(Iridium.class).orElseGet(Iridium::new).reload();
  }

  private void rebind() {
    this.rebindAction.run();
    log.info("rebound generated wiring");
  }

  static boolean generated(final String binaryName) {
    final var simpleName = Strings.simpleName(binaryName);

    return simpleName.endsWith("RegistrarGenerated") || simpleName.endsWith("Validator");
  }

  static boolean hasConfigChange(final Set<Path> resources) {
    return resources.stream().anyMatch(path -> {
      final var fileName = path.getFileName();
      return fileName != null && CONFIG_FILES.contains(fileName.toString());
    });
  }

  static boolean hasServiceDescriptorChange(final Set<Path> resources) {
    return resources.stream().anyMatch(path -> {
      final var normalized = path.toString().replace('\\', '/');
      return normalized.startsWith("META-INF/services/") || normalized.contains("/META-INF/services/");
    });
  }
}
