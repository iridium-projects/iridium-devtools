package cc.asylum.iridium.validator.scan;

import cc.asylum.forgery.expr.ClassLitExpr;
import cc.asylum.iridium.core.util.ClassLoaderUtils;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Enumeration;

/**
 * Class loader for inspecting a target application's {@code runtimeClasspath}.
 *
 * <p>Classes delegate parent-first so shared framework contracts
 * ({@code BeanRegistrar}, {@code BeanPool}, config annotations) share identity
 * with the validator tool. Non-{@code .class} resources
 * ({@code application.*}, {@code META-INF/services/*}, {@code META-INF/iridium/*})
 * are resolved strictly from the target application's own URLs so the tool's
 * own descriptors, config files, and {@code BeanRegistrar} never leak into the
 * inspected application.
 */
public final class AppClassLoader extends URLClassLoader {

  /**
   * Creates an application class loader over {@code appUrls}.
   *
   * @param appUrls target application classpath entries
   * @param parent  parent loader providing shared framework types
   */
  public AppClassLoader(final URL[] appUrls, final ClassLoader parent) {
    super(appUrls, parent);
  }

  @Override
  public URL getResource(final String name) {
    if (ClassLoaderUtils.isClassResource(name)) {
      return super.getResource(name);
    }

    return super.findResource(name);
  }

  @Override
  public Enumeration<URL> getResources(final String name) throws IOException {
    if (ClassLoaderUtils.isClassResource(name)) {
      return super.getResources(name);
    }

    return super.findResources(name);
  }

  @Override
  public InputStream getResourceAsStream(final String name) {
    try {
      final URL url = getResource(name);
      if (url == null) {
        return null;
      }

      return url.openStream();

    } catch (final IOException ignored) {
      return null;
    }
  }
}
