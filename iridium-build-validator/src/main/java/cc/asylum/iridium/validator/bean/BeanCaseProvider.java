package cc.asylum.iridium.validator.bean;

import cc.asylum.iridium.core.bean.BeanDefinition;
import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.graph.build.BeanGraphBuilder;
import cc.asylum.iridium.graph.metadata.BeanDescriptor;
import cc.asylum.iridium.graph.metadata.ModuleBeanMetadata;
import cc.asylum.iridium.graph.metadata.ModuleBeanSource;
import cc.asylum.iridium.validator.ValidationOptions;
import cc.asylum.iridium.validator.rule.ValidationCase;
import cc.asylum.iridium.validator.rule.ValidationCaseProvider;
import cc.asylum.iridium.validator.scan.ValidationContext;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Builds a {@link BeanValidationCase} by merging {@code bean-graph.json}
 * metadata, live {@code BeanPool.definitions()}, and runtime built-in beans.
 */
@Component
public final class BeanCaseProvider implements ValidationCaseProvider {

  private static final ModuleBeanSource BUILT_IN_BEANS = new ModuleBeanSource(
    new ModuleBeanMetadata(
      "iridium-runtime-builtins",
      List.of(
        new BeanDescriptor("iridium", "cc.asylum.iridium.Iridium", "runtime", List.of(), List.of()),
        new BeanDescriptor("beanPool", "cc.asylum.iridium.core.bean.BeanPool", "runtime", List.of(), List.of())),
      List.of()),
    "iridium-runtime");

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
    final Set<String> describedBeans = this.describedBeanNames(context.beanGraphSources());
    final List<BeanDescriptor> poolDescriptors = this.undescribedPoolBeans(context.appBeans().definitions(), describedBeans);

    if (!poolDescriptors.isEmpty()) {
      allSources.add(new ModuleBeanSource(
        new ModuleBeanMetadata("bean-pool-definitions", poolDescriptors, List.of()),
        "bean-pool"
      ));
    }

    allSources.add(BUILT_IN_BEANS);
    return new BeanValidationCase(BeanGraphBuilder.build(context.projectName(), allSources));
  }

  private Set<String> describedBeanNames(final List<ModuleBeanSource> sources) {
    return sources.stream()
      .flatMap(source -> source.metadata().beans().stream())
      .map(BeanDescriptor::name)
      .collect(Collectors.toCollection(LinkedHashSet::new));
  }

  private List<BeanDescriptor> undescribedPoolBeans(
    final List<BeanDefinition> definitions,
    final Set<String> describedBeans
  ) {
    return definitions.stream()
      .filter(definition -> describedBeans.add(definition.name()))
      .map(descriptorBuilder::describe)
      .toList();
  }
}
