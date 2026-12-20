package cc.asylum.iridium.graph.io;

import cc.asylum.iridium.graph.model.BeanGraph;
import cc.asylum.iridium.serialization.Serializable;
import cc.asylum.iridium.serialization.Serializers;
import cc.asylum.iridium.serialization.ValueTarget;
import cc.asylum.iridium.serialization.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Serializes and deserializes {@link BeanGraph} records using
 * {@code iridium-serialization}.
 */
public final class BeanGraphJson {

  private BeanGraphJson() {
  }

  /**
   * Serializes the given bean graph record to JSON using the discovered
   * {@link JsonMapper}.
   *
   * @param graph the bean graph
   * @return JSON string
   */
  public static String toJson(final BeanGraph graph) {
    return toJson(graph, Serializers.json());
  }

  /**
   * Serializes the given bean graph record to JSON using the provided
   * {@link JsonMapper}.
   *
   * @param graph the bean graph
   * @param mapper the JSON mapper to use
   * @return JSON string
   */
  public static String toJson(final BeanGraph graph, final JsonMapper mapper) {
    return mapper.serialize(new ValueTarget<>(BeanGraph.class, graph, Serializable.Format.JSON)).unwrap();
  }

  /**
   * Deserializes a {@link BeanGraph} record from JSON text.
   *
   * @param json JSON text
   * @return the deserialized bean graph
   */
  public static BeanGraph fromJson(final String json) {
    return Serializers.json().deserialize(json, BeanGraph.class).unwrap();
  }

  /**
   * Writes the given bean graph record as UTF-8 JSON to {@code output}.
   *
   * @param graph the bean graph to write
   * @param output destination file path
   * @throws IOException if writing fails
   */
  public static void write(final BeanGraph graph, final Path output) throws IOException {
    write(graph, output, Serializers.json());
  }

  /**
   * Writes the given bean graph record as UTF-8 JSON to {@code output} using
   * the provided {@link JsonMapper}.
   *
   * @param graph the bean graph to write
   * @param output destination file path
   * @param mapper the JSON mapper to use
   * @throws IOException if writing fails
   */
  public static void write(final BeanGraph graph, final Path output, final JsonMapper mapper) throws IOException {
    final Path parent = output.getParent();
    if (parent != null) {
      Files.createDirectories(parent);
    }
    Files.writeString(output, toJson(graph, mapper) + "\n", StandardCharsets.UTF_8);
  }
}
