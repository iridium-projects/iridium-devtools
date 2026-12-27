package io.iridium4j.reloading.watcher;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import lombok.extern.slf4j.Slf4j;

import static java.nio.file.StandardWatchEventKinds.ENTRY_CREATE;
import static java.nio.file.StandardWatchEventKinds.ENTRY_DELETE;
import static java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY;

/**
 * Manages {@link WatchKey} registrations for watched roots, subdirectories, and
 * nearest existing ancestor directories when a root does not yet exist.
 */
@Slf4j
public final class WatchRegistry {

  private static final int MAX_ANCESTOR_DEPTH = 32;

  private final List<Path> roots;
  private final WatchService watchService;
  private final Map<WatchKey, Path> keyRoots = new HashMap<>();
  private final Set<Path> registeredRoots = new LinkedHashSet<>();

  /**
   * Creates a watch registry for the given root directories and watch service.
   *
   * @param roots        watched root directories
   * @param watchService watch service used to register directory keys
   */
  WatchRegistry(final List<Path> roots, final WatchService watchService) {
    this.roots = List.copyOf(roots);
    this.watchService = watchService;
  }

  /**
   * Registers all existing watched root directory trees and watches the nearest existing ancestor
   * for any root that does not yet exist.
   */
  void registerAvailableRoots() {
    for (final Path root : this.roots) {
      if (Files.isDirectory(root)) {
        this.ensureRootRegistered(root);
      } else {
        this.registeredRoots.remove(root);
        this.registerMissingRootAncestor(root);
      }
    }
  }

  private void ensureRootRegistered(final Path root) {
    if (this.registeredRoots.contains(root)) {
      return;
    }

    try {
      this.registerTree(root, root);
      this.registeredRoots.add(root);
    } catch (final IOException exception) {
      log.error("failed to watch {}", root, exception);
    }
  }

  private void registerMissingRootAncestor(final Path root) {
    final Path ancestor = this.nearestExistingAncestor(root);
    if (ancestor == null || this.keyRoots.containsValue(ancestor)) {
      return;
    }

    try {
      final WatchKey key = ancestor.register(this.watchService, ENTRY_CREATE);
      this.keyRoots.put(key, ancestor);
    } catch (final IOException exception) {
      log.error("failed to watch ancestor {}", ancestor, exception);
    }
  }

  /**
   * Recursively registers {@code start} and all of its subdirectories under the given watched root.
   *
   * @param root  watched root directory associated with the registered keys
   * @param start starting directory whose subtree should be registered
   * @throws IOException if walking the directory tree or registering a watch key fails
   */
  void registerTree(final Path root, final Path start) throws IOException {
    try (Stream<Path> walk = Files.walk(start)) {
      for (final Path directory : walk.filter(Files::isDirectory).toList()) {
        final WatchKey key = directory.register(this.watchService, ENTRY_CREATE, ENTRY_MODIFY, ENTRY_DELETE);
        this.keyRoots.put(key, root);
      }
    }
  }

  /**
   * Returns whether at least one watch key is currently registered.
   *
   * @return {@code true} if one or more watch keys are active
   */
  boolean hasKeys() {
    return !this.keyRoots.isEmpty();
  }

  /**
   * Checks whether the given watch key is tracked by this registry.
   *
   * @param key watch key to check
   * @return {@code true} if {@code key} is registered in this registry
   */
  boolean isRegistered(final WatchKey key) {
    return this.keyRoots.containsKey(key);
  }

  /**
   * Resets the watch key to continue receiving events, removing it from the registry if it is no longer valid.
   *
   * @param key watch key to reset or remove
   */
  void resetOrRemove(final WatchKey key) {
    if (!key.reset()) {
      final Path root = this.keyRoots.remove(key);
      if (root != null && root.equals(key.watchable())) {
        this.registeredRoots.remove(root);
      }
    }
  }

  /**
   * Resolves the watched root directory that contains the given file path.
   *
   * @param file file path to match against configured roots
   * @return the matching watched root directory, or {@code null} if {@code file} is outside all roots
   */
  Path owningRoot(final Path file) {
    for (final Path root : this.roots) {
      if (file.startsWith(root)) {
        return root;
      }
    }
    return null;
  }

  private Path nearestExistingAncestor(final Path path) {
    Path current = path.getParent();
    int depth = 0;

    while (current != null && depth < MAX_ANCESTOR_DEPTH) {
      if (Files.isDirectory(current)) {
        return current;
      }
      current = current.getParent();
      depth++;
    }

    return null;
  }
}
