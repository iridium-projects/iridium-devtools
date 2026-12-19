package cc.asylum.iridium.reloading.agent;

import java.io.File;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HotReloadingAgentTest {

  @Test
  void parsesDefaultDirectoriesWhenArgsBlank() {
    final var dirs = HotReloadingAgent.parseWatchDirs(null);

    assertEquals(
        List.of(
            Path.of("build/classes/java/main").toAbsolutePath().normalize(),
            Path.of("build/resources/main").toAbsolutePath().normalize()
        ),
        dirs
    );
  }

  @Test
  void parsesMultipleDelimitedDirectories() {
    final var dirs = HotReloadingAgent.parseWatchDirs("a/classes" + File.pathSeparator + "b/resources");

    assertEquals(
        List.of(
            Path.of("a/classes").toAbsolutePath().normalize(),
            Path.of("b/resources").toAbsolutePath().normalize()
        ),
        dirs
    );
  }
}
