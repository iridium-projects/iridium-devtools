package io.iridium4j.openapi.generator.parse;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.parser.ObjectMapperFactory;
import io.swagger.v3.parser.urlresolver.PermittedUrlsChecker;
import io.swagger.v3.parser.urlresolver.exceptions.HostDeniedException;
import io.swagger.v3.parser.urlresolver.utils.NetUtils;

import java.io.IOException;
import java.net.InetAddress;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pre-parse security guard that inspects an OpenAPI specification and its
 * transitively referenced local/remote documents before handing off to
 * {@code OpenAPIV3Parser}.
 *
 * <ul>
 *   <li>Requires {@code inputSpec} to be an existing local regular file.</li>
 *   <li>Blocks remote {@code http://}/{@code https://} {@code $ref}/{@code $id}
 *       URLs unless explicitly permitted via {@code allowedRemoteHosts}.</li>
 *   <li>Blocks DNS rebinding / restricted IPs and HTTP 3xx redirects escaping
 *       {@code allowedRemoteHosts} or targeting restricted IPs.</li>
 *   <li>Confines all relative and {@code file:} references (including symlinks)
 *       to {@code inputSpec.toRealPath().getParent()}.</li>
 *   <li>Rejects non-HTTP(S)/non-file URI schemes ({@code classpath:},
 *       {@code jar:}, {@code ftp:}, etc.).</li>
 * </ul>
 */
final class SpecRefGuard {

  private static final Pattern SCHEME_PATTERN = Pattern.compile("^([A-Za-z][A-Za-z0-9+.-]*):.*");
  private static final int MAX_REDIRECT_HOPS = 5;

  private SpecRefGuard() {
  }

  /**
   * Summary returned by pre-parse reference inspection.
   *
   * @param canonicalSpec    canonicalized local spec path
   * @param hasLocalFileRefs whether any external local file {@code $ref} was observed
   * @param isOpenApi31      whether the root spec declares OpenAPI 3.1.x
   */
  record ScanResult(
    Path canonicalSpec,
    boolean hasLocalFileRefs,
    boolean isOpenApi31
  ) {
  }

  /**
   * Validates the root OpenAPI spec file and all reachable {@code $ref} and
   * {@code $id} targets within the supplied monotonic deadline.
   *
   * @param inputSpec          input specification file path
   * @param allowedRemoteHosts explicitly allow-listed remote {@code host[:port]} patterns
   * @param deadlineNanos      monotonic {@link System#nanoTime()} deadline
   * @param totalTimeout       configured total timeout for diagnostic messages
   * @return pre-parse scan metadata
   */
  static ScanResult validate(
    final Path inputSpec,
    final List<String> allowedRemoteHosts,
    final long deadlineNanos,
    final Duration totalTimeout
  ) {
    if (inputSpec == null || !Files.exists(inputSpec) || !Files.isRegularFile(inputSpec)) {
      throw new IllegalArgumentException("OpenAPI inputSpec must be an existing local regular file: " + inputSpec);
    }

    final Path canonicalSpec;
    try {
      canonicalSpec = inputSpec.toRealPath();
    } catch (final IOException exception) {
      throw new IllegalArgumentException("Failed to resolve canonical path for OpenAPI spec '" + inputSpec + "'", exception);
    }

    final Path specRoot = canonicalSpec.getParent();
    if (specRoot == null) {
      throw new IllegalArgumentException("OpenAPI inputSpec has no parent directory: " + canonicalSpec);
    }

    final JsonNode root = parseTree(canonicalSpec);
    final boolean isOpenApi31 = isOpenApi31(root);
    final ScanState state = new ScanState(
      specRoot,
      allowedRemoteHosts == null ? List.of() : allowedRemoteHosts,
      deadlineNanos,
      totalTimeout
    );
    state.visitedFiles.add(canonicalSpec);

    try {
      inspectNode(root, canonicalSpec, null, state);
    } finally {
      state.closeHttpClient();
    }

    return new ScanResult(canonicalSpec, state.hasLocalFileRefs, isOpenApi31);
  }

  private static void inspectNode(
    final JsonNode node,
    final Path currentFile,
    final URI currentRemoteBase,
    final ScanState state
  ) {
    if (node == null || node.isNull() || node.isMissingNode()) {
      return;
    }

    if (node.isObject()) {
      for (final Map.Entry<String, JsonNode> entry : node.properties()) {
        final String key = entry.getKey();
        final JsonNode value = entry.getValue();
        if (("$ref".equals(key) || "$id".equals(key)) && value != null && value.isTextual()) {
          final boolean isId = "$id".equals(key);
          validateReference(value.asText(), isId, currentFile, currentRemoteBase, state);
        } else {
          inspectNode(value, currentFile, currentRemoteBase, state);
        }
      }
      return;
    }

    if (node.isArray()) {
      for (final JsonNode element : node) {
        inspectNode(element, currentFile, currentRemoteBase, state);
      }
    }
  }

  private static void validateReference(
    final String rawRef,
    final boolean isId,
    final Path currentFile,
    final URI currentRemoteBase,
    final ScanState state
  ) {
    final String trimmed = rawRef.trim();
    if (trimmed.isEmpty() || trimmed.startsWith("#")) {
      return;
    }

    final int hash = trimmed.indexOf('#');
    final String target = hash >= 0 ? trimmed.substring(0, hash) : trimmed;
    if (target.isEmpty()) {
      return;
    }

    final String scheme = extractScheme(target);
    if (scheme != null) {
      if ("http".equals(scheme) || "https".equals(scheme)) {
        validateRemoteUrl(target, rawRef, 0, state);
        return;
      }
      if ("file".equals(scheme)) {
        validateFileUriRef(target, rawRef, state);
        return;
      }
      throw new IllegalArgumentException("Disallowed OpenAPI " + (isId ? "$id" : "$ref") + " scheme '" + scheme + "' in: " + rawRef);
    }

    if (currentRemoteBase != null) {
      final URI resolved = resolveRemoteRelative(currentRemoteBase, target, rawRef);
      validateRemoteUrl(resolved.toString(), rawRef, 0, state);
      return;
    }

    validateLocalPathRef(target, rawRef, isId, currentFile, state);
  }

  private static void validateFileUriRef(
    final String target,
    final String rawRef,
    final ScanState state
  ) {
    final URI uri;
    try {
      uri = URI.create(target);
    } catch (final IllegalArgumentException exception) {
      throw new IllegalArgumentException("Invalid file URI in OpenAPI reference: " + rawRef, exception);
    }

    if (uri.getAuthority() != null && !uri.getAuthority().isEmpty()) {
      throw new IllegalArgumentException("Remote/network authority is not permitted in file: OpenAPI reference: " + rawRef);
    }

    final Path path;
    try {
      path = Path.of(uri);
    } catch (final IllegalArgumentException exception) {
      throw new IllegalArgumentException("Invalid file path in OpenAPI reference: " + rawRef, exception);
    }

    validateConfinedLocalTarget(path, rawRef, false, state);
  }

  private static void validateLocalPathRef(
    final String target,
    final String rawRef,
    final boolean isId,
    final Path currentFile,
    final ScanState state
  ) {
    final String decoded = decodePath(target, rawRef);
    final Path baseDir = currentFile.getParent();
    final Path resolved;
    try {
      resolved = baseDir.resolve(decoded);
    } catch (final IllegalArgumentException exception) {
      throw new IllegalArgumentException("Invalid local path in OpenAPI reference: " + rawRef, exception);
    }

    validateConfinedLocalTarget(resolved, rawRef, isId, state);
  }

  private static void validateConfinedLocalTarget(
    final Path candidate,
    final String rawRef,
    final boolean isId,
    final ScanState state
  ) {
    final Path normalized = candidate.toAbsolutePath().normalize();
    if (!normalized.startsWith(state.specRoot)) {
      throw new IllegalArgumentException(
          "Local OpenAPI reference escapes spec directory '" + state.specRoot + "': " + rawRef);
    }

    verifyNoEscapingSymlinkAncestors(normalized, state.specRoot, rawRef);

    if (Files.isSymbolicLink(normalized) && !Files.exists(normalized)) {
      throw new IllegalArgumentException(
          "Local OpenAPI reference points to dangling symbolic link: " + rawRef);
    }

    if (!isId) {
      state.hasLocalFileRefs = true;
    }

    if (!Files.exists(normalized, LinkOption.NOFOLLOW_LINKS) && !Files.exists(normalized)) {
      return;
    }

    final Path realTarget;
    try {
      realTarget = normalized.toRealPath();
    } catch (final IOException exception) {
      throw new IllegalArgumentException("Failed to resolve local OpenAPI reference '" + rawRef + "'", exception);
    }

    if (!realTarget.startsWith(state.specRoot)) {
      throw new IllegalArgumentException(
          "Local OpenAPI reference resolves via symbolic link outside spec directory '" + state.specRoot + "': " + rawRef);
    }

    if (!isId && Files.isRegularFile(realTarget) && state.visitedFiles.add(realTarget)) {
      final JsonNode referencedDoc = parseTree(realTarget);
      inspectNode(referencedDoc, realTarget, null, state);
    }
  }

  private static void verifyNoEscapingSymlinkAncestors(
    final Path normalized,
    final Path specRoot,
    final String rawRef
  ) {
    Path current = normalized.getParent();
    while (current != null && current.startsWith(specRoot) && !current.equals(specRoot)) {
      if (Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
        try {
          final Path realParent = current.toRealPath();
          if (!realParent.startsWith(specRoot)) {
            throw new IllegalArgumentException(
                "Local OpenAPI reference traverses symbolic link outside spec directory '" + specRoot + "': " + rawRef);
          }
        } catch (final IOException exception) {
          throw new IllegalArgumentException("Failed to verify path ancestor for OpenAPI reference: " + rawRef, exception);
        }
      }
      current = current.getParent();
    }
  }

  private static void validateRemoteUrl(
    final String url,
    final String rawRef,
    final int redirectDepth,
    final ScanState state
  ) {
    if (state.allowedRemoteHosts.isEmpty()) {
      throw new IllegalArgumentException(
          "External OpenAPI $ref URL is blocked by default (configure allowedRemoteHosts to permit): " + rawRef);
    }

    if (redirectDepth > MAX_REDIRECT_HOPS) {
      throw new IllegalArgumentException("Too many HTTP redirects while validating OpenAPI $ref: " + rawRef);
    }

    if (!state.validatedRemoteUrls.add(url)) {
      return;
    }

    checkDeadline(state);
    verifyAllowedRemoteTarget(url, rawRef, state);

    final Duration remaining = remainingDuration(state);
    final HttpRequest request;
    try {
      request = HttpRequest.newBuilder(URI.create(url))
          .GET()
          .timeout(remaining)
          .build();
    } catch (final IllegalArgumentException exception) {
      throw new IllegalArgumentException("Invalid remote OpenAPI $ref URL '" + url + "'", exception);
    }

    final HttpResponse<String> response;
    try {
      response = state.httpClient(remaining).send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    } catch (final HttpTimeoutException exception) {
      throw timeoutException(state, url, exception);
    } catch (final InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("OpenAPI remote $ref validation was interrupted for '" + url + "'", exception);
    } catch (final IOException exception) {
      if (System.nanoTime() >= state.deadlineNanos) {
        throw timeoutException(state, url, exception);
      }
      throw new IllegalArgumentException(
          "Failed to fetch remote OpenAPI $ref '" + url + "': " + exception.getMessage(),
          exception);
    }

    final int status = response.statusCode();
    if (status >= 300 && status < 400) {
      final String location = response.headers().firstValue("Location").orElse(null);
      if (location == null || location.isBlank()) {
        throw new IllegalArgumentException("Remote OpenAPI $ref returned HTTP " + status + " without Location header: " + url);
      }
      final URI redirectTarget = resolveRemoteRelative(URI.create(url), location.trim(), rawRef);
      final String redirectScheme = redirectTarget.getScheme() == null
          ? ""
          : redirectTarget.getScheme().toLowerCase(Locale.ROOT);
      if (!"http".equals(redirectScheme) && !"https".equals(redirectScheme)) {
        throw new IllegalArgumentException(
            "Remote OpenAPI $ref redirect to non-HTTP(S) URI is blocked: " + redirectTarget);
      }
      validateRemoteUrl(redirectTarget.toString(), rawRef, redirectDepth + 1, state);
      return;
    }

    if (status >= 200 && status < 300) {
      final String body = response.body();
      if (body != null && !body.isBlank()) {
        final JsonNode remoteDoc = tryParseRemoteTree(body, url);
        if (remoteDoc != null) {
          inspectNode(remoteDoc, null, URI.create(url), state);
        }
      }
    }
  }

  private static void verifyAllowedRemoteTarget(
    final String url,
    final String rawRef,
    final ScanState state
  ) {
    try {
      state.urlChecker.verify(url);
    } catch (final HostDeniedException exception) {
      throw new IllegalArgumentException(
          "Remote OpenAPI $ref URL is not permitted by allowedRemoteHosts: " + rawRef + " (" + exception.getMessage() + ")",
          exception);
    }

    final String hostname;
    try {
      hostname = NetUtils.getHostFromUrl(url);
    } catch (final MalformedURLException exception) {
      throw new IllegalArgumentException("Invalid remote OpenAPI $ref URL: " + rawRef, exception);
    }

    if (hostname == null || hostname.isBlank()) {
      throw new IllegalArgumentException("Remote OpenAPI $ref URL has no host: " + rawRef);
    }

    if (isExplicitlyAllowListedLiteral(hostname, state.allowedRemoteHosts)) {
      return;
    }

    final InetAddress[] addresses;
    try {
      addresses = InetAddress.getAllByName(hostname);
    } catch (final UnknownHostException exception) {
      throw new IllegalArgumentException("Failed to resolve host for remote OpenAPI $ref '" + rawRef + "'", exception);
    }

    for (final InetAddress address : addresses) {
      if (isRestrictedIp(address)) {
        throw new IllegalArgumentException(
            "Remote OpenAPI $ref host '" + hostname + "' resolves to restricted IP '"
                + address.getHostAddress() + "' in: " + rawRef);
      }
    }
  }

  private static boolean isExplicitlyAllowListedLiteral(
    final String hostname,
    final List<String> allowedRemoteHosts
  ) {
    final String normalizedHost = normalizeHostLiteral(hostname);
    final boolean isLiteralOrLocalhost = "localhost".equalsIgnoreCase(normalizedHost)
        || isIpLiteral(normalizedHost);
    if (!isLiteralOrLocalhost) {
      return false;
    }

    for (final String entry : allowedRemoteHosts) {
      final String entryHost = extractAllowListHost(entry);
      if (entryHost != null && !entryHost.contains("*") && entryHost.equalsIgnoreCase(normalizedHost)) {
        return true;
      }
    }
    return false;
  }

  private static boolean isIpLiteral(final String host) {
    if (host.indexOf(':') >= 0) {
      return NetUtils.isIPv6(host);
    }
    if (!host.isEmpty() && Character.isDigit(host.charAt(0))) {
      for (int i = 0; i < host.length(); i++) {
        final char ch = host.charAt(i);
        if ((ch < '0' || ch > '9') && ch != '.') {
          return false;
        }
      }
      return NetUtils.isIPv4(host);
    }
    return false;
  }

  private static String extractAllowListHost(final String rawPattern) {
    if (rawPattern == null || rawPattern.isBlank()) {
      return null;
    }
    String value = rawPattern.trim();
    final int schemeSep = value.indexOf("://");
    if (schemeSep >= 0) {
      value = value.substring(schemeSep + 3);
    }
    final int slash = value.indexOf('/');
    if (slash >= 0) {
      value = value.substring(0, slash);
    }
    if (value.startsWith("[")) {
      final int closeBracket = value.indexOf(']');
      return closeBracket > 1 ? value.substring(1, closeBracket) : null;
    }
    final int firstColon = value.indexOf(':');
    final int lastColon = value.lastIndexOf(':');
    if (firstColon > 0 && firstColon == lastColon) {
      return value.substring(0, firstColon);
    }
    return value;
  }

  private static String normalizeHostLiteral(final String hostname) {
    if (hostname.startsWith("[") && hostname.endsWith("]") && hostname.length() > 2) {
      return hostname.substring(1, hostname.length() - 1);
    }
    return hostname;
  }

  private static boolean isRestrictedIp(final InetAddress ip) {
    return ip.isLinkLocalAddress()
        || ip.isSiteLocalAddress()
        || ip.isLoopbackAddress()
        || ip.isAnyLocalAddress()
        || ip.isMulticastAddress()
        || NetUtils.isUniqueLocalAddress(ip)
        || NetUtils.isNAT64Address(ip);
  }

  private static URI resolveRemoteRelative(final URI base, final String target, final String rawRef) {
    try {
      return base.resolve(target);
    } catch (final IllegalArgumentException exception) {
      throw new IllegalArgumentException("Failed to resolve remote OpenAPI $ref '" + rawRef + "'", exception);
    }
  }

  private static String extractScheme(final String target) {
    final Matcher matcher = SCHEME_PATTERN.matcher(target);
    if (!matcher.matches()) {
      return null;
    }
    final String scheme = matcher.group(1);
    if (scheme.length() == 1) {
      return null;
    }
    return scheme.toLowerCase(Locale.ROOT);
  }

  private static String decodePath(final String target, final String rawRef) {
    if (target.indexOf('%') < 0) {
      return target;
    }
    try {
      return URLDecoder.decode(target, StandardCharsets.UTF_8);
    } catch (final IllegalArgumentException exception) {
      throw new IllegalArgumentException("Invalid percent-encoding in OpenAPI $ref: " + rawRef, exception);
    }
  }

  private static JsonNode parseTree(final Path file) {
    final String content;
    try {
      content = Files.readString(file, StandardCharsets.UTF_8);
    } catch (final IOException exception) {
      throw new IllegalArgumentException("Failed to read OpenAPI file '" + file + "'", exception);
    }

    final boolean isJson = file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json")
        || content.stripLeading().startsWith("{");
    try {
      return isJson
          ? ObjectMapperFactory.createJson().readTree(content)
          : ObjectMapperFactory.createYaml().readTree(content);
    } catch (final IOException exception) {
      throw new IllegalArgumentException("Failed to parse OpenAPI file '" + file + "': " + exception.getMessage(), exception);
    }
  }

  private static JsonNode tryParseRemoteTree(final String content, final String url) {
    final boolean isJson = url.toLowerCase(Locale.ROOT).endsWith(".json")
        || content.stripLeading().startsWith("{");
    try {
      return isJson
          ? ObjectMapperFactory.createJson().readTree(content)
          : ObjectMapperFactory.createYaml().readTree(content);
    } catch (final IOException ignored) {
      return null;
    }
  }

  private static boolean isOpenApi31(final JsonNode root) {
    if (root == null || !root.isObject()) {
      return false;
    }
    final JsonNode version = root.get("openapi");
    return version != null && version.isTextual() && version.asText().trim().startsWith("3.1");
  }

  private static void checkDeadline(final ScanState state) {
    if (System.nanoTime() >= state.deadlineNanos) {
      throw timeoutException(state, "deadline exceeded", null);
    }
  }

  private static Duration remainingDuration(final ScanState state) {
    final long remainingNanos = state.deadlineNanos - System.nanoTime();
    if (remainingNanos <= 0) {
      throw timeoutException(state, "deadline exceeded", null);
    }
    return Duration.ofNanos(remainingNanos);
  }

  private static IllegalStateException timeoutException(
    final ScanState state,
    final String detail,
    final Throwable cause
  ) {
    final String durationText = state.totalTimeout.toMillis() < 1000
        ? state.totalTimeout.toMillis() + "ms"
        : state.totalTimeout.toSeconds() + "s";
    return new IllegalStateException(
        "OpenAPI parsing and reference resolution timed out after " + durationText + " (" + detail + ")",
        cause);
  }

  private static final class ScanState {
    private final Path specRoot;
    private final List<String> allowedRemoteHosts;
    private final PermittedUrlsChecker urlChecker;
    private final long deadlineNanos;
    private final Duration totalTimeout;
    private final Set<Path> visitedFiles = new LinkedHashSet<>();
    private final Set<String> validatedRemoteUrls = new LinkedHashSet<>();
    private boolean hasLocalFileRefs;
    private HttpClient client;

    private ScanState(
      final Path specRoot,
      final List<String> allowedRemoteHosts,
      final long deadlineNanos,
      final Duration totalTimeout
    ) {
      this.specRoot = specRoot;
      this.allowedRemoteHosts = allowedRemoteHosts;
      this.urlChecker = new PermittedUrlsChecker(allowedRemoteHosts, List.of("*"));
      this.deadlineNanos = deadlineNanos;
      this.totalTimeout = totalTimeout;
    }

    private HttpClient httpClient(final Duration connectTimeout) {
      if (this.client == null) {
        this.client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(connectTimeout)
            .build();
      }
      return this.client;
    }

    private void closeHttpClient() {
      if (this.client != null) {
        this.client.shutdownNow();
        this.client = null;
      }
    }
  }
}
