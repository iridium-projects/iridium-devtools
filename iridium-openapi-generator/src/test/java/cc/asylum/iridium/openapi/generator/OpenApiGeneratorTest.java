package cc.asylum.iridium.openapi.generator;

import cc.asylum.iridium.openapi.generator.config.ApiGrouping;
import cc.asylum.iridium.openapi.generator.config.GenerationMode;
import cc.asylum.iridium.openapi.generator.config.GeneratorConfig;
import cc.asylum.iridium.openapi.generator.emit.GenerationResult;
import cc.asylum.iridium.openapi.generator.emit.OpenApiGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class OpenApiGeneratorTest {

  private static final String SAMPLE_SPEC = """
      openapi: 3.0.3
      info:
        title: Sample API
        version: 1.0.0
      servers:
        - url: https://api.example.com
      tags:
        - name: Items
          description: Item operations.
      paths:
        /api/items:
          get:
            operationId: listItems
            summary: List items
            tags: [Items]
            parameters:
              - name: active
                in: query
                required: false
                schema:
                  type: boolean
              - name: limit
                in: query
                required: false
                schema:
                  type: integer
                  default: 25
              - name: X-Tenant
                in: header
                required: true
                schema:
                  type: string
              - name: session
                in: cookie
                required: false
                schema:
                  type: string
            responses:
              '200':
                description: Item list.
                content:
                  application/json:
                    schema:
                      $ref: '#/components/schemas/ItemList'
          post:
            operationId: createItem
            summary: Create item
            tags: [Items]
            x-iridium-blocking: true
            requestBody:
              required: true
              description: Item to create.
              content:
                application/json:
                  schema:
                    $ref: '#/components/schemas/CreateItem'
            responses:
              '201':
                description: Created.
                content:
                  application/json:
                    schema:
                      $ref: '#/components/schemas/Item'
              '400':
                description: Invalid input.
                content:
                  application/json:
                    schema:
                      $ref: '#/components/schemas/ApiError'
        /api/items/xml:
          get:
            operationId: listItemsXml
            tags: [Items]
            responses:
              '200':
                description: XML list.
                content:
                  application/xml:
                    schema:
                      $ref: '#/components/schemas/ItemList'
        /api/items/{id}:
          delete:
            operationId: deleteItem
            tags: [Items]
            parameters:
              - name: id
                in: path
                required: true
                schema:
                  type: integer
                  format: int64
            responses:
              '204':
                description: Deleted.
      components:
        schemas:
          ItemStatus:
            type: string
            enum: [OPEN, CLOSED]
          Item:
            type: object
            required: [id, name]
            properties:
              id:
                type: integer
                format: int64
              name:
                type: string
              status:
                $ref: '#/components/schemas/ItemStatus'
          ItemList:
            type: object
            required: [items, total]
            properties:
              items:
                type: array
                items:
                  $ref: '#/components/schemas/Item'
              total:
                type: integer
          CreateItem:
            type: object
            required: [name, email]
            properties:
              name:
                type: string
                minLength: 2
                maxLength: 80
                x-iridium-escape-html: true
              email:
                type: string
                format: email
              code:
                type: string
                pattern: '^[A-Z]+$'
          ApiError:
            type: object
            required: [status, message]
            properties:
              status:
                type: integer
              message:
                type: string
      """;

  @TempDir
  Path tempDir;

  @Test
  void generatesServerInterfacesModelsValidationOpenApiAndBlockingAnnotations() throws IOException {
    final Path spec = writeSpec();
    final Path outDir = tempDir.resolve("out-server");
    final GeneratorConfig config = GeneratorConfig.from(
        spec, outDir, "com.example.gen", null, null,
        GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, true, false);

    final GenerationResult result = OpenApiGenerator.generate(config);
    assertEquals(1, result.serverInterfaces());
    assertEquals(0, result.clientInterfaces());
    assertEquals(5, result.models());

    final String apiCode = read(outDir, "com/example/gen/api/ItemsApi.java");
    assertGeneratedAnnotation(apiCode);
    assertTrue(apiCode.contains("@OpenApiTag("));
    assertTrue(apiCode.contains("@RestController(\"/api/items\")"));
    assertTrue(apiCode.contains("@OpenApi("));
    assertTrue(apiCode.contains("@GET"));
    assertTrue(apiCode.contains("@POST"));
    assertTrue(apiCode.contains("@Blocking"));
    assertTrue(apiCode.contains("@Produces(ResponseType.XML)"));
    assertTrue(apiCode.contains("@RequestParam("));
    assertTrue(apiCode.contains("defaultValue = \"25\""));
    assertTrue(apiCode.contains("@RequestHeader("));
    assertTrue(apiCode.contains("@CookieValue("));
    assertTrue(apiCode.contains("@PathVariable(\"id\")"));
    assertTrue(apiCode.contains("@Valid"));
    assertTrue(apiCode.contains("@RequestBody"));
    assertTrue(apiCode.contains("Response<ItemList> listItems("));
    assertTrue(apiCode.contains("Optional<Boolean> active"));
    assertTrue(apiCode.contains("int limit"));
    assertTrue(apiCode.contains("Response<?> createItem("));
    assertTrue(apiCode.contains("Response<Void> deleteItem("));

    final String itemListCode = read(outDir, "com/example/gen/model/ItemList.java");
    assertGeneratedAnnotation(itemListCode);
    assertTrue(itemListCode.contains("Serializable.Format.JSON"));
    assertTrue(itemListCode.contains("Serializable.Format.XML"));

    final String itemCode = read(outDir, "com/example/gen/model/Item.java");
    assertGeneratedAnnotation(itemCode);
    assertTrue(itemCode.contains("Serializable.Format.XML"));

    final String createCode = read(outDir, "com/example/gen/model/CreateItem.java");
    assertGeneratedAnnotation(createCode);
    assertTrue(createCode.contains("@EscapeHtml"));
    assertTrue(createCode.contains("@NotBlank"));
    assertTrue(createCode.contains("@Size("));
    assertTrue(createCode.contains("@Email"));
    assertTrue(createCode.contains("@Pattern("));

    final String errorCode = read(outDir, "com/example/gen/model/ApiError.java");
    assertGeneratedAnnotation(errorCode);
    assertFalse(errorCode.contains("Format.XML"));

    final String statusCode = read(outDir, "com/example/gen/model/ItemStatus.java");
    assertGeneratedAnnotation(statusCode);
    assertTrue(statusCode.contains("enum ItemStatus"));
    assertTrue(statusCode.contains("OPEN"));
    assertTrue(statusCode.contains("CLOSED"));
  }

  @Test
  void supportsGlobalBlockingAndClientGenerationModes() throws IOException {
    final Path spec = writeSpec();
    final Path outDir = tempDir.resolve("out-both");
    final GeneratorConfig config = GeneratorConfig.from(
        spec, outDir, "com.example.both", null, null,
        GenerationMode.BOTH, ApiGrouping.SINGLE, "Service", false, false, false, true);

    final GenerationResult result = OpenApiGenerator.generate(config);
    assertEquals(1, result.serverInterfaces());
    assertEquals(1, result.clientInterfaces());
    assertEquals(0, result.models());

    final String serverCode = read(outDir, "com/example/both/api/DefaultService.java");
    assertGeneratedAnnotation(serverCode);
    assertTrue(serverCode.contains("@Blocking"));
    assertFalse(serverCode.contains("@OpenApi("));
    assertFalse(serverCode.contains("@Valid"));

    final String clientCode = read(outDir, "com/example/both/api/DefaultServiceClient.java");
    assertGeneratedAnnotation(clientCode);
    assertTrue(clientCode.contains("@HttpClient("));
    assertTrue(clientCode.contains("https://api.example.com"));
    assertTrue(clientCode.contains("@RequestMapping("));
    assertTrue(clientCode.contains("RequestMethod.POST"));
  }

  @Test
  void groupsByPathSegmentWhenRequested() throws IOException {
    final Path spec = writeSpec();
    final Path outDir = tempDir.resolve("out-path");
    final GeneratorConfig config = GeneratorConfig.from(
        spec, outDir, "com.example.path", null, null,
        GenerationMode.SERVER, ApiGrouping.PATH, "Api", false, false, false, false);

    final GenerationResult result = OpenApiGenerator.generate(config);
    assertEquals(1, result.serverInterfaces());
    assertTrue(Files.exists(outDir.resolve("com/example/path/api/ApiApi.java")));
  }

  private Path writeSpec() throws IOException {
    final Path file = tempDir.resolve("sample-api.yaml");
    Files.writeString(file, SAMPLE_SPEC, StandardCharsets.UTF_8);
    return file;
  }

  private static void assertGeneratedAnnotation(final String source) {
    assertTrue(source.contains("import cc.asylum.iridium.codegen.Generated;"));
    assertTrue(source.contains("@Generated("));
    assertTrue(source.contains("author = \"iridium-openapi-generator\""));
    assertTrue(source.contains("date = \""));
  }

  private static String read(final Path root, final String relative) throws IOException {
    return Files.readString(root.resolve(relative), StandardCharsets.UTF_8);
  }
}
