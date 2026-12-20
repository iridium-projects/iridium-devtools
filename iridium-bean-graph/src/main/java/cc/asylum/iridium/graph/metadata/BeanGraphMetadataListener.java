package cc.asylum.iridium.graph.metadata;

import cc.asylum.iridium.codegen.ServiceProvider;
import cc.asylum.iridium.codegen.bean.BeanDependencySpec;
import cc.asylum.iridium.codegen.bean.BeanGenerationContext;
import cc.asylum.iridium.codegen.bean.BeanGenerationListener;
import cc.asylum.iridium.codegen.bean.BeanMetadata;
import cc.asylum.iridium.codegen.bean.BeanSpec;
import cc.asylum.iridium.codegen.bean.ReadyHookSpec;

import javax.lang.model.element.Element;
import javax.tools.FileObject;
import javax.tools.StandardLocation;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.util.List;

/**
 * Compile-time {@link BeanGenerationListener} that writes per-module bean graph
 * metadata to {@value #RESOURCE_PATH} as a static JSON resource.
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

  public static String renderJson(final String registrarFqcn, final BeanMetadata metadata) {
    final StringBuilder sb = new StringBuilder(512);
    sb.append("{\"registrar\":");
    appendString(sb, registrarFqcn);
    sb.append(",\"beans\":[");
    final List<BeanSpec> beans = metadata.beans();
    for (int i = 0; i < beans.size(); i++) {
      if (i > 0) {
        sb.append(',');
      }
      appendBean(sb, beans.get(i));
    }
    sb.append("],\"readyHooks\":[");
    final List<ReadyHookSpec> hooks = metadata.readyHooks();
    for (int i = 0; i < hooks.size(); i++) {
      if (i > 0) {
        sb.append(',');
      }
      sb.append("{\"dependencies\":");
      appendDependencies(sb, hooks.get(i).dependencies());
      sb.append('}');
    }
    sb.append("]}");
    return sb.toString();
  }

  private static void appendBean(final StringBuilder sb, final BeanSpec bean) {
    sb.append("{\"name\":");
    appendString(sb, bean.name());
    sb.append(",\"type\":");
    appendString(sb, bean.type());
    sb.append(",\"kind\":");
    appendString(sb, bean.kind());
    sb.append(",\"supertypes\":[");
    final List<String> supertypes = bean.supertypes();
    for (int i = 0; i < supertypes.size(); i++) {
      if (i > 0) {
        sb.append(',');
      }
      appendString(sb, supertypes.get(i));
    }
    sb.append("],\"dependencies\":");
    appendDependencies(sb, bean.dependencies());
    sb.append('}');
  }

  private static void appendDependencies(final StringBuilder sb, final List<BeanDependencySpec> deps) {
    sb.append('[');
    for (int i = 0; i < deps.size(); i++) {
      if (i > 0) {
        sb.append(',');
      }
      final BeanDependencySpec dep = deps.get(i);
      sb.append("{\"lookup\":");
      appendString(sb, dep.lookup());
      sb.append(",\"type\":");
      appendString(sb, dep.type());
      sb.append('}');
    }
    sb.append(']');
  }

  private static void appendString(final StringBuilder sb, final String value) {
    sb.append('"');
    for (int i = 0; i < value.length(); i++) {
      final char ch = value.charAt(i);
      switch (ch) {
        case '"' -> sb.append("\\\"");
        case '\\' -> sb.append("\\\\");
        case '\b' -> sb.append("\\b");
        case '\f' -> sb.append("\\f");
        case '\n' -> sb.append("\\n");
        case '\r' -> sb.append("\\r");
        case '\t' -> sb.append("\\t");
        default -> {
          if (ch < 0x20) {
            sb.append(String.format("\\u%04x", (int) ch));
          } else {
            sb.append(ch);
          }
        }
      }
    }
    sb.append('"');
  }
}
