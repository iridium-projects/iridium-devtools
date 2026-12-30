package io.iridium4j.validator;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.bean.BeanRegistrar;
import io.iridium4j.core.component.DefaultBean;
import io.iridium4j.graph.metadata.BeanDependencyDescriptor;
import io.iridium4j.graph.metadata.BeanDescriptor;
import io.iridium4j.graph.metadata.ModuleBeanMetadata;
import io.iridium4j.graph.metadata.ModuleBeanSource;
import io.iridium4j.graph.metadata.ReadyHookDescriptor;
import io.iridium4j.graph.model.BeanLookupKind;
import io.iridium4j.validator.bean.BeanCaseProvider;
import io.iridium4j.validator.bean.BeanDescriptorBuilder;
import io.iridium4j.validator.bean.CircularDependencyHandler;
import io.iridium4j.validator.bean.DuplicateBeanHandler;
import io.iridium4j.validator.bean.ReadyHookDependencyHandler;
import io.iridium4j.validator.bean.UnresolvedBeanHandler;
import io.iridium4j.validator.model.Severity;
import io.iridium4j.validator.model.ValidationIssue;
import io.iridium4j.validator.rule.ValidationCase;
import io.iridium4j.validator.rule.ValidationCollector;
import io.iridium4j.validator.rule.ValidationHandler;
import io.iridium4j.validator.scan.AppClassLoader;
import io.iridium4j.validator.scan.ApplicationScanner;
import io.iridium4j.validator.scan.ValidationContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BeanValidatorTest {

  interface Api {
  }

  static final class Impl implements Api {
  }

  static final class Consumer {
    Consumer(final Api api) {
    }
  }

  static final class SyntheticEventBus {
  }

  public static final class SyntheticBusRegistrarA implements BeanRegistrar {
    @Override
    public void register(final BeanPool pool) {
      pool.registerIfAbsent("eventBus", SyntheticEventBus.class, SyntheticEventBus::new);
    }
  }

  public static final class SyntheticBusRegistrarB implements BeanRegistrar {
    @Override
    public void register(final BeanPool pool) {
      pool.registerIfAbsent("eventBus", SyntheticEventBus.class, SyntheticEventBus::new);
    }
  }

  public static final class AppCollisionRegistrar implements BeanRegistrar {
    @Override
    public void register(final BeanPool pool) {
      pool.register("tokenCheck", Impl.class, Impl::new);
      pool.register("router", Impl.class, Impl::new);
    }
  }

  public static final class LibCollisionRegistrar implements BeanRegistrar {
    @Override
    public void register(final BeanPool pool) {
      pool.register("tokenCheck", Consumer.class, () -> new Consumer(new Impl()));
      pool.register("router", SyntheticEventBus.class, SyntheticEventBus::new);
    }
  }

  @DefaultBean
  static final class DefaultImpl implements Api {
  }

  public static final class DefaultImplRegistrar implements BeanRegistrar {
    @Override
    public void register(final BeanPool pool) {
      pool.registerDefault("defaultImpl", DefaultImpl.class, DefaultImpl::new);
      pool.registerDefault("overrideMe", DefaultImpl.class, DefaultImpl::new);
    }
  }

  public static final class CustomImplRegistrar implements BeanRegistrar {
    @Override
    public void register(final BeanPool pool) {
      pool.register("overrideMe", Impl.class, Impl::new);
      pool.register("consumer", Consumer.class, () -> new Consumer(new Impl()));
    }
  }

  private final ApplicationScanner scanner = new ApplicationScanner();
  private final BeanCaseProvider provider = new BeanCaseProvider(new BeanDescriptorBuilder());
  private final List<ValidationHandler> handlers = List.of(
      new UnresolvedBeanHandler(),
      new ReadyHookDependencyHandler(),
      new CircularDependencyHandler(),
      new DuplicateBeanHandler());

  @Test
  void acceptsGraphResolvedFromLiveBeanPoolDefinitions() {
    final BeanPool pool = BeanPool.create();
    pool.register("impl", Impl.class, Impl::new);
    pool.register("consumer", Consumer.class, () -> {
      throw new AssertionError("Should not instantiate");
    });

    final var ctx = new ValidationContext("demo", BeanValidatorTest.class.getClassLoader(), pool, List.of(), List.of(), options());
    final var collector = run(ctx);
    assertTrue(collector.issues().isEmpty(), () -> "Unexpected issues: " + collector.issues());
  }

  @Test
  void reportsMissingAmbiguousReadyHookAndCyclicDependencies() {
    final var source = new ModuleBeanSource(
        new ModuleBeanMetadata("app.BeanRegistrarGenerated", List.of(
            new BeanDescriptor("alpha", "app.Alpha", "component", List.of("app.Api"), List.of(
                new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "app.Beta"))),
            new BeanDescriptor("beta", "app.Beta", "component", List.of("app.Api"), List.of(
                new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "app.Alpha"))),
            new BeanDescriptor("consumer", "app.Consumer", "component", List.of(), List.of(
                new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "app.Api"),
                new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "app.Missing")))),
            List.of(new ReadyHookDescriptor(List.of(
                new BeanDependencyDescriptor(BeanLookupKind.SINGLE, "app.MissingHook"))))),
        "app");
    final var ctx = new ValidationContext("broken", BeanValidatorTest.class.getClassLoader(), BeanPool.create(), List.of(source), List.of(), options());

    final var collector = run(ctx);
    assertTrue(collector.issues().stream().anyMatch(i -> i.code() == ValidationIssue.Code.BEAN_MISSING_DEPENDENCY && i.location().equals("consumer")));
    assertTrue(collector.issues().stream().anyMatch(i -> i.code() == ValidationIssue.Code.BEAN_MISSING_DEPENDENCY && i.location().equals("app.BeanRegistrarGenerated")));
    assertTrue(collector.issues().stream().anyMatch(i -> i.code() == ValidationIssue.Code.BEAN_AMBIGUOUS_DEPENDENCY));
    assertTrue(collector.issues().stream().anyMatch(i -> i.code() == ValidationIssue.Code.BEAN_CIRCULAR_DEPENDENCY));
  }

  @Test
  void reportsCrossModuleBeanNameCollisionAcrossBeanGraphAndBeanPoolRegistrars(@TempDir final Path tempDir) throws IOException {
    final Path dirA = tempDir.resolve("app");
    final Path dirB = tempDir.resolve("lib");
    writeServiceFile(dirA, "io.iridium4j.core.bean.BeanRegistrar", AppCollisionRegistrar.class.getName());
    writeServiceFile(dirB, "io.iridium4j.core.bean.BeanRegistrar", LibCollisionRegistrar.class.getName());

    final var appGraphSource = new ModuleBeanSource(
        new ModuleBeanMetadata(
            AppCollisionRegistrar.class.getName(),
            List.of(
                new BeanDescriptor("tokenCheck", Impl.class.getName(), "factory", List.of(), List.of()),
                new BeanDescriptor("router", Impl.class.getName(), "component", List.of(), List.of()),
                new BeanDescriptor("environment", "app.FakeEnvironment", "component", List.of(), List.of())),
            List.of()),
        "app-classes");

    try (URLClassLoader loader = new URLClassLoader(
        new URL[]{dirA.toUri().toURL(), dirB.toUri().toURL()},
        BeanValidatorTest.class.getClassLoader())) {
      final BeanPool inspected = BeanPool.inspect(loader);
      final var ctx = new ValidationContext("collision", loader, inspected, List.of(appGraphSource), List.of(), options());
      final var collector = run(ctx);

      assertTrue(collector.issues().stream().anyMatch(i ->
          i.severity() == Severity.ERROR
              && i.code() == ValidationIssue.Code.BEAN_DUPLICATE_NAME
              && i.location().equals("tokenCheck")));
      assertTrue(collector.issues().stream().anyMatch(i ->
          i.severity() == Severity.ERROR
              && i.code() == ValidationIssue.Code.BEAN_DUPLICATE_NAME
              && i.location().equals("router")));
      assertTrue(collector.issues().stream().anyMatch(i ->
          i.severity() == Severity.ERROR
              && i.code() == ValidationIssue.Code.BEAN_DUPLICATE_NAME
              && i.location().equals("environment")));
    }
  }

  @Test
  void allowsMultiModuleSyntheticEventBusWithoutFalseCollision(@TempDir final Path tempDir) throws IOException {
    final Path dirA = tempDir.resolve("mod-a");
    final Path dirB = tempDir.resolve("mod-b");
    writeServiceFile(dirA, "io.iridium4j.core.bean.BeanRegistrar", SyntheticBusRegistrarA.class.getName());
    writeServiceFile(dirB, "io.iridium4j.core.bean.BeanRegistrar", SyntheticBusRegistrarB.class.getName());

    try (URLClassLoader loader = new URLClassLoader(
        new URL[]{dirA.toUri().toURL(), dirB.toUri().toURL()},
        BeanValidatorTest.class.getClassLoader())) {
      final BeanPool inspected = BeanPool.inspect(loader);
      final var ctx = new ValidationContext("synthetic-ok", loader, inspected, List.of(), List.of(), options());
      final var collector = run(ctx);

      assertFalse(collector.issues().stream().anyMatch(i -> i.code() == ValidationIssue.Code.BEAN_DUPLICATE_NAME),
          () -> "Unexpected duplicate bean issues: " + collector.issues());
    }
  }

  @Test
  void shadowsDefaultBeanWithoutAmbiguityOrDuplicateErrors(@TempDir final Path tempDir) throws IOException {
    final Path dirA = tempDir.resolve("mod-default");
    final Path dirB = tempDir.resolve("mod-custom");
    writeServiceFile(dirA, "io.iridium4j.core.bean.BeanRegistrar", DefaultImplRegistrar.class.getName());
    writeServiceFile(dirB, "io.iridium4j.core.bean.BeanRegistrar", CustomImplRegistrar.class.getName());

    try (URLClassLoader loader = new URLClassLoader(
        new URL[]{dirA.toUri().toURL(), dirB.toUri().toURL()},
        BeanValidatorTest.class.getClassLoader())) {
      final BeanPool inspected = BeanPool.inspect(loader);
      final var ctx = new ValidationContext("default-shadow-ok", loader, inspected, List.of(), List.of(), options());
      final var collector = run(ctx);

      assertTrue(collector.issues().isEmpty(), () -> "Unexpected issues for @DefaultBean override: " + collector.issues());
    }
  }

  @Test
  void reportsDuplicateRegistrarClassAcrossMultipleClasspathLocations(@TempDir final Path tempDir) throws IOException {
    final Path modA = tempDir.resolve("mod-a");
    final Path modB = tempDir.resolve("mod-b");
    final String registrarFqcn = "com.acme.gen.BeanRegistrarGenerated";
    compileRegistrar(modA, registrarFqcn);
    compileRegistrar(modB, registrarFqcn);
    writeServiceFile(modA, "io.iridium4j.core.bean.BeanRegistrar", registrarFqcn);
    writeServiceFile(modB, "io.iridium4j.core.bean.BeanRegistrar", registrarFqcn);

    final URL[] urls = new URL[]{modA.toUri().toURL(), modB.toUri().toURL()};
    try (AppClassLoader appLoader = new AppClassLoader(urls, BeanValidatorTest.class.getClassLoader())) {
      final ValidationContext ctx = scanner.scan("dup-registrar", appLoader, options());
      final var collector = run(ctx);

      assertTrue(collector.issues().stream().anyMatch(i ->
          i.severity() == Severity.ERROR
              && i.code() == ValidationIssue.Code.BEAN_DUPLICATE_REGISTRAR
              && i.location().equals(registrarFqcn)),
          () -> "Expected BEAN_DUPLICATE_REGISTRAR for " + registrarFqcn + ", got: " + collector.issues());
    }
  }

  private static void writeServiceFile(final Path root, final String serviceContract, final String providerFqcn) throws IOException {
    final Path serviceFile = root.resolve("META-INF/services").resolve(serviceContract);
    Files.createDirectories(serviceFile.getParent());
    Files.writeString(serviceFile, providerFqcn + "\n", StandardCharsets.UTF_8);
  }

  private static void compileRegistrar(final Path outputDir, final String fqcn) throws IOException {
    final int lastDot = fqcn.lastIndexOf('.');
    final String pkg = fqcn.substring(0, lastDot);
    final String simpleName = fqcn.substring(lastDot + 1);
    final Path srcRoot = outputDir.resolve("src");
    final Path javaFile = srcRoot.resolve(pkg.replace('.', '/')).resolve(simpleName + ".java");
    Files.createDirectories(javaFile.getParent());
    Files.createDirectories(outputDir);
    Files.writeString(javaFile, """
        package %s;
        import io.iridium4j.core.bean.BeanPool;
        import io.iridium4j.core.bean.BeanRegistrar;
        public final class %s implements BeanRegistrar {
          @Override
          public void register(final BeanPool pool) {
          }
        }
        """.formatted(pkg, simpleName), StandardCharsets.UTF_8);

    final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    final int rc = compiler.run(
        null,
        null,
        null,
        "-proc:none",
        "-classpath", System.getProperty("java.class.path"),
        "-d", outputDir.toString(),
        javaFile.toString());
    assertEquals(0, rc, "Failed to compile test BeanRegistrar");
  }

  private ValidationCollector run(final ValidationContext ctx) {
    final ValidationCase validationCase = provider.create(ctx);
    final ValidationCollector collector = new ValidationCollector(validationCase.baseCheckedCount());
    for (final ValidationHandler handler : handlers) {
      if (handler.supports(validationCase)) {
        handler.handle(validationCase, collector);
      }
    }
    return collector;
  }

  private static ValidationOptions options() {
    return new ValidationOptions(List.of(), Map.of(), Set.of(), Set.of(), false, true, true, true, true, false, null);
  }
}
