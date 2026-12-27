# Testing

- JUnit 5 (`useJUnitPlatform()`, `maxParallelForks = 4`) + `kotlin-test-junit5`. Forks are capped
  (rather than using all available processors) to avoid Docker/Testcontainers connection-pool
  contention when many forks start a Postgres container at once.
- `TestcontainersConfiguration` (`src/test/.../TestcontainersConfiguration.kt`) registers a
  Postgres `@ServiceConnection` testcontainer; `BaseIntegrationTest` imports it for
  `@SpringBootTest` and carries `@DirtiesContext(classMode = AFTER_CLASS)` so
  each test class gets its own fresh container/schema — controller test classes assert exact row
  counts assuming a clean table at class start, and the Spring test-context cache would otherwise
  share one container/database across classes with identical `@SpringBootTest` config.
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
