package io.iridium4j.validator.scan;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.graph.metadata.ModuleBeanSource;
import io.iridium4j.validator.ValidationOptions;

import java.util.List;

/**
 * Shared immutable context passed to every {@link io.iridium4j.validator.check.ValidationCheck}.
 *
 * @param projectName      project name reported in diagnostics
 * @param appClassLoader   isolated application class loader
 * @param appBeans         isolated {@link BeanPool} populated via {@link BeanPool#inspect(ClassLoader)}
 * @param beanGraphSources    module bean metadata read from {@code META-INF/iridium/bean-graph.json}
 * @param descriptors         parsed {@code META-INF/iridium/{module,component,extension}.properties} descriptors
 * @param duplicateRegistrars colliding {@code META-INF/services/io.iridium4j.*} provider classes
 * @param options             active validation options
 */
public record ValidationContext(
  String projectName,
  ClassLoader appClassLoader,
  BeanPool appBeans,
  List<ModuleBeanSource> beanGraphSources,
  List<ModuleDescriptorInfo> descriptors,
  List<DuplicateRegistrar> duplicateRegistrars,
  ValidationOptions options
) {
  /**
   * Normalizes list fields to immutable lists.
   */
  public ValidationContext {
    beanGraphSources = beanGraphSources == null ? List.of() : List.copyOf(beanGraphSources);
    descriptors = descriptors == null ? List.of() : List.copyOf(descriptors);
    duplicateRegistrars = duplicateRegistrars == null ? List.of() : List.copyOf(duplicateRegistrars);
  }

  /**
   * Convenience constructor when no duplicate registrar findings are pre-populated.
   *
   * @param projectName      project name reported in diagnostics
   * @param appClassLoader   isolated application class loader
   * @param appBeans         isolated {@link BeanPool}
   * @param beanGraphSources module bean metadata sources
   * @param descriptors      parsed module/component/extension descriptors
   * @param options          active validation options
   */
  public ValidationContext(
    final String projectName,
    final ClassLoader appClassLoader,
    final BeanPool appBeans,
    final List<ModuleBeanSource> beanGraphSources,
    final List<ModuleDescriptorInfo> descriptors,
    final ValidationOptions options
  ) {
    this(projectName, appClassLoader, appBeans, beanGraphSources, descriptors, List.of(), options);
  }
}
