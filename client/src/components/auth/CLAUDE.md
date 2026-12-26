# Login, password recovery and session flow

`AuthLayout`, the page shared by `LoginView`, `ForgotPasswordView` and `RecoverPasswordView` (`AuthAside` beside the `auth-card`, with the brand, title and subtitle above the slot), and `BackToLoginButton`; `LoginView`'s steps — `CredentialsStep`, `RegisterStep`, `TotpEnrollStep`, `TotpVerifyStep`, `GoogleLinkStep`, and the shared `TotpCodeInput`; all props in and events out, the flow lives in `useLoginFlow`

`router/index.ts`'s `beforeEach` guard drives the whole flow off `auth.session`: no session on a non-public route → `/login`; session with `status !== 'APPROVED'` → `/pending-approval`; non-admin on `/settings` → `/overview`. `App.vue` renders the shell only for an approved session on a non-public route. Login and logout navigate in-app: logout replaces the route with `/login` while `auth.endingSession` lets it past the guard, and only then clears the session and calls `resetUserStores()`, so a protected page never renders without its shell. Both `<RouterView>`s fade their page (`.page-*` in `styles.css`, keyed by `route.path` so query-only changes don't fade). `LoginView.vue` is a single 5-step state machine (`credentials`/`register`/`enroll`/`totp`/`link`) driven by one `step` ref in `useLoginFlow`, rendering one `components/auth/` step at a time, not five separate views. The Google button starts from the `credentials` step, but `link` **is** a real step: the server redirects there with `?error=email_in_use&linkToken=…` when the Google account's email already belongs to a local account, and the step collects that account's password to attach the two.

Password recovery (#670) is two public views on the same `AuthLayout`. `/forgot-password` waits for
`GET /auth/config` before showing anything but its title: with `passwordRecoveryEnabled` false it has
no form and points to an administrator, and the login hides "Esqueci a senha". Its answer is the same
for every address. `/recover-password#token=…&email=…` carries the token after the `#`, which browsers
never send, so it stays out of nginx's access log. Two links differ only in that hash, so opening
another one in the same tab neither reloads the page nor remounts the view: it watches the hash, and
ignores it once the route is no longer its own, because the leaving page re-renders during the route
fade. A missing parameter or an `invalid_token` answer replaces the form with the invalid-link state.
Success creates no session and ends on
`/login?reason=password-recovered`, through `auth.expireSession` when this browser still had one,
since the guard would otherwise send it away from the login.

`TrustedDevicesModal.vue` (backed by the `trustedDevices` store) lists the devices allowed to skip
TOTP and revokes them. The cookie the server sets is `HttpOnly` and scoped to `/private/v1/auth`, so
the client can never read or clear it directly — revoking is always a server call, never a local
cookie delete.
