# Shared code

`shared/security` — cross-cutting current-user resolution: `CurrentUser` (domain model, with a
nested `CurrentUser.Status` enum — `PENDING`/`APPROVED`/`BLOCKED`), `UserRole`, `AuthProvider`,
`UserRepository` (queries/updates `system.users` via the generated jOOQ `USERS` table),
`AdminBootstrapRunner` (seeds the admin account from `ADMIN_DEFAULT_PASSWORD` on first boot),
and `CurrentUserProvider`/`SecurityContextCurrentUserProvider` — see `auth/CLAUDE.md`, this is more load-bearing than it looks. The provider reads the user row once per request and session principal and keeps it as a request attribute, so the method-security guard and the service share it while a block or a password change still applies on the next request.

`shared/utils` — `pagedModelOf(content, pageable, total)`, the single place jOOQ page results become `org.springframework.data.web.PagedModel<T>` for collection endpoints.

`shared/exceptions` — domain exceptions (`NotFoundException`, `InvalidCredentialsException`,
`InvalidTotpCodeException`, `TotpAlreadyEnabledException`, `TotpRequiredException`,
`UserNotApprovedException`, `SelfActionNotAllowedException`), each mapped by
`GlobalExceptionHandler` to a `ProblemDetail`.

- `spring-data-commons` provides `Pageable`/`Page`/`PagedModel` and the MVC argument-resolver
  auto-configuration for paginated collection endpoints (default page size 20, configured via
  `spring.data.web.pageable.default-page-size`).
