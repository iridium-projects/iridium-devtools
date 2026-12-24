package cc.asylum.iridium.validator.scan;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.graph.metadata.ModuleBeanSource;
import cc.asylum.iridium.validator.ValidationOptions;

import java.util.List;

/**
 * Shared immutable context passed to every {@link cc.asylum.iridium.validator.check.ValidationCheck}.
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
