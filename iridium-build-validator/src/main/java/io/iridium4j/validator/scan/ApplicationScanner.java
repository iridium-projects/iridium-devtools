package io.iridium4j.validator.scan;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.component.Component;
import io.iridium4j.core.util.ClassLoaderUtils;
import io.iridium4j.core.util.ResourceUtils;
import io.iridium4j.graph.metadata.BeanGraphMetadataListener;
import io.iridium4j.graph.metadata.ModuleBeanMetadata;
import io.iridium4j.graph.metadata.ModuleBeanSource;
import io.iridium4j.serialization.Serializers;
import io.iridium4j.validator.ValidationOptions;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Discovers an application's registered beans (via {@link BeanPool#inspect(ClassLoader)}),
 * bean graph metadata, Iridium module/component/extension descriptors, and
 * colliding {@code META-INF/services/io.iridium4j.*} provider classes.
 */
@Component
public final class ApplicationScanner {

  private static final String SERVICES_DIR = "META-INF/services/";
  private static final String IRIDIUM_SERVICE_PREFIX = SERVICES_DIR + "io.iridium4j.";
  private static final List<String> KNOWN_IRIDIUM_SERVICES = List.of(
    SERVICES_DIR + "io.iridium4j.core.bean.BeanRegistrar",
    SERVICES_DIR + "io.iridium4j.core.config.ConfigInitializer",
    SERVICES_DIR + "io.iridium4j.web.webserver.WebRegistrar",
    SERVICES_DIR + "io.iridium4j.ws.WebSocketRegistrar",
    SERVICES_DIR + "io.iridium4j.validation.ValidationRegistrar",
    SERVICES_DIR + "io.iridium4j.web.openapi.OpenApiMetadataProvider",
    SERVICES_DIR + "io.iridium4j.serialization.json.JsonMapper",
    SERVICES_DIR + "io.iridium4j.serialization.xml.XMLMapper",
    SERVICES_DIR + "io.iridium4j.ws.WebSocketCodec"
  );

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
    final List<DuplicateRegistrar> duplicateRegistrars = this.findDuplicateRegistrars(appClassLoader);

    return new ValidationContext(
      projectName,
      appClassLoader,
      appBeans,
      beanGraphSources,
      descriptors,
      duplicateRegistrars,
      options
    );
  }

  /**
   * Scans {@code META-INF/services/io.iridium4j.*} entries visible on
   * {@code appClassLoader} and detects any provider class present in more than
   * one classpath location.
   *
   * @param appClassLoader application class loader to inspect
   * @return immutable list of duplicate provider findings
   */
  public List<DuplicateRegistrar> findDuplicateRegistrars(final ClassLoader appClassLoader) {
    final Set<String> servicePaths = this.discoverIridiumServicePaths(appClassLoader);
    final Set<String> providerFqcns = this.readServiceProviders(appClassLoader, servicePaths);
    final List<DuplicateRegistrar> duplicates = new ArrayList<>();

    for (final String fqcn : providerFqcns) {
      final String classResource = fqcn.replace('.', '/') + ".class";
      final Map<String, URL> uniqueUrls = this.distinctClassResources(appClassLoader, classResource);
      if (uniqueUrls.size() > 1) {
        final List<String> sources = uniqueUrls.values().stream()
          .map(url -> ResourceUtils.resolveSource(url, classResource))
          .toList();
        duplicates.add(new DuplicateRegistrar(fqcn, sources));
      }
    }

    return List.copyOf(duplicates);
  }

  private Set<String> discoverIridiumServicePaths(final ClassLoader appClassLoader) {
    final Set<String> paths = new LinkedHashSet<>(KNOWN_IRIDIUM_SERVICES);
    if (!(appClassLoader instanceof final URLClassLoader urlClassLoader)) {
      return paths;
    }

    for (final URL url : urlClassLoader.getURLs()) {
      this.scanUrlForServices(url, paths);
    }

    return paths;
  }

  private void scanUrlForServices(final URL url, final Set<String> paths) {
    if (!"file".equalsIgnoreCase(url.getProtocol())) {
      return;
    }

    final Path entry = this.toPath(url);
    if (entry == null || !Files.exists(entry)) {
      return;
    }

    if (Files.isDirectory(entry)) {
      this.scanDirectoryServices(entry, paths);
      return;
    }

    if (Files.isRegularFile(entry) && entry.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")) {
      this.scanJarServices(entry, paths);
    }
  }

  private Path toPath(final URL url) {
    try {
      return Path.of(url.toURI());
    } catch (final URISyntaxException | IllegalArgumentException ignored) {
      return null;
    }
  }

  private void scanDirectoryServices(final Path rootDir, final Set<String> paths) {
    final Path servicesDir = rootDir.resolve("META-INF").resolve("services");
    if (!Files.isDirectory(servicesDir)) {
      return;
    }

    try (Stream<Path> entries = Files.list(servicesDir)) {
      entries
        .filter(Files::isRegularFile)
        .map(path -> path.getFileName().toString())
        .filter(name -> name.startsWith("io.iridium4j."))
        .forEach(name -> paths.add(SERVICES_DIR + name));
    } catch (final IOException ignored) {
      // Unreadable directory entries are skipped; ClassLoader lookup covers known contracts.
    }
  }

  private void scanJarServices(final Path jarPath, final Set<String> paths) {
    try (ZipFile zip = new ZipFile(jarPath.toFile())) {
      final Enumeration<? extends ZipEntry> entries = zip.entries();
      while (entries.hasMoreElements()) {
        final ZipEntry entry = entries.nextElement();
        if (entry.isDirectory()) {
          continue;
        }
        final String name = entry.getName();
        if (name.startsWith(IRIDIUM_SERVICE_PREFIX) && name.indexOf('/', SERVICES_DIR.length()) < 0) {
          paths.add(name);
        }
      }
    } catch (final IOException ignored) {
      // Unreadable JAR entries are skipped; ClassLoader lookup covers known contracts.
    }
  }

  private Set<String> readServiceProviders(
    final ClassLoader appClassLoader,
    final Set<String> servicePaths
  ) {
    final Set<String> providers = new LinkedHashSet<>();
    for (final String servicePath : servicePaths) {
      final List<URL> urls = ClassLoaderUtils.resources(appClassLoader, servicePath)
        .unwrapOrElse(error -> {
          throw new UncheckedIOException(String.format("Failed to enumerate %s", servicePath), error);
        });
      for (final URL url : urls) {
        this.parseServiceFile(url, providers);
      }
    }

    return providers;
  }

  private void parseServiceFile(final URL url, final Set<String> providers) {
    final String content = ResourceUtils.readUtf8(url)
      .unwrapOrElse(error -> {
        throw new UncheckedIOException(String.format("Failed to read %s", url), error);
      });

    for (final String line : content.split("\\R")) {
      final int comment = line.indexOf('#');
      final String fqcn = (comment >= 0 ? line.substring(0, comment) : line).trim();
      if (!fqcn.isEmpty()) {
        providers.add(fqcn);
      }
    }
  }

  private Map<String, URL> distinctClassResources(
    final ClassLoader appClassLoader,
    final String classResource
  ) {
    final var found = appClassLoader instanceof final AppClassLoader appLoader
      ? appLoader.findAppResources(classResource)
      : ClassLoaderUtils.resources(appClassLoader, classResource);
    final List<URL> urls = found.unwrapOrElse(error -> {
      throw new UncheckedIOException(String.format("Failed to enumerate %s", classResource), error);
    });

    final Map<String, URL> unique = new LinkedHashMap<>();
    for (final URL url : urls) {
      unique.putIfAbsent(url.toExternalForm(), url);
    }

    return unique;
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
