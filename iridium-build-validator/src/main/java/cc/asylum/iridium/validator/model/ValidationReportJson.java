package cc.asylum.iridium.validator.model;

import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.core.result.Unit;
import cc.asylum.iridium.serialization.Serializable;
import cc.asylum.iridium.serialization.Serializers;
import cc.asylum.iridium.serialization.ValueTarget;
import cc.asylum.iridium.serialization.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Serializes and writes {@link ValidationReport} instances using
 * {@code iridium-serialization} and {@link Result}.
 */
@Component
public final class ValidationReportJson {

  /**
   * Serializes the report to JSON.
   *
   * @param report the report to serialize
   * @return JSON string result
   */
  public Result<String, Exception> toJson(final ValidationReport report) {
    return this.toJson(report, Serializers.json());
  }

  /**
   * Serializes the report to JSON using the provided mapper.
   *
   * @param report the report to serialize
   * @param mapper the JSON mapper to use
   * @return JSON string result
   */
  public Result<String, Exception> toJson(final ValidationReport report, final JsonMapper mapper) {
    return mapper.serialize(new ValueTarget<>(ValidationReport.class, report, Serializable.Format.JSON));
  }

  /**
   * Deserializes a report from JSON text.
   *
   * @param json JSON text
   * @return parsed report result
   */
  public Result<ValidationReport, Exception> fromJson(final String json) {
    return Serializers.json().deserialize(json, ValidationReport.class);
  }

  /**
   * Writes the report as UTF-8 JSON to {@code output}.
   *
   * @param report report to write
   * @param output destination path
   * @return unit result capturing serialization or I/O failures
   */
  public Result<Unit, Exception> write(final ValidationReport report, final Path output) {
    return this.toJson(report).flatMap(json -> this.writeFile(output, json + "\n"));
  }

  private Result<Unit, Exception> writeFile(final Path output, final String content) {
    return Result.of(() -> {
      final Path parent = output.getParent();

      if (parent != null) {
        Files.createDirectories(parent);
      }

      Files.writeString(output, content, StandardCharsets.UTF_8);
      return Unit.INSTANCE;
    });
  }
}
