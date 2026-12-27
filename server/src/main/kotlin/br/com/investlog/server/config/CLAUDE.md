# Web, security and scheduling configuration

`config` — `WebMvcConfiguration` (path-segment API versioning, prefixes `@RestController`s under
`/private/{version}`; `@EnableSpringDataWebSupport` activates `Pageable` parameter resolution),
`SecurityConfiguration` (the filter chain — see `auth/CLAUDE.md`; its `AccessDeniedHandler` writes a nested
`SecurityConfiguration.AccessDeniedResponse` data class, not a shared payload type), and
`GlobalExceptionHandler` (RFC 7807 `ProblemDetail` error responses: 400 validation errors, every
`DomainException` with the status it declares, 409 `DataIntegrityViolationException` from unique/FK-restrict violations,
500 catch-all).

## Client timeouts and the scheduler pool

Left unset, the JDK client waits forever on an upstream that accepts a request and never answers, and a call that never fails never reaches the skip rule in `stockpricesync/CLAUDE.md`. `withTimeouts` (`config/http/HttpClientTimeouts.kt`) installs a `JdkClientHttpRequestFactory` with a connect and a read timeout on the brapi, CoinGecko and AwesomeAPI groups, read from `investlog.brapi|coingecko|awesomeapi.connect-timeout`/`read-timeout` (defaults `5s` and `15s`, in `application.yaml` and as the Kotlin fallback for code that builds the settings by hand, overridable with `BRAPI_*`, `COINGECKO_*` and `AWESOMEAPI_*` `_CONNECT_TIMEOUT`/`_READ_TIMEOUT`). A timeout surfaces as a `ResourceAccessException`, so it takes the ordinary `RestClientException` path of each sync: a brapi ticker is skipped, a CoinGecko timeout skips the run (it is not one of the 400/404/414/422 rejections that trigger the one-at-a-time retry), and the USD run is skipped. The Banco Central group (`investlog.bcb`, `BCB_*`) takes the same timeouts. The read timeout covers the wait for the response headers. `spring.task.scheduling.pool.size` (`SCHEDULING_POOL_SIZE`, default `4`) replaces Boot's single scheduler thread, because nine `@Scheduled` jobs share it and several fire on the same hour mark.

## Persistence and libraries

- The full schema — `system`/`finances` Postgres schemas, `system.users`, the `finances` portfolio tables (wallets, stock/crypto/fund holdings + lots/contributions, type lists, currency rates), the `finances.wallet_kind` enum, and the `finances.holdings_overview` regular VIEW (so writes are immediately reflected) — is defined in `src/main/resources/db/changelog/db.changelog-master.xml` and applied automatically by Liquibase on startup. `application.yaml` configures `spring.liquibase.*` (tracking tables renamed to `database_changelog`/`database_changelog_lock`); `application-prod.yaml` adds `spring.datasource.*` via `DB_HOST`/`DB_PORT`/`DB_NAME`/`DB_USER`/`DB_PASSWORD` env vars; `application-dev.yaml` relies on `spring-boot-docker-compose` auto-detection.
- jOOQ codegen (`org.jooq.jooq-codegen-gradle` official plugin, configured in `build.gradle.kts`)
  generates Kotlin sources for the `system`/`finances` schemas into
  `build/generated-sources/jooq/main` (package `br.com.investlog.server.jooq`, gitignored) as
  part of `compileKotlin` — see `jooqCodegen`/`startJooqDb`/`stopJooqDb`. `shared/security/UserRepository` is the first consumer, querying
  and updating `system.users` via the generated `USERS` table.
- `jackson-module-kotlin` for Kotlin-aware JSON (de)serialization. `kotlin-reflect` is on the
  classpath for frameworks that need it (jOOQ/Jackson/Spring).
- `kotlin-logging-jvm` (`io.github.oshai:kotlin-logging-jvm`) for structured, Kotlin-idiomatic
  logging via `KotlinLogging.logger {}` (SLF4J-backed).
- Other starters: `actuator`, `cache` (Caffeine), `mail`, `security`, `oauth2-client` (Google
  login), `validation`.

- Spring auto-configures a `JsonMapper` bean as the concrete JSON mapper; `ObjectMapper` is now a more generic base type not meant for direct injection. Needed anywhere you serialize a response body by hand outside the normal controller/`ProblemDetail` pipeline (e.g. `SecurityConfiguration`'s `AccessDeniedHandler`).
- `jooqCodegen` starts a throwaway `postgres:18-alpine` Testcontainer, applies `db/changelog/db.changelog-master.xml` to it via Liquibase, generates jOOQ Kotlin sources from it, then tears the container down.

## A logger gotcha

Gotcha: a class that extends a Spring base type with its own protected `logger`/`log` field (e.g. `ResponseEntityExceptionHandler`) will have that member shadow a file-level `KotlinLogging` property of the same name — calls silently resolve to the wrong overload and fail with a confusing `Argument type mismatch: () -> String vs Throwable!` compile error. Fully qualify the file-level property at the call site (e.g. `br.com.investlog.server.config.logger.error(ex) { }`) when this happens.
