package io.iridium4j.reloading.watcher;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Immutable snapshot of changed class files and resource paths collected during a debounce window.
 *
 * @param classes map of binary class name to compiled class file
 * @param resources set of changed resource paths relative to their watched root
 */
public record ChangeBatch(Map<String, Path> classes, Set<Path> resources) {

  public static final ChangeBatch EMPTY = new ChangeBatch(Map.of(), Set.of());

  /**
   * Returns whether this batch contains no changed classes and no changed resources.
   *
   * @return {@code true} if both {@link #classes()} and {@link #resources()} are empty
   */
  public boolean isEmpty() {
    return this.classes.isEmpty() && this.resources.isEmpty();
  }

  /**
   * Merges this batch with a subsequent batch, letting entries in {@code next} override earlier mappings.
   *
   * @param next the newer change batch to combine with this batch
   * @return an immutable batch containing all changes from both batches
   */
  public ChangeBatch merge(final ChangeBatch next) {
    if (this.isEmpty()) {
      return next;
    }
    if (next.isEmpty()) {
      return this;
    }

    final Map<String, Path> mergedClasses = new LinkedHashMap<>(this.classes);
    mergedClasses.putAll(next.classes);

    final Set<Path> mergedResources = new LinkedHashSet<>(this.resources);
    mergedResources.addAll(next.resources);

    return new ChangeBatch(Map.copyOf(mergedClasses), Set.copyOf(mergedResources));
  }
}
