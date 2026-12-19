package cc.asylum.iridium.reloading.watcher;

import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

/**
 * Immutable snapshot of changed class files and resource paths collected during a debounce window.
 *
 * @param classes map of binary class name to compiled class file
 * @param resources set of changed resource paths relative to their watched root
 */
public record ChangeBatch(Map<String, Path> classes, Set<Path> resources) {

  public boolean isEmpty() {
    return this.classes.isEmpty() && this.resources.isEmpty();
  }
}
