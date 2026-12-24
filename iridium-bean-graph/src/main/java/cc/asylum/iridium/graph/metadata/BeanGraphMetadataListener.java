package cc.asylum.iridium.graph.metadata;

import cc.asylum.iridium.codegen.ServiceProvider;
import cc.asylum.iridium.codegen.bean.BeanDependencySpec;
import cc.asylum.iridium.codegen.bean.BeanGenerationContext;
import cc.asylum.iridium.codegen.bean.BeanGenerationListener;
import cc.asylum.iridium.codegen.bean.BeanMetadata;
import cc.asylum.iridium.codegen.bean.BeanSpec;
import cc.asylum.iridium.codegen.bean.ReadyHookSpec;
import cc.asylum.iridium.graph.model.BeanLookupKind;
import cc.asylum.iridium.serialization.Serializable;
import cc.asylum.iridium.serialization.Serializers;
import cc.asylum.iridium.serialization.ValueTarget;

import javax.lang.model.element.Element;
import javax.tools.FileObject;
import javax.tools.StandardLocation;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.List;

/**
 * Compile-time {@link BeanGenerationListener} that writes per-module bean graph
 * metadata to {@value #RESOURCE_PATH} using {@code iridium-serialization}.
 *
 * <p>No Java source or bytecode is generated; tooling reads these resources
 * directly from compiled classpaths and dependency JARs.
 */
@ServiceProvider
public final class BeanGraphMetadataListener implements BeanGenerationListener {

  /** Classpath resource path for per-module bean graph metadata. */
  public static final String RESOURCE_PATH = "META-INF/iridium/bean-graph.json";

  @Override
  public void onGenerated(final BeanGenerationContext context) {
    final BeanMetadata metadata = context.metadata();
    if (metadata.empty()) {
      return;
    }

    try {
      final FileObject resource = context.processing().filer().createResource(
          StandardLocation.CLASS_OUTPUT,
          "",
          RESOURCE_PATH,
          context.origins().toArray(Element[]::new));
      try (Writer writer = resource.openWriter()) {
        writer.write(renderJson(context.registrarFqcn(), metadata));
      }
    } catch (final IOException exception) {
      throw new UncheckedIOException("Failed to write " + RESOURCE_PATH, exception);
    }
  }

  /**
   * Converts compile-time {@link BeanMetadata} to {@link ModuleBeanMetadata}
   * and serializes it with {@link Serializers#json()}.
   *
   * @param registrarFqcn fully-qualified class name of the generated registrar
   * @param metadata collected bean metadata
   * @return JSON representation
   */
  public static String renderJson(final String registrarFqcn, final BeanMetadata metadata) {
    final ModuleBeanMetadata moduleMetadata = toModuleMetadata(registrarFqcn, metadata);
    final Thread current = Thread.currentThread();
    final ClassLoader previous = current.getContextClassLoader();
    current.setContextClassLoader(BeanGraphMetadataListener.class.getClassLoader());
    try {
      return Serializers.json()
          .serialize(new ValueTarget<>(ModuleBeanMetadata.class, moduleMetadata, Serializable.Format.JSON))
          .unwrap();
    } finally {
      current.setContextClassLoader(previous);
    }
  }

  private static ModuleBeanMetadata toModuleMetadata(final String registrarFqcn, final BeanMetadata metadata) {
    final List<BeanDescriptor> beans = metadata.beans().stream()
        .map(BeanGraphMetadataListener::toBeanDescriptor)
        .toList();
    final List<ReadyHookDescriptor> readyHooks = metadata.readyHooks().stream()
        .map(BeanGraphMetadataListener::toReadyHookDescriptor)
        .toList();
    return new ModuleBeanMetadata(registrarFqcn, beans, readyHooks);
  }

  private static BeanDescriptor toBeanDescriptor(final BeanSpec bean) {
    return new BeanDescriptor(
        bean.name(),
        bean.type(),
        bean.kind(),
        bean.supertypes(),
        toDependencyDescriptors(bean.dependencies()));
  }

  private static ReadyHookDescriptor toReadyHookDescriptor(final ReadyHookSpec hook) {
    return new ReadyHookDescriptor(toDependencyDescriptors(hook.dependencies()));
  }

  private static List<BeanDependencyDescriptor> toDependencyDescriptors(final List<BeanDependencySpec> deps) {
    return deps.stream()
        .map(dep -> new BeanDependencyDescriptor(BeanLookupKind.valueOf(dep.lookup()), dep.type()))
        .toList();
  }
}
