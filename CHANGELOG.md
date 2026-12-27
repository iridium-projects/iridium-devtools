# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project uses **Feature-driven Calendar Versioning** (`YY.RELEASE.PATCH`):

- **Releases are driven by completed features** — no fixed release dates or artificial deadlines.
- **Bugfixes can be released independently** by incrementing `PATCH` (`YY.RELEASE.PATCH`).
- **Breaking changes are documented transparently** under `### Changed` or `### Removed` with a `**BREAKING:**` prefix.
- **The release counter resets each calendar year** (e.g., `27.x.y` → `28.0.0`).

## [Unreleased]

### Added

- Initial `27.0.0` baseline and Feature-driven Calendar Versioning (`YY.RELEASE.PATCH`).
- Added `DuplicateBean` and `DuplicateBeanEntry` models, `BeanGraph.duplicates()`, and `GraphSummary.duplicateCount()` in `iridium-bean-graph` (`MED-20`).
- Added `ValidationIssue.Code.BEAN_DUPLICATE_NAME`, `ValidationIssue.Code.BEAN_DUPLICATE_REGISTRAR`, `DuplicateRegistrar`, and `DuplicateBeanHandler` in `iridium-build-validator` (`HIGH-05`, `MED-20`).
- Added `GeneratorConfig.allowedRemoteHosts` and `GeneratorConfig.downloadTimeout` (default `15s`, with `-Diridium.openapi.downloadTimeoutSeconds` fallback) along with `--allow-remote-host` and `--download-timeout-seconds` CLI options in `iridium-openapi-generator` (`LOW-07`, `LOW-22`).
- Added `SpecRefGuard` and `ComponentRefResolver` in `iridium-openapi-generator` (`LOW-07`, `LOW-09`, `INFO-10`).

### Changed

- **BREAKING:** `BeanGraph` and `GraphSummary` records in `iridium-bean-graph` now include `duplicates` and `duplicateCount` components (`MED-20`).
- **BREAKING:** `iridium-build-validator` now reports `Severity.ERROR` for cross-module bean name collisions (`BEAN_DUPLICATE_NAME`, including collisions with built-in `environment` and `applicationContext` beans while excluding identical multi-module synthetic beans such as `eventBus`) and colliding `META-INF/services/io.iridium4j.*` provider classes (`BEAN_DUPLICATE_REGISTRAR`) (`HIGH-05`, `MED-20`).
- **BREAKING:** `iridium-openapi-generator` now blocks external HTTP(S) `$ref`/`$id` URLs by default (requiring explicit `--allow-remote-host` opt-in), confines local file references to the spec directory, and fails fast on unresolved references (`LOW-07`, `LOW-09`).
- **BREAKING:** When `validation` is enabled in `iridium-openapi-generator`, required scalar model properties are now emitted as boxed `@NotNull` wrapper types (`Integer`, `Long`, `Float`, `Double`, `Boolean`), inline object schemas are flattened into validated model records, and unrepresentable bounds (`minimum: 0.01`, `int64` overflow), parameter constraints, `multipleOf`, `const`, non-string/inline `enum`, and constrained array/map scalar elements fail fast instead of being silently truncated or dropped (`MED-17`).
- **BREAKING:** Generated OpenAPI `@HttpClient` interfaces now emit parameter binding annotations (`@PathVariable`, `@RequestParam`, `@RequestHeader`, `@CookieValue`, `@RequestBody`), non-JSON `@RequestMapping(contentType = ...)`, and unwrapped `2xx` return types (`T`, `void`, or `byte[]`) instead of `Response<T>` (`LOW-30`).
- Replaced raw `System.out.printf` output in `OpenApiGeneratorCommand` with `iridium-log` (`@Slf4j`).

### Deprecated

### Removed

### Fixed

- Resolved reusable `#/components/{requestBodies,responses,parameters}/*` references in both `OperationExtractor` and `XmlUsageCollector` with cycle detection (`INFO-10`).
- Emitted `@Json.Property` (and `@JsonProperty` on XML-enabled models) when OpenAPI property names differ from camelCase Java record field names, and failed fast on colliding Java field names (`MED-17`).
- Aligned `ConfigPropertyHandler` list validation with atomic highest-precedence `Sources.rawList(key)` / `Sources.hasIndex` semantics and strict `Config.parseBool` validation (`MED-10`, `MED-11`).

### Security

- Detected colliding generated registrar/service provider classes across classpath entries and cross-module bean name collisions during build-time validation (`HIGH-05`, `MED-20`).
- Hardened OpenAPI specification loading against SSRF, DNS rebinding to restricted IP ranges, cross-host HTTP 3xx redirects, `../` path traversal, symlink escapes, non-HTTP/non-file URI schemes, unresolved `$ref` endpoint drops, and unbounded remote download hangs (`LOW-07`, `LOW-09`, `LOW-22`).
- Replaced lossy `BigDecimal.longValue()` truncation with exact OAS 3.0/3.1 numeric limit mapping (`@Positive`, `@PositiveOrZero`, `@Negative`, `@NegativeOrZero`, exact `@Min`/`@Max`) and verified Javadoc breakout escaping (`*/`, `\u002a\u002f`) compiles safely with zero injected types (`MED-01`, `MED-17`).
