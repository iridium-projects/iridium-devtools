package cc.asylum.iridium.validator.scan;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.core.util.ClassLoaderUtils;
import cc.asylum.iridium.core.util.ResourceUtils;
import cc.asylum.iridium.graph.metadata.BeanGraphMetadataListener;
import cc.asylum.iridium.graph.metadata.ModuleBeanMetadata;
import cc.asylum.iridium.graph.metadata.ModuleBeanSource;
import cc.asylum.iridium.serialization.Serializers;
import cc.asylum.iridium.validator.ValidationOptions;

import java.io.UncheckedIOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

/**
 * Discovers an application's registered beans (via {@link BeanPool#inspect(ClassLoader)}),
 * bean graph metadata, and Iridium module/component/extension descriptors.
 */
@Component
public final class ApplicationScanner {

  private static final List<String> DESCRIPTOR_PATHS = List.of(
    "META-INF/iridium/module.properties",
    "META-INF/iridium/component.properties",
    "META-INF/iridium/extension.properties"
  );

  /**
   * Scans the target application exposed by {@code appClassLoader}.
   *
   * @param projectName    project name
   * @param appClassLoader isolated application class loader
   * @param options        validation options
   * @return assembled validation context
   */
  public ValidationContext scan(
    final String projectName,
    final ClassLoader appClassLoader,
    final ValidationOptions options
  ) {
    final BeanPool appBeans = BeanPool.inspect(appClassLoader);
    final List<ModuleBeanSource> beanGraphSources = this.readBeanGraphSources(appClassLoader);
    final List<ModuleDescriptorInfo> descriptors = this.readDescriptors(appClassLoader);

    return new ValidationContext(
      projectName,
      appClassLoader,
      appBeans,
      beanGraphSources,
      descriptors,
      options
    );
  }

  private List<ModuleBeanSource> readBeanGraphSources(final ClassLoader appClassLoader) {
    final String path = BeanGraphMetadataListener.RESOURCE_PATH;
    return ClassLoaderUtils.resources(appClassLoader, path)
      .unwrapOrElse(error -> {
        throw new UncheckedIOException(String.format("Failed to enumerate %s", path), error);
      })
      .stream()
      .map(this::readBeanGraphSource)
      .toList();
  }

  private ModuleBeanSource readBeanGraphSource(final URL url) {
    final String source = ResourceUtils.resolveSource(url, BeanGraphMetadataListener.RESOURCE_PATH);
    return ResourceUtils.readUtf8(url)
      .mapErr(Exception.class::cast)
      .flatMap(json -> Serializers.json().deserialize(json, ModuleBeanMetadata.class))
      .map(metadata -> new ModuleBeanSource(metadata, source))
      .unwrapOrElse(error -> {
        throw new IllegalStateException(String.format("Failed to read %s", url), error);
      });
  }

  private List<ModuleDescriptorInfo> readDescriptors(final ClassLoader appClassLoader) {
    final List<ModuleDescriptorInfo> descriptors = new ArrayList<>();
    for (final String path : DESCRIPTOR_PATHS) {
      descriptors.addAll(this.readDescriptors(appClassLoader, path));
    }

    return descriptors;
  }

  private List<ModuleDescriptorInfo> readDescriptors(final ClassLoader appClassLoader, final String path) {
    return ClassLoaderUtils.resources(appClassLoader, path)
      .unwrapOrElse(error -> {
        throw new UncheckedIOException(String.format("Failed to enumerate %s", path), error);
      })

      .stream()
      .map(url -> this.readDescriptor(url, path))
      .flatMap(Optional::stream)
      .toList();
  }

  private Optional<ModuleDescriptorInfo> readDescriptor(final URL url, final String path) {
    return ResourceUtils.loadProperties(url)
      .map(props -> this.toDescriptor(props, url, path))
      .unwrapOrElse(error -> {
        throw new UncheckedIOException(String.format("Failed to read %s", url), error);
      });
  }

  private Optional<ModuleDescriptorInfo> toDescriptor(
    final Properties props,
    final URL url,
    final String path
  ) {
    final String kind = props.getProperty("kind", "").trim();
    if (kind.isEmpty()) {
      return Optional.empty();
    }

    final String provides = props.getProperty("provides");
    final String normalizedProvides = provides == null || provides.isBlank() ? null : provides.trim();
    final List<String> requires = Arrays.stream(props.getProperty("requires", "").split(","))
      .map(String::trim)
      .filter(part -> !part.isEmpty())
      .toList();

    return Optional.of(new ModuleDescriptorInfo(
      kind,
      props.getProperty("group", "").trim(),
      props.getProperty("name", "").trim(),
      normalizedProvides,
      requires,
      ResourceUtils.resolveSource(url, path)
    ));
  }
}
