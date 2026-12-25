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
 * @param beanGraphSources module bean metadata read from {@code META-INF/iridium/bean-graph.json}
 * @param descriptors      parsed {@code META-INF/iridium/{module,component,extension}.properties} descriptors
 * @param options          active validation options
 */
public record ValidationContext(
  String projectName,
  ClassLoader appClassLoader,
  BeanPool appBeans,
  List<ModuleBeanSource> beanGraphSources,
  List<ModuleDescriptorInfo> descriptors,
  ValidationOptions options
) {
  /**
   * Normalizes list fields to immutable lists.
   */
  public ValidationContext {
    beanGraphSources = beanGraphSources == null ? List.of() : List.copyOf(beanGraphSources);
    descriptors = descriptors == null ? List.of() : List.copyOf(descriptors);
  }
}
