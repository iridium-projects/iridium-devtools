package cc.asylum.iridium.reloading;

import java.io.IOException;
import java.lang.instrument.ClassDefinition;
import java.lang.instrument.Instrumentation;
import java.lang.instrument.UnmodifiableClassException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
    DEFERRED,
    RESTART_REQUIRED,
    FAILED
  }

  private static final Set<String> CONFIG_FILES = Set.of(
      "application.yml",
      "application.yaml",
      "application.properties"
  );

  private final Instrumentation instrumentation;
  private final List<Path> watchRoots;
  private final ClassLoader classLoader;
  private final Runnable onRestartRequired;
  private final Runnable rebindAction;

  public Reloader(final Instrumentation instrumentation) {
    this(instrumentation, List.of(), defaultClassLoader(), () -> {}, Reloader::reloadApplication);
  }

  public Reloader(final Instrumentation instrumentation, final Runnable onRestartRequired) {
    this(instrumentation, List.of(), defaultClassLoader(), onRestartRequired, Reloader::reloadApplication);
  }

  public Reloader(
      final Instrumentation instrumentation,
      final List<Path> watchRoots,
      final Runnable onRestartRequired
  ) {
    this(instrumentation, watchRoots, defaultClassLoader(), onRestartRequired, Reloader::reloadApplication);
  }

  Reloader(
      final Instrumentation instrumentation,
      final Runnable onRestartRequired,
      final Runnable rebindAction
  ) {
    this(instrumentation, List.of(), defaultClassLoader(), onRestartRequired, rebindAction);
  }

  Reloader(
      final Instrumentation instrumentation,
      final List<Path> watchRoots,
      final ClassLoader classLoader,
      final Runnable onRestartRequired,
      final Runnable rebindAction
  ) {
    this.instrumentation = instrumentation;
    this.watchRoots = List.copyOf(watchRoots);
    this.classLoader = classLoader;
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

    final Optional<String> serviceIssue = BuildReadiness.checkServices(this.watchRoots, this.classLoader);
    if (serviceIssue.isPresent()) {
      log.debug("deferring hot reload: {}", serviceIssue.get());
      return Outcome.DEFERRED;
    }

    final List<ClassDefinition> definitions = new ArrayList<>();
    final Map<String, Class<?>> loadedClasses = this.indexLoadedClasses();
    boolean needsRebind = hasServiceDescriptorChange(changedResources);

    for (final var entry : changedClasses.entrySet()) {
      final var binaryName = entry.getKey();
      final var classFile = entry.getValue();

      if (generated(binaryName)) {
        needsRebind = true;
      }

      if (!Files.isRegularFile(classFile)) {
        continue;
      }

      final byte[] bytes;
      try {
        bytes = Files.readAllBytes(classFile);
      } catch (final IOException exception) {
        log.debug("deferring hot reload: failed to read {}", classFile.getFileName(), exception);
        return Outcome.DEFERRED;
      }

      if (!BuildReadiness.isValidClassBytes(bytes)) {
        log.debug("deferring hot reload: incomplete class file {}", classFile.getFileName());
        return Outcome.DEFERRED;
      }

      final Class<?> clazz = loadedClasses.get(binaryName);
      if (clazz != null) {
        definitions.add(new ClassDefinition(clazz, bytes));
      }
    }

    if (definitions.isEmpty() && !needsRebind) {
      return Outcome.NO_OP;
    }

    if (!definitions.isEmpty()) {
      final Outcome redefineOutcome = this.redefineBatch(definitions);
      if (redefineOutcome != Outcome.RELOADED) {
        return redefineOutcome;
      }
    }

    if (needsRebind) {
      this.rebind();
    }

    return Outcome.RELOADED;
  }

  private Map<String, Class<?>> indexLoadedClasses() {
    final Class<?>[] loaded = this.instrumentation.getAllLoadedClasses();
    if (loaded == null || loaded.length == 0) {
      return Map.of();
    }

    final Map<String, Class<?>> index = new HashMap<>(loaded.length);
    for (final Class<?> clazz : loaded) {
      if (clazz == null || clazz.isArray() || clazz.isPrimitive()) {
        continue;
      }

      final String name = clazz.getName();
      final Class<?> existing = index.get(name);
      if (existing == null || (this.classLoader != null && clazz.getClassLoader() == this.classLoader)) {
        index.put(name, clazz);
      }
    }

    return index;
  }

  private Outcome redefineBatch(final List<ClassDefinition> definitions) {
    try {
      this.instrumentation.redefineClasses(definitions.toArray(ClassDefinition[]::new));
      if (definitions.size() == 1) {
        log.info("reloaded class {}", definitions.getFirst().getDefinitionClass().getName());
      } else {
        log.info("reloaded {} classes", definitions.size());
      }
      return Outcome.RELOADED;
    } catch (final UnsupportedOperationException | UnmodifiableClassException exception) {
      log.warn("cannot hot-redefine {} class(es): {}", definitions.size(), exception.getMessage());
      this.onRestartRequired.run();
      return Outcome.RESTART_REQUIRED;
    } catch (final ClassFormatError | ClassNotFoundException exception) {
      log.debug("deferring hot reload after transient redefinition error: {}", exception.getMessage());
      return Outcome.DEFERRED;
    }
  }

  private static ClassLoader defaultClassLoader() {
    final ClassLoader context = Thread.currentThread().getContextClassLoader();
    return context != null ? context : ClassLoader.getSystemClassLoader();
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

    return simpleName.endsWith("RegistrarGenerated")
        || simpleName.contains("RegistrarGenerated$")
        || simpleName.endsWith("Validator");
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
