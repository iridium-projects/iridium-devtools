package io.iridium4j.validator.scan;

import io.iridium4j.core.result.Result;
import io.iridium4j.core.util.ClassLoaderUtils;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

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

  /**
   * Enumerates matching resources strictly within this application's own
   * classpath entries, excluding parent validator tool classpath entries even
   * for {@code .class} resources.
   *
   * @param name resource path
   * @return immutable list of matching resource URLs, or an {@link IOException}
   */
  public Result<List<URL>, IOException> findAppResources(final String name) {
    return Result.of(() -> {
      final Enumeration<URL> found = super.findResources(name);
      final List<URL> urls = new ArrayList<>();
      while (found.hasMoreElements()) {
        urls.add(found.nextElement());
      }
      return List.copyOf(urls);
    });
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
