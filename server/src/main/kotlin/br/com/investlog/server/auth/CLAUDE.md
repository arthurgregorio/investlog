# Authentication & Authorization

`auth` — `POST /auth/login`, `POST /auth/register`, `GET /auth/session`, `POST /auth/logout`,
`POST /auth/totp/enroll`, `POST /auth/totp/verify`, `POST /auth/forgot-password`,
`POST /auth/recover-password`. `AuthService` owns session establishment
(the *only* code path that issues a session — see `server/CLAUDE.md`); `TotpService` wraps
`dev.samstevens.totp` (QR generation, code verification). `LoginResult` (sealed interface:
`Authenticated`/`EnrollmentRequired`) is `auth`'s own return type, kept in its own file rather
than co-located in `AuthService.kt` — one type per file, even for small/tightly-coupled types.

- **An e-mail is compared without case or surrounding spaces** (issue #773). `String.normalizedEmail()` is applied inside `UserRepository` (every lookup by e-mail, and both inserts) and inside `AttemptKeys`, so case variants share one lockout bucket. A unique index on `lower(email)` backs it.
- **A wrong login must look the same whether or not the e-mail has an account.** `verifyCredentials` always runs bcrypt once, against a throwaway hash of the same cost when there is no password hash (unknown e-mail or Google account), and records the failure in both limiters.
- **Session authorities are computed once at login and never re-evaluated per request.** `AuthService.establishSession` bakes `ROLE_${role}` and `STATUS_${status}` into the session's `Authentication` at login time; `SecurityConfiguration`'s filter chain (`hasAuthority(...)`) only ever checks those cached values, never the database. Concretely: promoting or approving a user takes effect on their *next login*, not immediately, while demoting an admin closes every `@RequiresActiveAdministrator` endpoint at once. Rejecting or deleting a user is different and more urgent — a stale `STATUS_APPROVED` authority would otherwise leave their access open for the rest of that session. That gap is closed by a **second, independent check**: `SecurityContextCurrentUserProvider.getCurrentUser()` reads the user row from the database once per request and session principal, and checks it on every call (every real business service resolves the current user through this, not through the raw session principal). It throws `UserNotApprovedException` the moment status is no longer `APPROVED` — so revocation actually lands on the user's *next real action*, not their next login. `/auth/session` and `/auth/logout` deliberately read the raw session principal instead (so a pending/rejected user can still check their status and log out).
- **A session is bound to the account it was issued for, not to its email.** The live lookup
  in `getCurrentUser()` goes by email, so it also requires the loaded row's `externalId` to equal the
  session principal's; otherwise the account behind the session was deleted and the email has since
  been registered again, and the call fails with the same 401 as a deleted account instead of serving
  the new owner's data to the old session. Keep that comparison if the lookup ever changes.
- `system.users.credentials_version` is incremented by `UserRepository.updatePasswordHash` and `UsersAdminRepository.updatePasswordHash`; the session principal carries the value it was issued with, and `getCurrentUser()` rejects it with the same 401 once the live row's value differs. `ProfileController.changePassword` keeps the changing session usable by rewriting its principal through `SessionPrincipalRefresher` with the user the update returned.
- The filter chain's `ROLE_ADMIN` gate and a plain `@PreAuthorize` both read the authority cached at login, so a blocked, demoted or deleted admin's open session kept every write that never reached `CurrentUserProvider` (configuration toggles, price-sync triggers, type lists, currency rates). `@RequiresActiveAdministrator` adds `ActiveAdministratorGuard.isActiveAdministrator()`, which resolves the live row through `CurrentUserProvider` (so a blocked admin gets the same 403 `pending_approval` and a deleted one the same 401 as `/profile`) and then requires `role == ADMIN`. Path-segment versioning routes `1`, `V1` and `v1.0` to the same controllers as `v1`, and the URL matchers only know `v1`.
- On the shared-admin demo every visitor is the admin, so the client's disabled toggles and buttons protect nothing on their own. `DemoModeGuard.assertNotDemoMode()` runs in `ConfigurationService.update`, `StockPriceSyncController` and `CryptoPriceSyncController` (the sync guard sits in the controller so the scheduled jobs, which call the service directly, are unaffected) and in `MailSettingsService`; each refuses with 403 and `error: demo_mode`. Currency rates and the type lists stay editable in demo mode, as the client allows.
- Every path that takes a password goes through `verifyActiveCredentials`, which rejects a `BLOCKED` account only after the password matched. `/auth/totp/verify` only confirms a pending enrollment and refuses an account whose TOTP is already enabled, so signing in to an enrolled account goes through `/auth/login` alone (issue #489).
- **Trusted devices** (`auth/services/TrustedDeviceService.kt`) let a verified device skip the TOTP
  step. `trust()` issues a random token, stores only its hash via `TrustedDeviceRepository`, and
  sets a `trusted_device` cookie scoped to `path=/private/v1/auth`; `isTrusted()` re-hashes the
  incoming cookie to look the device up. Managed through `GET`/`DELETE /auth/trusted-devices`.
  Skipping TOTP is the whole point, so treat any change here as a change to the second factor. An
  administrator's TOTP reset deletes every trusted device of the account in the same transaction
  (`UsersAdminRepository.resetTotp`), since a cookie issued for the old authenticator must not skip
  the new one (issue #623).
- **Google OAuth** (`auth/security/GoogleLogin{Success,Failure}Handler.kt`,
  `GoogleLinkTokenStore.kt`). The success handler first requires the OIDC attribute `email_verified` to be
  the boolean `true`; anything else (absent, `false`, a string) is the same `oauth_failed` redirect as any
  other Google failure and provisions, logs in and links nothing, so an unverified address can never claim
  or link a local account's email. When a Google account's email already belongs to a local account, the
  success handler does **not** log the user in — it issues a short-lived link token from the
  in-memory `GoogleLinkTokenStore` and redirects to `/login?error=email_in_use&linkToken=…`, which
  is the client's `link` step. `POST /auth/google/link` consumes that token with the account's
  password and funnels through `establishSession` like every other login path. Linking converts the
  account to Google-synced (`password_hash` cleared, no TOTP on later Google logins), which is why the
  link request is a second-factor check too: an account with TOTP enabled must also send `totpCode`
  (unless the device is trusted or `TOTP_REQUIRED` is off), verified through the same `verifyTotpCode`
  and `TotpAttemptLimiter`/`IpAttemptLimiter` counters as `/auth/login`. The store is
  in-memory, so pending links do not survive a restart and do not work across instances.
- **The `prod` and `railway` profiles use `server.forward-headers-strategy: native`, not `framework`** (issue #207). With `framework` the forwarded scheme is applied by a servlet filter inside the application, which is too late for Tomcat's own session cookie: `JSESSIONID` came out without `Secure` behind the proxy while `ResponseCookie.secure(servletRequest.isSecure)` (the trusted-device cookie) was already right. `native` makes Tomcat's `RemoteIpValve` apply `X-Forwarded-Proto` before anything reads the request, so both cookies are `Secure` exactly when the proxy reports https, and the compose stack on plain `http://localhost` still gets cookies without it. The valve only trusts the header from internal addresses, and its default covers Docker's bridge network and Railway's private IPv6 range, so no `internal-proxies` override is needed. `SecureCookiesTest` pins both cookies against a real server.
- **Attempt limiting** (issue #209) has two layers on one `AttemptLockoutTracker` with escalating
  lockouts. `LoginAttemptLimiter` and `TotpAttemptLimiter` are keyed by **email and client address**
  (`AttemptKeys.of`, `email|ip`), so an attacker can only lock their own address out of an account,
  never the account's owner; the settings are `investlog.security.login.*` and `totp.*`. A
  second, per-address limiter, `IpAttemptLimiter` (`investlog.security.ip-lockout.*`, default 20
  failures inside a 15 minute `failure-window`), counts **every** failed login and failed TOTP
  code, including attempts against unknown emails, which is what catches one password sprayed across
  many accounts. It is never cleared by a success, otherwise an attacker could reset it with a login
  to their own account, and its failures expire after the window because it is not tied to one
  account. A locked address gets the same 429 `too_many_login_attempts` the per-account lockout
  returns. The trade-off: a distributed attack on one account from many addresses is no longer slowed
  by the per-account lockout, only by each address's own limit. An admin's TOTP or password reset
  clears every key of that email (`clearAllFor`), whatever address it came from.
- **Registration is rate-limited per address and size-bounded.** `POST /auth/register` is anonymous and
  each call runs a bcrypt hash, an insert and the mail fan-out to the admins, so
  `RegistrationAttemptLimiter` (`investlog.security.registration-limit.*`, default 10 registrations
  inside a 1 hour `failure-window`, then a 15 minute lockout with the same escalation) counts **every**
  registration from an address, successful or not, and answers 429 `too_many_registration_attempts`
  once it is over. It reuses `AttemptLockoutTracker`; the test profile raises the limit so suites that
  register many users are unaffected. `RegisterRequest` caps `name` at 100, `email` at 254 and
  `password` at 128 characters, and `name` may not contain control characters (issue #626). Text that
  reaches a log line from a user (the mail subject and recipients in `MailSender`) goes through
  `String.sanitizedForLog()`, so a name stored before that rule cannot split a log record either.
- **Expired rows are deleted daily** by `auth/scheduler/ExpiredAuthDataScheduler`: trusted devices and password recovery attempts whose `expires_at` has passed. A recovery attempt is only read while it is unexpired, so a new query that looks back further than the link's validity has to change what the job keeps.
- **Password recovery by email** (`auth/services/PasswordRecoveryService.kt`, issue #669) is two public endpoints. `POST /auth/forgot-password` always answers 202 with no body, so it never tells whether an account exists: an unknown email, a Google account, `AdminAccount.EMAIL` and an instance where recovery is not available all store and send nothing. `POST /auth/recover-password` answers 204, or the same 400 `invalid_token` for an unknown, used or expired token, one combined with another email, and one for a Google or main administrator account. `GET /auth/config` reports `passwordRecoveryEnabled` (`PasswordRecoveryService.isAvailable()`: sending enabled, settings complete, demo mode off).
  - Both paths load the account through `UserRepository.findByEmailForUpdate`, which **locks the user's row**. The lock is what makes parallel requests create a single link inside the 5-minute interval, and what keeps a recovery from racing a Google link.
  - `system.password_recovery_attempts` stores only the token's SHA-256 (`SecureTokens`, shared with `TrustedDeviceService`), valid for 3 hours. `markAsUsed` is a single conditional `UPDATE`, so a token works once even when used twice at the same time, and a successful recovery then cancels the account's other unused links (`cancelUnusedOf`). The e-mailed link is `/recover-password#token=…&email=…`: browsers never send what follows the `#`, so the token reaches neither an access log nor a `Referer` header.
  - The new password goes through `UserRepository.updatePasswordHash` (ends every session) and `LoginAttemptLimiter.clearAllFor` with the stored email. TOTP, trusted devices and the account status stay as they were, and no session is issued.
  - `RecoveryAttemptLimiter` (`investlog.security.recovery-limit.*`, `RECOVERY_LIMIT_*`, default 10 requests per address inside a 1 hour window, then a 15 minute lockout with the usual escalation) counts every `forgot-password` call before anything else and answers 429 `too_many_recovery_attempts`.
- **`ClientIpResolver` decides which address that is.** It builds the chain of `X-Forwarded-For`
  entries plus `remoteAddr` and takes the entry `investlog.security.client-ip.trusted-proxy-count`
  positions before the end: `0` by default (compose) and `1` on the `railway` profile (the Railway
  edge in front of nginx). Only `remoteAddr`, as `RemoteIpValve` resolved it under
  `forward-headers-strategy: native` (see above), is trustworthy — any leftover `X-Forwarded-For`
  entries are client-controlled. On the compose stack an attacker whose peer address nginx sees as
  internal (a LAN, Docker-network or VPN/Tailscale client) could prepend a forged `X-Forwarded-For`
  entry that the valve would otherwise walk back to and adopt, becoming the `email|ip` lockout bucket
  (issue #602). So `application-prod.yaml` sets `server.tomcat.remoteip.remote-ip-header:
  X-Real-IP`: nginx overwrites `X-Real-IP` with the real peer (`proxy_set_header X-Real-IP
  $remote_addr`, a single value the client cannot forge), the valve resolves the client from that
  header alone, and with the count at `0` the resolver returns it as `remoteAddr`. The `railway`
  profile keeps `remote-ip-header: X-Forwarded-For` with `trusted-proxy-count: 1`, because there the
  edge — not nginx — appends the client, and `X-Real-IP` would only ever carry nginx's view of the
  edge.
