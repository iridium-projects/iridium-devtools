package io.iridium4j.openapi.generator.parse;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Resolves internal OpenAPI {@code #/components/{requestBodies,responses,parameters}/*}
 * references with cycle detection and fail-fast unresolved reference reporting.
 */
final class ComponentRefResolver {

  static final String REQUEST_BODIES_PREFIX = "#/components/requestBodies/";
  static final String RESPONSES_PREFIX = "#/components/responses/";
  static final String PARAMETERS_PREFIX = "#/components/parameters/";
  static final String SCHEMAS_PREFIX = "#/components/schemas/";

  private ComponentRefResolver() {
  }

  /**
   * Resolves a {@link RequestBody} through any {@code #/components/requestBodies/*}
   * {@code $ref} chain, preserving OAS 3.1 referrer {@code required} and
   * {@code description} overrides when specified.
   *
   * @param openApi parsed OpenAPI specification
   * @param body    candidate request body, or {@code null}
   * @return resolved request body, or {@code null} if {@code body} is {@code null}
   */
  static RequestBody resolveRequestBody(final OpenAPI openApi, final RequestBody body) {
    if (body == null || body.get$ref() == null) {
      return body;
    }

    final Boolean requiredOverride = body.getRequired();
    final String descriptionOverride = body.getDescription();
    final Map<String, RequestBody> registry = requestBodies(openApi);
    final Set<String> visited = new LinkedHashSet<>();

    RequestBody current = body;
    while (current.get$ref() != null) {
      final String ref = current.get$ref();
      if (!visited.add(ref)) {
        throw new IllegalArgumentException("Cyclic requestBody $ref detected: " + ref);
      }
      final String name = extractComponentName(ref, REQUEST_BODIES_PREFIX, "requestBody");
      final RequestBody target = registry.get(name);
      if (target == null) {
        throw new IllegalArgumentException("Unresolved requestBody $ref: " + ref);
      }
      current = target;
    }

    if (requiredOverride == null && (descriptionOverride == null || descriptionOverride.isBlank())) {
      return current;
    }

    final RequestBody copy = new RequestBody();
    copy.setContent(current.getContent());
    copy.setExtensions(current.getExtensions());
    copy.setRequired(requiredOverride != null ? requiredOverride : current.getRequired());
    copy.setDescription(descriptionOverride != null && !descriptionOverride.isBlank()
        ? descriptionOverride
        : current.getDescription());
    return copy;
  }

  /**
   * Resolves an {@link ApiResponse} through any {@code #/components/responses/*}
   * {@code $ref} chain, preserving OAS 3.1 referrer {@code description} override
   * when specified.
   *
   * @param openApi  parsed OpenAPI specification
   * @param response candidate response, or {@code null}
   * @return resolved response, or {@code null} if {@code response} is {@code null}
   */
  static ApiResponse resolveResponse(final OpenAPI openApi, final ApiResponse response) {
    if (response == null || response.get$ref() == null) {
      return response;
    }

    final String descriptionOverride = response.getDescription();
    final Map<String, ApiResponse> registry = responses(openApi);
    final Set<String> visited = new LinkedHashSet<>();

    ApiResponse current = response;
    while (current.get$ref() != null) {
      final String ref = current.get$ref();
      if (!visited.add(ref)) {
        throw new IllegalArgumentException("Cyclic response $ref detected: " + ref);
      }
      final String name = extractComponentName(ref, RESPONSES_PREFIX, "response");
      final ApiResponse target = registry.get(name);
      if (target == null) {
        throw new IllegalArgumentException("Unresolved response $ref: " + ref);
      }
      current = target;
    }

    if (descriptionOverride == null || descriptionOverride.isBlank()) {
      return current;
    }

    final ApiResponse copy = new ApiResponse();
    copy.setContent(current.getContent());
    copy.setHeaders(current.getHeaders());
    copy.setLinks(current.getLinks());
    copy.setExtensions(current.getExtensions());
    copy.setDescription(descriptionOverride);
    return copy;
  }

  /**
   * Resolves a {@link Parameter} through any {@code #/components/parameters/*}
   * {@code $ref} chain, preserving OAS 3.1 referrer {@code description} and
   * {@code required} overrides when specified.
   *
   * @param openApi   parsed OpenAPI specification
   * @param parameter candidate parameter, or {@code null}
   * @return resolved parameter, or {@code null} if {@code parameter} is {@code null}
   */
  static Parameter resolveParameter(final OpenAPI openApi, final Parameter parameter) {
    if (parameter == null || parameter.get$ref() == null) {
      return parameter;
    }

    final String descriptionOverride = parameter.getDescription();
    final Boolean requiredOverride = parameter.getRequired();
    final Map<String, Parameter> registry = parameters(openApi);
    final Set<String> visited = new LinkedHashSet<>();

    Parameter current = parameter;
    while (current.get$ref() != null) {
      final String ref = current.get$ref();
      if (!visited.add(ref)) {
        throw new IllegalArgumentException("Cyclic parameter $ref detected: " + ref);
      }
      final String name = extractComponentName(ref, PARAMETERS_PREFIX, "parameter");
      final Parameter target = registry.get(name);
      if (target == null) {
        throw new IllegalArgumentException("Unresolved parameter $ref: " + ref);
      }
      current = target;
    }

    if (requiredOverride == null && (descriptionOverride == null || descriptionOverride.isBlank())) {
      return current;
    }

    final Parameter copy = new Parameter();
    copy.setName(current.getName());
    copy.setIn(current.getIn());
    copy.setSchema(current.getSchema());
    copy.setContent(current.getContent());
    copy.setStyle(current.getStyle());
    copy.setExplode(current.getExplode());
    copy.setAllowReserved(current.getAllowReserved());
    copy.setAllowEmptyValue(current.getAllowEmptyValue());
    copy.setDeprecated(current.getDeprecated());
    copy.setExample(current.getExample());
    copy.setExamples(current.getExamples());
    copy.setExtensions(current.getExtensions());
    copy.setRequired(requiredOverride != null ? requiredOverride : current.getRequired());
    copy.setDescription(descriptionOverride != null && !descriptionOverride.isBlank()
        ? descriptionOverride
        : current.getDescription());
    return copy;
  }

  /**
   * Extracts and unescapes the component key from a JSON pointer reference
   * starting with {@code expectedPrefix}.
   *
   * @param ref            full JSON pointer reference string
   * @param expectedPrefix required pointer prefix
   * @param kind           human-readable component kind for error messages
   * @return decoded component name
   */
  static String extractComponentName(final String ref, final String expectedPrefix, final String kind) {
    if (ref == null || !ref.startsWith(expectedPrefix)) {
      throw new IllegalArgumentException("Unresolved " + kind + " $ref: " + ref);
    }

    final String rawName = ref.substring(expectedPrefix.length());
    if (rawName.isEmpty() || rawName.indexOf('/') >= 0) {
      throw new IllegalArgumentException("Unresolved " + kind + " $ref: " + ref);
    }

    final String percentDecoded = rawName.indexOf('%') >= 0
        ? URLDecoder.decode(rawName, StandardCharsets.UTF_8)
        : rawName;
    return percentDecoded.replace("~1", "/").replace("~0", "~");
  }

  private static Map<String, RequestBody> requestBodies(final OpenAPI openApi) {
    final Components components = openApi.getComponents();
    return components == null || components.getRequestBodies() == null
        ? Map.of()
        : components.getRequestBodies();
  }

  private static Map<String, ApiResponse> responses(final OpenAPI openApi) {
    final Components components = openApi.getComponents();
    return components == null || components.getResponses() == null
        ? Map.of()
        : components.getResponses();
  }

  private static Map<String, Parameter> parameters(final OpenAPI openApi) {
    final Components components = openApi.getComponents();
    return components == null || components.getParameters() == null
        ? Map.of()
        : components.getParameters();
  }
}
