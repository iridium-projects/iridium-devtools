package cc.asylum.iridium.openapi.generator.parse;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class JavaIdentifiersTest {

  @Test
  void convertsPascalAndCamelCase() {
    assertEquals("TaskListResponse", JavaIdentifiers.toPascalCase("task-list_response"));
    assertEquals("listTasksXml", JavaIdentifiers.toCamelCase("list_tasks-xml"));
    assertEquals("class_", JavaIdentifiers.sanitize("class"));
    assertEquals("_123Value", JavaIdentifiers.toPascalCase("123-value"));
  }

  @Test
  void convertsEnumConstantsAndRefs() {
    assertEquals("HIGH_PRIORITY", JavaIdentifiers.toEnumConstant("high-priority"));
    assertEquals("_404_NOT_FOUND", JavaIdentifiers.toEnumConstant("404 not found"));
    assertEquals("Task", JavaIdentifiers.refSimpleName("#/components/schemas/Task"));
  }
}
