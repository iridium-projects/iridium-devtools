package io.iridium4j.validator.bean;

import io.iridium4j.config.ConfigurationProperties;
import io.iridium4j.config.Value;
import io.iridium4j.core.bean.BeanDefinition;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.component.Component;
import io.iridium4j.core.component.DefaultBean;
import io.iridium4j.graph.metadata.BeanDependencyDescriptor;
import io.iridium4j.graph.metadata.BeanDescriptor;
import io.iridium4j.graph.model.BeanLookupKind;

import java.lang.annotation.Annotation;
import java.lang.reflect.Constructor;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Converts a live {@link BeanDefinition} into a {@link BeanDescriptor} using
 * its supertypes and single constructor.
 */
@Component
public final class BeanDescriptorBuilder {

  private static final Map<Class<?>, BeanLookupKind> CONTAINER_LOOKUPS = Map.of(
    List.class, BeanLookupKind.ALL,
    Optional.class, BeanLookupKind.OPTIONAL
  );

  /**
   * Builds a graph descriptor for the supplied bean definition.
   *
   * @param definition bean definition from {@code BeanPool}
   * @return corresponding bean descriptor
   */
  public BeanDescriptor describe(final BeanDefinition definition) {
    return this.describe(definition.name(), definition.type(), false, false);
  }

  /**
   * Builds a graph descriptor for a recorded bean registration.
   *
   * @param registration recorded bean registration from {@code BeanPool#registeredBeans()}
   * @return corresponding bean descriptor
   */
  public BeanDescriptor describe(final BeanPool.RegisteredBeanInfo registration) {
    return this.describe(
      registration.name(),
      registration.type(),
      registration.synthetic(),
      registration.defaultBean()
    );
  }

  private BeanDescriptor describe(
    final String name,
    final Class<?> type,
    final boolean synthetic,
    final boolean defaultBean
  ) {
    final List<String> supertypes = this.supertypesOf(type);
    final boolean isDefault = defaultBean || this.hasMetaAnnotation(type, DefaultBean.class);
    final boolean isConfig = type.isAnnotationPresent(ConfigurationProperties.class);
    final String kind = synthetic
      ? "synthetic"
      : (isDefault ? "default" : (isConfig ? "config" : "component"));
    final List<BeanDependencyDescriptor> dependencies = isConfig || synthetic
      ? List.of()
      : this.constructorDependencies(type);
    return new BeanDescriptor(name, type.getName(), kind, supertypes, dependencies);
  }

  private boolean hasMetaAnnotation(final Class<?> type, final Class<? extends Annotation> target) {
    final Set<Class<? extends Annotation>> visited = new LinkedHashSet<>();
    final Deque<Annotation> queue = new ArrayDeque<>(Arrays.asList(type.getAnnotations()));
    while (!queue.isEmpty()) {
      final Annotation current = queue.removeFirst();
      final Class<? extends Annotation> annType = current.annotationType();
      if (annType == target) {
        return true;
      }
      if (annType.getName().startsWith("java.lang.annotation.") || !visited.add(annType)) {
        continue;
      }
      queue.addAll(Arrays.asList(annType.getAnnotations()));
    }
    return false;
  }

  private List<BeanDependencyDescriptor> constructorDependencies(final Class<?> type) {
    final Constructor<?>[] constructors = type.getDeclaredConstructors();
    if (constructors.length != 1) {
      return List.of();
    }
    return Arrays.stream(constructors[0].getParameters())
      .filter(this::isBeanDependency)
      .map(this::toDependency)
      .toList();
  }

  private boolean isBeanDependency(final Parameter parameter) {
    return !parameter.isAnnotationPresent(Value.class) && !parameter.getType().isPrimitive();
  }

  private BeanDependencyDescriptor toDependency(final Parameter parameter) {
    final Class<?> raw = parameter.getType();
    final BeanLookupKind containerLookup = CONTAINER_LOOKUPS.get(raw);
    final Class<?> elementType = containerLookup == null
      ? null
      : this.singleTypeArgument(parameter.getParameterizedType());
    if (elementType != null) {
      return new BeanDependencyDescriptor(containerLookup, elementType.getName());
    }
    return new BeanDependencyDescriptor(BeanLookupKind.SINGLE, raw.getName());
  }

  private List<String> supertypesOf(final Class<?> type) {
    final Set<String> collected = new LinkedHashSet<>();
    final Deque<Class<?>> queue = new ArrayDeque<>();
    this.enqueueParents(type, queue);

    while (!queue.isEmpty()) {
      final Class<?> current = queue.removeFirst();
      if (collected.add(current.getName())) {
        this.enqueueParents(current, queue);
      }
    }
    return List.copyOf(collected);
  }

  private void enqueueParents(final Class<?> type, final Deque<Class<?>> queue) {
    final Class<?> superClass = type.getSuperclass();
    if (superClass != null && superClass != Object.class) {
      queue.addLast(superClass);
    }
    for (final Class<?> iface : type.getInterfaces()) {
      queue.addLast(iface);
    }
  }

  private Class<?> singleTypeArgument(final Type type) {
    if (!(type instanceof final ParameterizedType parameterized)) {
      return null;
    }
    final Type[] args = parameterized.getActualTypeArguments();
    if (args.length != 1) {
      return null;
    }
    return switch (args[0]) {
      case final Class<?> clazz -> clazz;
      case final ParameterizedType nested when nested.getRawType() instanceof final Class<?> raw -> raw;
      default -> null;
    };
  }
}
