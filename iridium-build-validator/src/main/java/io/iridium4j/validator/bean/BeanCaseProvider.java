package io.iridium4j.validator.bean;

import io.iridium4j.core.bean.BeanDefinition;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.component.Component;
import io.iridium4j.graph.build.BeanGraphBuilder;
import io.iridium4j.graph.metadata.BeanDescriptor;
import io.iridium4j.graph.metadata.ModuleBeanMetadata;
import io.iridium4j.graph.metadata.ModuleBeanSource;
import io.iridium4j.validator.ValidationOptions;
import io.iridium4j.validator.rule.ValidationCase;
import io.iridium4j.validator.rule.ValidationCaseProvider;
import io.iridium4j.validator.scan.ValidationContext;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds a {@link BeanValidationCase} by merging {@code bean-graph.json}
 * metadata, live {@code BeanPool.registeredBeans()}, and runtime built-in beans
 * while preserving cross-module duplicate bean registrations.
 */
@Component
public final class BeanCaseProvider implements ValidationCaseProvider {

  private static final String DEFAULT_POOL_REGISTRAR = "bean-pool-definitions";
  private static final String DEFAULT_POOL_SOURCE = "bean-pool";

  private static final ModuleBeanSource BUILT_IN_BEANS = new ModuleBeanSource(
    new ModuleBeanMetadata(
      "iridium-runtime-builtins",
      List.of(
        new BeanDescriptor("iridium", "io.iridium4j.Iridium", "runtime", List.of(), List.of()),
        new BeanDescriptor("beanPool", "io.iridium4j.core.bean.BeanPool", "runtime", List.of(), List.of()),
        new BeanDescriptor("environment", "io.iridium4j.config.Environment", "runtime", List.of(), List.of()),
        new BeanDescriptor("applicationContext", "io.iridium4j.core.context.ApplicationContext", "runtime", List.of(), List.of())
      ),
      List.of()
    ),
    "iridium-runtime"
  );

  private final BeanDescriptorBuilder descriptorBuilder;

  /**
   * Creates the provider with an injected {@link BeanDescriptorBuilder}.
   *
   * @param descriptorBuilder builds graph descriptors from live bean definitions
   */
  public BeanCaseProvider(final BeanDescriptorBuilder descriptorBuilder) {
    this.descriptorBuilder = descriptorBuilder;
  }

  @Override
  public boolean isEnabled(final ValidationOptions options) {
    return options.checkBeans();
  }

  @Override
  public ValidationCase create(final ValidationContext context) {
    final List<ModuleBeanSource> allSources = new ArrayList<>(context.beanGraphSources());
    final Map<RegistrarBeanKey, Integer> describedCounts = this.describedBeanCounts(context.beanGraphSources());
    final Set<String> coveredNames = this.coveredBeanNames(describedCounts);
    final Map<String, List<BeanDescriptor>> undescribedByRegistrar = new LinkedHashMap<>();

    this.collectUndescribedRegistrations(
      context.appBeans().registeredBeans(),
      describedCounts,
      coveredNames,
      undescribedByRegistrar
    );
    this.collectEagerPoolDefinitions(
      context.appBeans().definitions(),
      coveredNames,
      undescribedByRegistrar
    );

    for (final Map.Entry<String, List<BeanDescriptor>> entry : undescribedByRegistrar.entrySet()) {
      allSources.add(new ModuleBeanSource(
        new ModuleBeanMetadata(entry.getKey(), entry.getValue(), List.of()),
        DEFAULT_POOL_SOURCE
      ));
    }

    allSources.add(BUILT_IN_BEANS);
    return new BeanValidationCase(
      BeanGraphBuilder.build(context.projectName(), allSources),
      context.duplicateRegistrars()
    );
  }

  private Map<RegistrarBeanKey, Integer> describedBeanCounts(final List<ModuleBeanSource> sources) {
    final Map<RegistrarBeanKey, Integer> counts = new LinkedHashMap<>();
    for (final ModuleBeanSource source : sources) {
      final String registrar = source.metadata().registrar();
      for (final BeanDescriptor bean : source.metadata().beans()) {
        final RegistrarBeanKey key = new RegistrarBeanKey(registrar, bean.name());
        counts.merge(key, 1, Integer::sum);
      }
    }

    return counts;
  }

  private Set<String> coveredBeanNames(final Map<RegistrarBeanKey, Integer> describedCounts) {
    final Set<String> names = new LinkedHashSet<>();
    for (final RegistrarBeanKey key : describedCounts.keySet()) {
      names.add(key.name());
    }

    return names;
  }

  private void collectUndescribedRegistrations(
    final List<BeanPool.RegisteredBeanInfo> registrations,
    final Map<RegistrarBeanKey, Integer> describedCounts,
    final Set<String> coveredNames,
    final Map<String, List<BeanDescriptor>> target
  ) {
    for (final BeanPool.RegisteredBeanInfo info : registrations) {
      coveredNames.add(info.name());
      final String registrar = info.registrar() != null ? info.registrar() : DEFAULT_POOL_REGISTRAR;
      final RegistrarBeanKey key = new RegistrarBeanKey(registrar, info.name());
      final int remaining = describedCounts.getOrDefault(key, 0);
      if (remaining > 0) {
        describedCounts.put(key, remaining - 1);
        continue;
      }

      target.computeIfAbsent(registrar, ignored -> new ArrayList<>())
        .add(this.descriptorBuilder.describe(info));
    }
  }

  private void collectEagerPoolDefinitions(
    final List<BeanDefinition> definitions,
    final Set<String> coveredNames,
    final Map<String, List<BeanDescriptor>> target
  ) {
    for (final BeanDefinition definition : definitions) {
      if (coveredNames.add(definition.name())) {
        target.computeIfAbsent(DEFAULT_POOL_REGISTRAR, ignored -> new ArrayList<>())
          .add(this.descriptorBuilder.describe(definition));
      }
    }
  }

  private record RegistrarBeanKey(String registrar, String name) {
  }
}
