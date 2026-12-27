# Testing

- JUnit 5 (`useJUnitPlatform()`, `maxParallelForks = 4`) + `kotlin-test-junit5`. Forks are capped
  (rather than using all available processors) to avoid Docker/Testcontainers connection-pool
  contention when many forks start a Postgres container at once.
- `TestcontainersConfiguration` (`src/test/.../TestcontainersConfiguration.kt`) starts one Postgres
  container per test JVM and hands it to every context as `SharedPostgresConnectionDetails`, so
  Spring caches contexts across classes (`spring.test.context.cache.maxSize` in
  `src/test/resources/spring.properties`). Don't declare the container as a bean: a closing
  context would stop it for every other one.
- `SharedStateResetTestExecutionListener` (registered in `META-INF/spring.factories`) runs before
  each test class, nested ones included, so controller tests can assert exact row counts. It puts
  every table and sequence back to what the migrations and `AdminBootstrapRunner` left
  (`DatabaseBaseline`), then clears every `ConcurrentMap` held by an application bean (attempt
  limiters, `GoogleLinkTokenStore`), the Spring caches, any `MutableClock` bean, the admin session
  cookie, reloads the configuration cache, and drops Liquibase's cached history so a migration test can
  roll back and update the shared database. State kept any other way needs adding to
  `SharedStateReset`. Don't add `@DirtiesContext`.
- A class whose tests change what its own siblings read extends `IsolatedIntegrationTest`, which runs
  the same reset before every test; its setup then goes in `@BeforeEach`, not `@BeforeAll`. Tests must
  not depend on running order.
- `RestClientTestConfiguration` / `AdminSessionCookieInterceptor`
  (`src/test/.../AdminSessionCookieInterceptor.kt`, imported by `BaseIntegrationTest` alongside
  `TestcontainersConfiguration`) auto-authenticates every `RestTestClient` request as the seeded
  admin (it injects the admin session cookie into any request that carries no `Cookie` header), so
  test classes don't need to log in explicitly. To test a non-admin or unauthenticated path, capture
  that user's own session cookie through a real login/TOTP-verify call and pass it with
  `.header("Cookie", cookie)` — the explicit header is what short-circuits the injection.

## Coverage

**The generated jOOQ sources are excluded.** `kover.reports.filters.excludes` removes `br.com.investlog.server.jooq`, the codegen output under `build/generated-sources/jooq/main`. Left in, the line figure drops by about 21 points on the trial run: a swing caused entirely by generated table and record classes nobody wrote and nobody should test. The exclusion lives in the shared filter, so the XML report, the HTML report and `koverVerify` all measure the same set. Nothing else is excluded.

**BRANCH sits lower than the other units** because a large share of the missed branches are the Kotlin compiler's own null checks on `?:` and `?.` in the repository mapping code, not decisions anyone wrote. Raise it by covering the branches that are real decisions, not by chasing the intrinsic ones.

`StatementCounter` (imported through `StatementCountingConfiguration`) records every statement jOOQ runs, a batch counting once. `StatementCountTest` compares the counts for a few rows and many, so a write that goes back to one statement per row fails it.
