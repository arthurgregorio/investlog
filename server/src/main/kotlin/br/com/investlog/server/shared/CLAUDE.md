# Shared code

`shared/security` — cross-cutting current-user resolution: `CurrentUser` (domain model, with a
nested `CurrentUser.Status` enum — `PENDING`/`APPROVED`/`BLOCKED`), `UserRole`, `AuthProvider`,
`UserRepository` (queries/updates `system.users` via the generated jOOQ `USERS` table),
`AdminBootstrapRunner` (seeds the admin account from `ADMIN_DEFAULT_PASSWORD` on first boot),
and `CurrentUserProvider`/`SecurityContextCurrentUserProvider` — see `auth/CLAUDE.md`, this is more load-bearing than it looks. The provider reads the user row once per request and session principal and keeps it as a request attribute, so the method-security guard and the service share it while a block or a password change still applies on the next request.

`shared/utils` — `pagedModelOf(content, pageable, total)`, the single place jOOQ page results become `org.springframework.data.web.PagedModel<T>` for collection endpoints. It also holds what several packages would otherwise copy: the `America/Sao_Paulo` zone and the `dd/MM/yyyy` format (`SaoPaulo.kt`), `BigDecimal.normalized()`, and the column of `results` and `reinvestments` that points at a holding of each `WalletKind` (`HoldingForeignKeys.kt`). The lookup of a user's wallet by external id is `WalletRepository.findOwnedWallet`.

`shared/exceptions` — domain exceptions. Each one extends `DomainException` and declares its `status`
and, when the client needs to tell it apart, its `errorCode`; one that adds response properties
overrides `responseProperties()`. `GlobalExceptionHandler` turns any of them into a `ProblemDetail`
without knowing the subclass, so a new exception needs no change there.

- `spring-data-commons` provides `Pageable`/`Page`/`PagedModel` and the MVC argument-resolver
  auto-configuration for paginated collection endpoints (default page size 20, configured via
  `spring.data.web.pageable.default-page-size`).
