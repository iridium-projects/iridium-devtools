package io.iridium4j.openapi.generator;

import com.sun.net.httpserver.HttpServer;
import io.iridium4j.openapi.generator.cli.OpenApiGeneratorCommand;
import io.iridium4j.openapi.generator.config.ApiGrouping;
import io.iridium4j.openapi.generator.config.GenerationMode;
import io.iridium4j.openapi.generator.config.GeneratorConfig;
import io.iridium4j.openapi.generator.emit.GenerationResult;
import io.iridium4j.openapi.generator.emit.OpenApiGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
    assertTrue(clientCode.contains("@RequestParam("));
    assertTrue(clientCode.contains("@RequestHeader("));
    assertTrue(clientCode.contains("@CookieValue("));
    assertTrue(clientCode.contains("@PathVariable(\"id\")"));
    assertTrue(clientCode.contains("@RequestBody"));
    assertTrue(clientCode.contains("ItemList listItems("));
    assertTrue(clientCode.contains("Item createItem("));
    assertTrue(clientCode.contains("void deleteItem("));
    assertFalse(clientCode.contains("Response<"));
    assertFalse(clientCode.contains("io.iridium4j.web.response.Response"));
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

  @Test
  void blocksRemoteHttpRefByDefaultWithoutContactingServer() throws IOException {
    final AtomicInteger hits = new AtomicInteger();
    final HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/shared.yaml", exchange -> {
      hits.incrementAndGet();
      final byte[] body = "components:\n  schemas:\n    RemoteItem:\n      type: object\n      properties:\n        id:\n          type: string\n"
          .getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(200, body.length);
      exchange.getResponseBody().write(body);
      exchange.close();
    });
    server.start();
    try {
      final int port = server.getAddress().getPort();
      final Path spec = writeYaml("remote-blocked.yaml", """
          openapi: 3.0.3
          info:
            title: Remote Ref API
            version: 1.0.0
          paths:
            /items:
              get:
                operationId: getItem
                responses:
                  '200':
                    description: OK
                    content:
                      application/json:
                        schema:
                          $ref: 'http://127.0.0.1:%d/shared.yaml#/components/schemas/RemoteItem'
          """.formatted(port));

      final GeneratorConfig config = GeneratorConfig.from(
          spec, tempDir.resolve("out-remote-blocked"), "com.example.remote", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false);

      assertThrows(IllegalArgumentException.class, () -> OpenApiGenerator.generate(config));
      assertEquals(0, hits.get(), "Blocked remote host must never be contacted");
    } finally {
      server.stop(0);
    }
  }

  @Test
  void allowsExplicitlyAllowListedRemoteHostAndBlocksEscapingRedirect() throws IOException {
    final AtomicInteger secretHits = new AtomicInteger();
    final HttpServer secretServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    secretServer.createContext("/secret.yaml", exchange -> {
      secretHits.incrementAndGet();
      final byte[] body = "components:\n  schemas:\n    Secret:\n      type: object\n      properties:\n        token:\n          type: string\n"
          .getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(200, body.length);
      exchange.getResponseBody().write(body);
      exchange.close();
    });
    secretServer.start();

    final HttpServer allowedServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    final int secretPort = secretServer.getAddress().getPort();
    allowedServer.createContext("/shared.yaml", exchange -> {
      final byte[] body = """
          components:
            schemas:
              RemoteItem:
                type: object
                properties:
                  id:
                    type: string
          """.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", "application/yaml");
      exchange.sendResponseHeaders(200, body.length);
      exchange.getResponseBody().write(body);
      exchange.close();
    });
    allowedServer.createContext("/redirect.yaml", exchange -> {
      exchange.getResponseHeaders().set("Location", "http://127.0.0.1:" + secretPort + "/secret.yaml");
      exchange.sendResponseHeaders(302, -1);
      exchange.close();
    });
    allowedServer.start();

    try {
      final int allowedPort = allowedServer.getAddress().getPort();
      final List<String> allowList = List.of("127.0.0.1:" + allowedPort);

      final Path allowedSpec = writeYaml("remote-allowed.yaml", """
          openapi: 3.0.3
          info:
            title: Allowed Remote API
            version: 1.0.0
          paths:
            /items:
              get:
                operationId: getRemoteItem
                responses:
                  '200':
                    description: OK
                    content:
                      application/json:
                        schema:
                          $ref: 'http://127.0.0.1:%d/shared.yaml#/components/schemas/RemoteItem'
          """.formatted(allowedPort));

      final Path outAllowed = tempDir.resolve("out-remote-allowed");
      final GeneratorConfig allowedConfig = GeneratorConfig.from(
          allowedSpec, outAllowed, "com.example.allow", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false,
          allowList, Duration.ofSeconds(5));
      final GenerationResult result = OpenApiGenerator.generate(allowedConfig);
      assertEquals(1, result.serverInterfaces());
      assertTrue(Files.exists(outAllowed.resolve("com/example/allow/model/RemoteItem.java")));

      final Path redirectSpec = writeYaml("remote-redirect.yaml", """
          openapi: 3.0.3
          info:
            title: Redirecting Remote API
            version: 1.0.0
          paths:
            /secret:
              get:
                operationId: getSecret
                responses:
                  '200':
                    description: OK
                    content:
                      application/json:
                        schema:
                          $ref: 'http://127.0.0.1:%d/redirect.yaml#/components/schemas/Secret'
          """.formatted(allowedPort));

      final GeneratorConfig redirectConfig = GeneratorConfig.from(
          redirectSpec, tempDir.resolve("out-remote-redirect"), "com.example.redirect", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false,
          allowList, Duration.ofSeconds(5));

      assertThrows(IllegalArgumentException.class, () -> OpenApiGenerator.generate(redirectConfig));
      assertEquals(0, secretHits.get(), "Redirect target outside allow-list must not be contacted");
    } finally {
      allowedServer.stop(0);
      secretServer.stop(0);
    }
  }

  @Test
  void confinesLocalRefsToSpecFolderAndBlocksTraversalAndSymlinksInOas30And31() throws IOException {
    final Path outsideFile = tempDir.resolve("outside.yaml");
    Files.writeString(outsideFile, """
        components:
          schemas:
            Secret:
              type: object
              properties:
                value:
                  type: string
        """, StandardCharsets.UTF_8);

    final Path specDir = tempDir.resolve("spec-root");
    final Path subDir = specDir.resolve("sub");
    Files.createDirectories(subDir);
    Files.writeString(subDir.resolve("shared.yaml"), """
        components:
          schemas:
            SharedItem:
              type: object
              properties:
                name:
                  type: string
        """, StandardCharsets.UTF_8);

    final Path symlinkRef = specDir.resolve("escape-link.yaml");
    Files.createSymbolicLink(symlinkRef, outsideFile);

    for (final String version : List.of("3.0.3", "3.1.0")) {
      final String tag = version.replace('.', '_');

      // In-folder relative ref succeeds
      final Path inFolderSpec = specDir.resolve("in-folder-" + tag + ".yaml");
      Files.writeString(inFolderSpec, """
          openapi: %s
          info:
            title: Local In-Folder API
            version: 1.0.0
          paths:
            /shared:
              get:
                operationId: getShared
                responses:
                  '200':
                    description: OK
                    content:
                      application/json:
                        schema:
                          $ref: './sub/shared.yaml#/components/schemas/SharedItem'
          """.formatted(version), StandardCharsets.UTF_8);

      final Path outOk = tempDir.resolve("out-in-folder-" + tag);
      final GeneratorConfig okConfig = GeneratorConfig.from(
          inFolderSpec, outOk, "com.example.local" + tag, null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false);
      final GenerationResult okResult = OpenApiGenerator.generate(okConfig);
      assertEquals(1, okResult.serverInterfaces());
      assertTrue(read(outOk, "com/example/local" + tag + "/api/DefaultApi.java").contains("getShared("));
      if (version.startsWith("3.0")) {
        assertTrue(Files.exists(outOk.resolve("com/example/local" + tag + "/model/SharedItem.java")));
      }

      // Absolute file path blocked
      final Path absoluteSpec = specDir.resolve("absolute-" + tag + ".yaml");
      Files.writeString(absoluteSpec, """
          openapi: %s
          info:
            title: Absolute Ref API
            version: 1.0.0
          paths:
            /secret:
              get:
                operationId: getSecret
                responses:
                  '200':
                    description: OK
                    content:
                      application/json:
                        schema:
                          $ref: 'file:///etc/hostname'
          """.formatted(version), StandardCharsets.UTF_8);
      assertThrows(IllegalArgumentException.class, () -> OpenApiGenerator.generate(GeneratorConfig.from(
          absoluteSpec, tempDir.resolve("out-abs-" + tag), "com.example.abs", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false)));

      // ../ traversal blocked
      final Path traversalSpec = specDir.resolve("traversal-" + tag + ".yaml");
      Files.writeString(traversalSpec, """
          openapi: %s
          info:
            title: Traversal API
            version: 1.0.0
          paths:
            /secret:
              get:
                operationId: getSecret
                responses:
                  '200':
                    description: OK
                    content:
                      application/json:
                        schema:
                          $ref: '../outside.yaml#/components/schemas/Secret'
          """.formatted(version), StandardCharsets.UTF_8);
      assertThrows(IllegalArgumentException.class, () -> OpenApiGenerator.generate(GeneratorConfig.from(
          traversalSpec, tempDir.resolve("out-traversal-" + tag), "com.example.t", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false)));

      // Symlink escaping specDir blocked
      final Path symlinkSpec = specDir.resolve("symlink-" + tag + ".yaml");
      Files.writeString(symlinkSpec, """
          openapi: %s
          info:
            title: Symlink API
            version: 1.0.0
          paths:
            /secret:
              get:
                operationId: getSecret
                responses:
                  '200':
                    description: OK
                    content:
                      application/json:
                        schema:
                          $ref: './escape-link.yaml#/components/schemas/Secret'
          """.formatted(version), StandardCharsets.UTF_8);
      assertThrows(IllegalArgumentException.class, () -> OpenApiGenerator.generate(GeneratorConfig.from(
          symlinkSpec, tempDir.resolve("out-symlink-" + tag), "com.example.s", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false)));

      // Disallowed URI scheme blocked
      final Path schemeSpec = specDir.resolve("scheme-" + tag + ".yaml");
      Files.writeString(schemeSpec, """
          openapi: %s
          info:
            title: Scheme API
            version: 1.0.0
          paths:
            /secret:
              get:
                operationId: getSecret
                responses:
                  '200':
                    description: OK
                    content:
                      application/json:
                        schema:
                          $ref: 'classpath:/secret.yaml#/components/schemas/Secret'
          """.formatted(version), StandardCharsets.UTF_8);
      assertThrows(IllegalArgumentException.class, () -> OpenApiGenerator.generate(GeneratorConfig.from(
          schemeSpec, tempDir.resolve("out-scheme-" + tag), "com.example.c", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false)));
    }
  }

  @Test
  void failsFastOnBrokenPathSchemaAndParameterRefs() throws IOException {
    for (final String version : List.of("3.0.3", "3.1.0")) {
      final String tag = version.replace('.', '_');

      final Path brokenExternalPath = writeYaml("broken-ext-path-" + tag + ".yaml", """
          openapi: %s
          info:
            title: Broken Path API
            version: 1.0.0
          paths:
            /orders:
              $ref: './missing.yaml#/paths/~1orders'
          """.formatted(version));
      assertThrows(IllegalArgumentException.class, () -> OpenApiGenerator.generate(GeneratorConfig.from(
          brokenExternalPath, tempDir.resolve("out-bp-" + tag), "com.example.bp", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false)));

      final Path brokenSchema = writeYaml("broken-schema-" + tag + ".yaml", """
          openapi: %s
          info:
            title: Broken Schema API
            version: 1.0.0
          paths:
            /items:
              get:
                operationId: getItem
                responses:
                  '200':
                    description: OK
                    content:
                      application/json:
                        schema:
                          $ref: '#/components/schemas/MissingModel'
          """.formatted(version));
      assertThrows(IllegalArgumentException.class, () -> OpenApiGenerator.generate(GeneratorConfig.from(
          brokenSchema, tempDir.resolve("out-bs-" + tag), "com.example.bs", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false)));

      final Path brokenParam = writeYaml("broken-param-" + tag + ".yaml", """
          openapi: %s
          info:
            title: Broken Param API
            version: 1.0.0
          paths:
            /items:
              get:
                operationId: getItem
                parameters:
                  - $ref: '#/components/parameters/MissingParam'
                responses:
                  '204':
                    description: No Content
          """.formatted(version));
      assertThrows(IllegalArgumentException.class, () -> OpenApiGenerator.generate(GeneratorConfig.from(
          brokenParam, tempDir.resolve("out-bparam-" + tag), "com.example.bparam", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false)));
    }
  }

  @Test
  void enforcesDownloadTimeoutAgainstSilentServerSocket() throws IOException {
    final List<Socket> acceptedSockets = new CopyOnWriteArrayList<>();
    try (ServerSocket silentServer = new ServerSocket(0)) {
      final int port = silentServer.getLocalPort();
      final Thread acceptThread = new Thread(() -> {
        while (!silentServer.isClosed()) {
          try {
            acceptedSockets.add(silentServer.accept());
          } catch (final IOException ignored) {
            break;
          }
        }
      }, "silent-test-server");
      acceptThread.setDaemon(true);
      acceptThread.start();

      final Path spec = writeYaml("silent-host.yaml", """
          openapi: 3.0.3
          info:
            title: Silent Host API
            version: 1.0.0
          paths:
            /items:
              get:
                operationId: getItem
                responses:
                  '200':
                    description: OK
                    content:
                      application/json:
                        schema:
                          $ref: 'http://127.0.0.1:%d/never-responds.yaml#/components/schemas/Item'
          """.formatted(port));

      final GeneratorConfig config = GeneratorConfig.from(
          spec, tempDir.resolve("out-timeout"), "com.example.timeout", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false,
          List.of("127.0.0.1:" + port), Duration.ofSeconds(1));

      final long startNanos = System.nanoTime();
      assertThrows(IllegalStateException.class, () -> OpenApiGenerator.generate(config));
      final long elapsedMillis = Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
      assertTrue(elapsedMillis < 4000, () -> "Expected timeout within ~1-2s, took " + elapsedMillis + "ms");
    } finally {
      for (final Socket socket : acceptedSockets) {
        try {
          socket.close();
        } catch (final IOException ignored) {
          // Best-effort cleanup
        }
      }
    }
  }

  @Test
  void resolvesReusableComponentRequestBodiesResponsesAndXmlAndRejectsCycles() throws IOException {
    final Path spec = writeYaml("reusable-components.yaml", """
        openapi: 3.0.3
        info:
          title: Reusable Components API
          version: 1.0.0
        paths:
          /items:
            post:
              operationId: createReusableItem
              tags: [Items]
              requestBody:
                $ref: '#/components/requestBodies/CreateItemBody'
              responses:
                '201':
                  $ref: '#/components/responses/ItemCreatedResponse'
          /items/xml:
            post:
              operationId: createXmlItem
              tags: [Items]
              requestBody:
                $ref: '#/components/requestBodies/XmlItemBody'
              responses:
                '200':
                  $ref: '#/components/responses/XmlItemResponse'
        components:
          requestBodies:
            CreateItemBody:
              required: true
              description: Item creation payload
              content:
                application/json:
                  schema:
                    $ref: '#/components/schemas/CreateItemInput'
            XmlItemBody:
              required: true
              content:
                application/xml:
                  schema:
                    $ref: '#/components/schemas/XmlPayload'
          responses:
            ItemCreatedResponse:
              description: Created item
              content:
                application/json:
                  schema:
                    $ref: '#/components/schemas/CreatedItem'
            XmlItemResponse:
              description: XML response
              content:
                application/xml:
                  schema:
                    $ref: '#/components/schemas/XmlPayload'
          schemas:
            CreateItemInput:
              type: object
              required: [name]
              properties:
                name:
                  type: string
            CreatedItem:
              type: object
              required: [id]
              properties:
                id:
                  type: string
            XmlPayload:
              type: object
              required: [label]
              properties:
                label:
                  type: string
        """);

    final Path outDir = tempDir.resolve("out-reusable");
    final GeneratorConfig config = GeneratorConfig.from(
        spec, outDir, "com.example.reuse", null, null,
        GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false);
    OpenApiGenerator.generate(config);

    final String apiCode = read(outDir, "com/example/reuse/api/ItemsApi.java");
    assertTrue(apiCode.contains("@Valid"));
    assertTrue(apiCode.contains("@RequestBody"));
    assertTrue(apiCode.contains("CreateItemInput body"));
    assertTrue(apiCode.contains("Response<CreatedItem> createReusableItem("));
    assertTrue(apiCode.contains("@Produces(ResponseType.XML)"));

    final String xmlPayloadCode = read(outDir, "com/example/reuse/model/XmlPayload.java");
    assertTrue(xmlPayloadCode.contains("Serializable.Format.XML"));

    // Cyclic component requestBody $ref must fail fast (no StackOverflowError)
    final Path cyclicSpec = writeYaml("cyclic-request-body.yaml", """
        openapi: 3.0.3
        info:
          title: Cyclic Body API
          version: 1.0.0
        paths:
          /items:
            post:
              operationId: createCyclic
              requestBody:
                $ref: '#/components/requestBodies/BodyA'
              responses:
                '204':
                  description: Done
        components:
          requestBodies:
            BodyA:
              $ref: '#/components/requestBodies/BodyB'
            BodyB:
              $ref: '#/components/requestBodies/BodyA'
        """);
    assertThrows(IllegalArgumentException.class, () -> OpenApiGenerator.generate(GeneratorConfig.from(
        cyclicSpec, tempDir.resolve("out-cyclic"), "com.example.cyclic", null, null,
        GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false)));
  }

  @Test
  void cliAcceptsAllowRemoteHostAndDownloadTimeoutOptions() throws IOException {
    final Path spec = writeSpec();
    final Path outDir = tempDir.resolve("out-cli");
    final int exitCode = new CommandLine(new OpenApiGeneratorCommand()).execute(
        "--spec", spec.toString(),
        "--output", outDir.toString(),
        "--base-package", "com.example.cli",
        "--allow-remote-host", "specs.example.com",
        "--download-timeout-seconds", "10");
    assertEquals(0, exitCode);
    assertTrue(Files.exists(outDir.resolve("com/example/cli/api/ItemsApi.java")));
  }

  @Test
  void rejectsFractionalAndOutOfRangeNumericBoundsWhenValidationEnabled() throws IOException {
    final List<String> invalidSchemas = List.of(
        """
            price:
              type: number
              format: double
              minimum: 0.01
        """,
        """
            discount:
              type: number
              format: double
              maximum: 0.5
        """,
        """
            hugeId:
              type: integer
              format: int64
              maximum: 18446744073709551615
        """,
        """
            overflowInt:
              type: integer
              format: int32
              maximum: 3000000000
        """);

    int idx = 0;
    for (final String propertyYaml : invalidSchemas) {
      final int current = idx++;
      final Path spec = writeYaml("bad-bound-" + current + ".yaml", """
          openapi: 3.0.3
          info:
            title: Bound Test
            version: 1.0.0
          paths: {}
          components:
            schemas:
              Payload:
                type: object
                properties:
          """ + propertyYaml.indent(8));

      assertThrows(IllegalArgumentException.class, () -> OpenApiGenerator.generate(GeneratorConfig.from(
          spec, tempDir.resolve("out-bad-bound-" + current), "com.example.bounds", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false)),
          () -> "Expected IllegalArgumentException for:\n" + propertyYaml);

      // Generation succeeds when validation is disabled
      final GenerationResult disabled = OpenApiGenerator.generate(GeneratorConfig.from(
          spec, tempDir.resolve("out-bad-bound-noval-" + current), "com.example.bounds", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, false, false, false));
      assertEquals(1, disabled.models());
    }
  }

  @Test
  void emitsExactZeroSignAndExclusiveIntegerBoundsInOas30And31() throws IOException {
    final Path spec30 = writeYaml("bounds-30.yaml", """
        openapi: 3.0.3
        info:
          title: Exact Bounds 3.0
          version: 1.0.0
        paths: {}
        components:
          schemas:
            Limits:
              type: object
              properties:
                positiveAmount:
                  type: number
                  format: double
                  minimum: 0
                  exclusiveMinimum: true
                nonNegativeAmount:
                  type: number
                  format: double
                  minimum: 0
                negativeDelta:
                  type: number
                  format: double
                  maximum: 0
                  exclusiveMaximum: true
                nonPositiveDelta:
                  type: number
                  format: double
                  maximum: 0
                strictInt:
                  type: integer
                  minimum: 0
                  exclusiveMinimum: true
                  maximum: 10
                  exclusiveMaximum: true
        """);

    final Path out30 = tempDir.resolve("out-bounds-30");
    OpenApiGenerator.generate(GeneratorConfig.from(
        spec30, out30, "com.example.b30", null, null,
        GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false));
    final String code30 = read(out30, "com/example/b30/model/Limits.java");
    assertTrue(code30.contains("@Positive"));
    assertTrue(code30.contains("@PositiveOrZero"));
    assertTrue(code30.contains("@Negative"));
    assertTrue(code30.contains("@NegativeOrZero"));
    assertTrue(code30.contains("@Min(1L)") || code30.contains("@Min(1)"));
    assertTrue(code30.contains("@Max(9L)") || code30.contains("@Max(9)"));

    final Path spec31 = writeYaml("bounds-31.yaml", """
        openapi: 3.1.0
        info:
          title: Exact Bounds 3.1
          version: 1.0.0
        paths: {}
        components:
          schemas:
            Limits31:
              type: object
              properties:
                positiveOnly:
                  type: number
                  exclusiveMinimum: 0
                negativeOnly:
                  type: number
                  exclusiveMaximum: 0
        """);

    final Path out31 = tempDir.resolve("out-bounds-31");
    OpenApiGenerator.generate(GeneratorConfig.from(
        spec31, out31, "com.example.b31", null, null,
        GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false));
    final String code31 = read(out31, "com/example/b31/model/Limits31.java");
    assertTrue(code31.contains("@Positive"));
    assertTrue(code31.contains("@Negative"));
  }

  @Test
  void boxesRequiredScalarPropertiesWithNotNullWhenValidationEnabled() throws IOException {
    final Path spec = writeYaml("required-scalars.yaml", """
        openapi: 3.0.3
        info:
          title: Required Scalars
          version: 1.0.0
        paths: {}
        components:
          schemas:
            Flags:
              type: object
              required: [count, id, ratio, active]
              properties:
                count:
                  type: integer
                id:
                  type: integer
                  format: int64
                ratio:
                  type: number
                  format: double
                active:
                  type: boolean
                optionalCount:
                  type: integer
        """);

    final Path outValidated = tempDir.resolve("out-req-val");
    OpenApiGenerator.generate(GeneratorConfig.from(
        spec, outValidated, "com.example.req", null, null,
        GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false));
    final String validated = read(outValidated, "com/example/req/model/Flags.java");
    assertTrue(validated.contains("@NotNull"));
    assertTrue(validated.contains("Integer count"));
    assertTrue(validated.contains("Long id"));
    assertTrue(validated.contains("Double ratio"));
    assertTrue(validated.contains("Boolean active"));
    assertTrue(validated.contains("Integer optionalCount"));
    assertFalse(validated.contains("int count"));
    assertFalse(validated.contains("boolean active"));

    final Path outUnvalidated = tempDir.resolve("out-req-noval");
    OpenApiGenerator.generate(GeneratorConfig.from(
        spec, outUnvalidated, "com.example.reqno", null, null,
        GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, false, false, false));
    final String unvalidated = read(outUnvalidated, "com/example/reqno/model/Flags.java");
    assertTrue(unvalidated.contains("int count"));
    assertTrue(unvalidated.contains("long id"));
    assertTrue(unvalidated.contains("double ratio"));
    assertTrue(unvalidated.contains("boolean active"));
    assertTrue(unvalidated.contains("Integer optionalCount"));
  }

  @Test
  void emitsJsonAndXmlPropertyAnnotationsAndRejectsJavaNameCollisions() throws IOException {
    final Path spec = writeYaml("property-names.yaml", """
        openapi: 3.0.3
        info:
          title: Property Names API
          version: 1.0.0
        paths:
          /xml:
            get:
              operationId: getXml
              responses:
                '200':
                  description: OK
                  content:
                    application/xml:
                      schema:
                        $ref: '#/components/schemas/XmlUser'
        components:
          schemas:
            JsonUser:
              type: object
              properties:
                display_name:
                  type: string
                normalName:
                  type: string
            XmlUser:
              type: object
              properties:
                display_name:
                  type: string
        """);

    final Path outDir = tempDir.resolve("out-propnames");
    OpenApiGenerator.generate(GeneratorConfig.from(
        spec, outDir, "com.example.names", null, null,
        GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false));

    final String jsonUser = read(outDir, "com/example/names/model/JsonUser.java");
    assertTrue(jsonUser.contains("import io.avaje.jsonb.Json;"));
    assertTrue(jsonUser.contains("@Json.Property(\"display_name\")"));
    assertTrue(jsonUser.contains("String displayName"));
    assertFalse(jsonUser.contains("@JsonProperty("));
    assertFalse(jsonUser.contains("@Json.Property(\"normalName\")"));

    final String xmlUser = read(outDir, "com/example/names/model/XmlUser.java");
    assertTrue(xmlUser.contains("@Json.Property(\"display_name\")"));
    assertTrue(xmlUser.contains("@JsonProperty(\"display_name\")"));

    final Path collidingSpec = writeYaml("colliding-names.yaml", """
        openapi: 3.0.3
        info:
          title: Colliding Names
          version: 1.0.0
        paths: {}
        components:
          schemas:
            Broken:
              type: object
              properties:
                display_name:
                  type: string
                displayName:
                  type: string
        """);
    assertThrows(IllegalArgumentException.class, () -> OpenApiGenerator.generate(GeneratorConfig.from(
        collidingSpec, tempDir.resolve("out-colliding"), "com.example.col", null, null,
        GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false)));
  }

  @Test
  void flattensInlineAndNestedObjectSchemasIntoValidatedRecords() throws IOException {
    final Path spec = writeYaml("inline-objects.yaml", """
        openapi: 3.0.3
        info:
          title: Inline Models API
          version: 1.0.0
        paths:
          /orders:
            post:
              operationId: createOrder
              tags: [Orders]
              requestBody:
                required: true
                content:
                  application/json:
                    schema:
                      type: object
                      required: [quantity, shipping]
                      properties:
                        quantity:
                          type: integer
                          minimum: 1
                        shipping:
                          type: object
                          required: [zip]
                          properties:
                            zip:
                              type: string
                              pattern: '^[0-9]{5}$'
              responses:
                '204':
                  description: Created
        """);

    final Path outDir = tempDir.resolve("out-inline");
    final GenerationResult result = OpenApiGenerator.generate(GeneratorConfig.from(
        spec, outDir, "com.example.inline", null, null,
        GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false));

    assertEquals(1, result.serverInterfaces());
    assertTrue(result.models() >= 2, () -> "Expected inline request and nested object models, got " + result.models());

    final List<String> modelSources = new ArrayList<>();
    try (Stream<Path> files = Files.list(outDir.resolve("com/example/inline/model"))) {
      for (final Path file : files.toList()) {
        modelSources.add(Files.readString(file, StandardCharsets.UTF_8));
      }
    }
    assertTrue(modelSources.stream().anyMatch(src -> src.contains("@NotNull") && src.contains("Integer quantity") && src.contains("@Min(")));
    assertTrue(modelSources.stream().anyMatch(src -> src.contains("@Pattern(") && src.contains("String zip")));
  }

  @Test
  void rejectsParameterConstraintsAndUnrepresentableSchemaConstraintsWhenValidationEnabled() throws IOException {
    final Path paramSpec = writeYaml("param-constraint.yaml", """
        openapi: 3.0.3
        info:
          title: Param Constraint API
          version: 1.0.0
        paths:
          /items/{code}:
            get:
              operationId: getByCode
              parameters:
                - name: code
                  in: path
                  required: true
                  schema:
                    type: string
                    pattern: '^[A-Z]+$'
                - name: limit
                  in: query
                  schema:
                    type: integer
                    maximum: 100
              responses:
                '204':
                  description: OK
        """);
    assertThrows(IllegalArgumentException.class, () -> OpenApiGenerator.generate(GeneratorConfig.from(
        paramSpec, tempDir.resolve("out-param-val"), "com.example.pv", null, null,
        GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false)));
    assertEquals(1, OpenApiGenerator.generate(GeneratorConfig.from(
        paramSpec, tempDir.resolve("out-param-noval"), "com.example.pnv", null, null,
        GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, false, false, false)).serverInterfaces());

    final List<String> unsupportedSchemas = List.of(
        """
            step:
              type: integer
              multipleOf: 5
        """,
        """
            fixed:
              type: string
              const: ONLY_THIS
        """,
        """
            priority:
              type: integer
              enum: [1, 2, 3]
        """,
        """
            tags:
              type: array
              items:
                type: string
                pattern: '^[a-z]+$'
        """);

    int idx = 0;
    for (final String prop : unsupportedSchemas) {
      final int current = idx++;
      final String oasVersion = prop.contains("const:") ? "3.1.0" : "3.0.3";
      final Path spec = writeYaml("unsupported-" + current + ".yaml", """
          openapi: %s
          info:
            title: Unsupported Constraint API
            version: 1.0.0
          paths: {}
          components:
            schemas:
              Model:
                type: object
                properties:
          """.formatted(oasVersion) + prop.indent(8));

      assertThrows(IllegalArgumentException.class, () -> OpenApiGenerator.generate(GeneratorConfig.from(
          spec, tempDir.resolve("out-unsup-" + current), "com.example.u", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false)),
          () -> "Expected IllegalArgumentException for:\n" + prop);
      assertEquals(1, OpenApiGenerator.generate(GeneratorConfig.from(
          spec, tempDir.resolve("out-unsup-noval-" + current), "com.example.unv", null, null,
          GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, false, false, false)).models());
    }

    // Structural keywords warn but do not fail generation
    final Path warnOnlySpec = writeYaml("structural-warn.yaml", """
        openapi: 3.0.3
        info:
          title: Structural Warn API
          version: 1.0.0
        paths: {}
        components:
          schemas:
            StrictObj:
              type: object
              additionalProperties: false
              minProperties: 1
              properties:
                id:
                  type: string
                  readOnly: true
        """);
    assertEquals(1, OpenApiGenerator.generate(GeneratorConfig.from(
        warnOnlySpec, tempDir.resolve("out-warn"), "com.example.warn", null, null,
        GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false)).models());
  }

  @Test
  void escapesJavadocBreakoutPayloadsAndCompilesSafelyWithZeroInjectedTypes() throws IOException {
    final String asteriskPayload = "Innocent */ public class InjectedAsterisk { static { throw new Error(); } } /*";
    final String unicodePayload = "Innocent \\u002a\\u002f public class InjectedUnicode { static { throw new Error(); } } /*";
    final Path spec = writeYaml("javadoc-injection.yaml", """
        openapi: 3.0.3
        info:
          title: Injection Test
          version: 1.0.0
        tags:
          - name: Secure
            description: "%s"
        paths:
          /secure:
            get:
              operationId: checkSecure
              tags: [Secure]
              summary: "%s"
              description: "%s"
              responses:
                '200':
                  description: OK
                  content:
                    application/json:
                      schema:
                        $ref: '#/components/schemas/SafeRecord'
        components:
          schemas:
            SafeRecord:
              type: object
              description: "%s"
              required: [name]
              properties:
                name:
                  type: string
                  description: "%s"
            SafeStatus:
              type: string
              description: "%s"
              enum: [OK]
        """.formatted(
        asteriskPayload,
        unicodePayload,
        asteriskPayload + " " + unicodePayload,
        unicodePayload,
        asteriskPayload,
        asteriskPayload + " " + unicodePayload));

    final Path outDir = tempDir.resolve("out-javadoc");
    OpenApiGenerator.generate(GeneratorConfig.from(
        spec, outDir, "com.example.safe", null, null,
        GenerationMode.SERVER, ApiGrouping.TAG, "Api", true, true, false, false));

    final Path stubsDir = tempDir.resolve("stubs");
    writeStub(stubsDir, "io/iridium4j/codegen/Generated.java", """
        package io.iridium4j.codegen;
        public @interface Generated { String author(); String date(); }
        """);
    writeStub(stubsDir, "io/iridium4j/web/controller/RestController.java", """
        package io.iridium4j.web.controller;
        public @interface RestController { String value() default ""; }
        """);
    writeStub(stubsDir, "io/iridium4j/web/controller/mapping/GET.java", """
        package io.iridium4j.web.controller.mapping;
        public @interface GET { String value() default ""; }
        """);
    writeStub(stubsDir, "io/iridium4j/web/response/Response.java", """
        package io.iridium4j.web.response;
        public interface Response<T> {}
        """);
    writeStub(stubsDir, "io/iridium4j/serialization/Serializable.java", """
        package io.iridium4j.serialization;
        public @interface Serializable {
          Format[] value() default { Format.JSON };
          enum Format { JSON, XML }
        }
        """);
    writeStub(stubsDir, "io/iridium4j/validation/annotation/NotNull.java", """
        package io.iridium4j.validation.annotation;
        public @interface NotNull {}
        """);

    final List<String> javaFiles = new ArrayList<>();
    try (Stream<Path> generated = Files.walk(outDir); Stream<Path> stubs = Files.walk(stubsDir)) {
      generated.filter(p -> p.toString().endsWith(".java")).map(Path::toString).forEach(javaFiles::add);
      stubs.filter(p -> p.toString().endsWith(".java")).map(Path::toString).forEach(javaFiles::add);
    }

    final Path classesDir = tempDir.resolve("compiled-classes");
    Files.createDirectories(classesDir);
    final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    final ByteArrayOutputStream err = new ByteArrayOutputStream();
    final List<String> args = new ArrayList<>();
    args.add("-proc:none");
    args.add("-d");
    args.add(classesDir.toString());
    args.addAll(javaFiles);

    final int rc = compiler.run(null, null, err, args.toArray(String[]::new));
    assertEquals(0, rc, () -> "Generated sources with Javadoc breakout payloads failed to compile:\n" + err.toString(StandardCharsets.UTF_8));

    final List<String> compiledClasses;
    try (Stream<Path> classes = Files.walk(classesDir)) {
      compiledClasses = classes
          .filter(p -> p.toString().endsWith(".class"))
          .map(p -> classesDir.relativize(p).toString().replace('\\', '/'))
          .toList();
    }
    assertTrue(compiledClasses.contains("com/example/safe/api/SecureApi.class"));
    assertTrue(compiledClasses.contains("com/example/safe/model/SafeRecord.class"));
    assertTrue(compiledClasses.contains("com/example/safe/model/SafeStatus.class"));
    assertTrue(compiledClasses.stream().noneMatch(c -> c.contains("Injected")),
        () -> "Unexpected injected class compiled: " + compiledClasses);
  }

  @Test
  void emitsClientBindingAnnotationsNonJsonContentTypeAndUnwrappedReturnTypes() throws IOException {
    final Path spec = writeYaml("client-full.yaml", """
        openapi: 3.0.3
        info:
          title: Client API
          version: 1.0.0
        servers:
          - url: https://client.example.com
        paths:
          /items/{id}:
            put:
              operationId: updateXmlItem
              tags: [Items]
              parameters:
                - name: id
                  in: path
                  required: true
                  schema:
                    type: string
                - name: dryRun
                  in: query
                  required: false
                  schema:
                    type: boolean
                - name: X-Trace
                  in: header
                  required: true
                  schema:
                    type: string
                - name: sid
                  in: cookie
                  required: false
                  schema:
                    type: string
              requestBody:
                required: false
                content:
                  application/xml:
                    schema:
                      $ref: '#/components/schemas/Item'
              responses:
                '200':
                  description: Updated
                  content:
                    application/json:
                      schema:
                        $ref: '#/components/schemas/Item'
                '400':
                  description: Bad Request
                  content:
                    application/json:
                      schema:
                        $ref: '#/components/schemas/ErrorInfo'
          /items/multi:
            get:
              operationId: fetchMulti
              tags: [Items]
              responses:
                '200':
                  description: Item
                  content:
                    application/json:
                      schema:
                        $ref: '#/components/schemas/Item'
                '201':
                  description: Alt
                  content:
                    application/json:
                      schema:
                        $ref: '#/components/schemas/AltItem'
          /items/empty:
            delete:
              operationId: purgeItems
              tags: [Items]
              responses:
                '204':
                  description: Purged
        components:
          schemas:
            Item:
              type: object
              properties:
                id:
                  type: string
            AltItem:
              type: object
              properties:
                code:
                  type: string
            ErrorInfo:
              type: object
              properties:
                message:
                  type: string
        """);

    final Path outDir = tempDir.resolve("out-client-full");
    final GenerationResult result = OpenApiGenerator.generate(GeneratorConfig.from(
        spec, outDir, "com.example.client", null, null,
        GenerationMode.CLIENT, ApiGrouping.TAG, "Api", true, true, false, false));

    assertEquals(0, result.serverInterfaces());
    assertEquals(1, result.clientInterfaces());

    final String clientCode = read(outDir, "com/example/client/api/ItemsApiClient.java");
    assertTrue(clientCode.contains("@HttpClient("));
    assertTrue(clientCode.contains("contentType = \"application/xml\""));
    assertTrue(clientCode.contains("@PathVariable(\"id\")"));
    assertTrue(clientCode.contains("@RequestParam("));
    assertTrue(clientCode.contains("@RequestHeader("));
    assertTrue(clientCode.contains("@CookieValue("));
    assertTrue(clientCode.contains("@RequestBody("));
    assertTrue(clientCode.contains("required = false"));
    assertTrue(clientCode.contains("Item updateXmlItem("));
    assertTrue(clientCode.contains("byte[] fetchMulti("));
    assertTrue(clientCode.contains("void purgeItems("));
    assertFalse(clientCode.contains("Response<"));
    assertFalse(clientCode.contains("@Valid"));
  }

  private static void writeStub(final Path root, final String relative, final String source) throws IOException {
    final Path file = root.resolve(relative);
    Files.createDirectories(file.getParent());
    Files.writeString(file, source, StandardCharsets.UTF_8);
  }

  private Path writeYaml(final String filename, final String content) throws IOException {
    final Path file = tempDir.resolve(filename);
    Files.writeString(file, content, StandardCharsets.UTF_8);
    return file;
  }

  private Path writeSpec() throws IOException {
    final Path file = tempDir.resolve("sample-api.yaml");
    Files.writeString(file, SAMPLE_SPEC, StandardCharsets.UTF_8);
    return file;
  }

  private static void assertGeneratedAnnotation(final String source) {
    assertTrue(source.contains("import io.iridium4j.codegen.Generated;"));
    assertTrue(source.contains("@Generated("));
    assertTrue(source.contains("author = \"iridium-openapi-generator\""));
    assertTrue(source.contains("date = \""));
  }

  private static String read(final Path root, final String relative) throws IOException {
    return Files.readString(root.resolve(relative), StandardCharsets.UTF_8);
  }
}
