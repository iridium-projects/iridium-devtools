package cc.asylum.iridium.validator;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.graph.metadata.BeanDependencyDescriptor;
import cc.asylum.iridium.graph.metadata.BeanDescriptor;
import cc.asylum.iridium.graph.metadata.ModuleBeanMetadata;
import cc.asylum.iridium.graph.metadata.ModuleBeanSource;
import cc.asylum.iridium.graph.metadata.ReadyHookDescriptor;
import cc.asylum.iridium.graph.model.BeanLookupKind;
import cc.asylum.iridium.validator.bean.BeanCaseProvider;
import cc.asylum.iridium.validator.bean.BeanDescriptorBuilder;
import cc.asylum.iridium.validator.bean.CircularDependencyHandler;
import cc.asylum.iridium.validator.bean.ReadyHookDependencyHandler;
import cc.asylum.iridium.validator.bean.UnresolvedBeanHandler;
import cc.asylum.iridium.validator.model.ValidationIssue;
import cc.asylum.iridium.validator.rule.ValidationCase;
import cc.asylum.iridium.validator.rule.ValidationCollector;
import cc.asylum.iridium.validator.rule.ValidationHandler;
import cc.asylum.iridium.validator.scan.ValidationContext;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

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

  private final BeanCaseProvider provider = new BeanCaseProvider(new BeanDescriptorBuilder());
  private final List<ValidationHandler> handlers = List.of(
      new UnresolvedBeanHandler(),
      new ReadyHookDependencyHandler(),
      new CircularDependencyHandler());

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
