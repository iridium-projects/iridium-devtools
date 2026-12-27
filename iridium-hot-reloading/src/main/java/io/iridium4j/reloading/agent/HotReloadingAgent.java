package io.iridium4j.reloading.agent;

import java.io.File;
import java.lang.instrument.Instrumentation;
import java.nio.file.Path;
import java.util.List;

import io.iridium4j.core.util.StringUtils;
import io.iridium4j.reloading.Reloader;
import io.iridium4j.reloading.watcher.ClassWatcher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Java agent that watches compiled classes and resources and reloads them at runtime.
 */
@Slf4j
@RequiredArgsConstructor
public final class HotReloadingAgent {

  /**
   * Exit code returned when a change requires a JVM restart under {@code iridiumDev}.
   */
  public static final int RESTART_EXIT_CODE = 42;

  /**
   * System property enabling automatic exit with {@link #RESTART_EXIT_CODE} on restart-required changes.
   */
  public static final String RESTART_PROPERTY = "iridium.dev.restartOnSchemaChange";

  private static final List<String> DEFAULT_DIRS = List.of(
      "build/classes/java/main",
      "build/resources/main"
  );

  private final Instrumentation instrumentation;

  /**
   * Agent entry point invoked when attached at JVM startup.
   *
   * @param args path-separator delimited directories to watch, or {@code null} for defaults
   * @param instrumentation the instrumentation service used to redefine classes
   */
  public static void premain(final String args, final Instrumentation instrumentation) {
    new HotReloadingAgent(instrumentation).start(args);
  }

  /**
   * Agent entry point invoked when attached to a running JVM.
   *
   * @param args path-separator delimited directories to watch, or {@code null} for defaults
   * @param instrumentation the instrumentation service used to redefine classes
   */
  public static void agentmain(final String args, final Instrumentation instrumentation) {
    new HotReloadingAgent(instrumentation).start(args);
  }

  /**
   * Starts the background daemon watcher thread for the configured directories.
   *
   * @param args path-separator delimited directories to watch, or {@code null}/blank for defaults
   */
  public void start(final String args) {
    final List<Path> watchDirs = parseWatchDirs(args);
    final Reloader reloader = new Reloader(this.instrumentation, watchDirs, buildRestartAction());

    Thread.ofPlatform()
        .name("hot-reload-watcher")
        .daemon()
        .start(new ClassWatcher(watchDirs, reloader));

    log.info("watching {}", watchDirs);
  }

  /**
   * Parses and normalizes the list of directories to watch from the agent argument string.
   *
   * @param args path-separator delimited directories, or {@code null}/blank to use default build output directories
   * @return distinct list of normalized absolute directory paths
   */
  public static List<Path> parseWatchDirs(final String args) {
    final List<String> rawDirs = StringUtils.blank(args)
        ? DEFAULT_DIRS
        : StringUtils.split(args, File.pathSeparatorChar);

    return rawDirs.stream()
        .map(HotReloadingAgent::normalizeDir)
        .distinct()
        .toList();
  }

  private static Runnable buildRestartAction() {
    if (Boolean.getBoolean(RESTART_PROPERTY)) {
      return () -> {
        log.info("restart-required change detected; requesting dev restart (exit {})", RESTART_EXIT_CODE);
        System.exit(RESTART_EXIT_CODE);
      };
    }

    return () -> log.warn("restart-required change detected; restart the application to apply");
  }

  private static Path normalizeDir(final String dir) {
    return Path.of(dir).toAbsolutePath().normalize();
  }
}
