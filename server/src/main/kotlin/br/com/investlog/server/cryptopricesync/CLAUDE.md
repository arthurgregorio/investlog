# Crypto price sync

The failure and toggle rules shared by the three price syncs are in `stockpricesync/CLAUDE.md`.

`cryptopricesync` — mirrors `stockpricesync`'s shape (repository/services/scheduler/rest, no
`domain/` layer) but syncs on `@Scheduled(cron = "0 0 * * * *")`, every hour 24/7 since crypto
markets don't close, gated the same way by `ConfigurationKey.CRYPTO_PRICE_SYNC_ENABLED` and a
`POST /crypto-price-sync` admin-only manual trigger (`@RequiresActiveAdministrator`,
same as `/stock-price-sync`). The price source is CoinGecko's free, keyless
`/simple/price`, but unlike brapi.dev's stock tickers, crypto ticker symbols are **not**
globally unique on CoinGecko — e.g. `btc` and `eth` each match 10+ unrelated coins (verified
against the live `/coins/list`) — so `CryptoPriceSyncService.syncPrices()` never queries
`/simple/price` by symbol directly. It first resolves each distinct ticker in
`finances.crypto_holdings` to CoinGecko's canonical coin id via `GET
/coins/markets?vs_currency=usd&symbols={tickers}&order=market_cap_desc`, which returns exactly
one, market-cap-ranked row per symbol (CoinGecko's own disambiguation, not a local heuristic).
That resolve call goes through `CoinGeckoSymbolResolver`, a separate `@Service` (not a method on
`CryptoPriceSyncService` itself) so its `@Cacheable` annotation actually takes effect — Spring's
proxy-based caching is a no-op on self-invocation, so cross-bean placement is load-bearing, not
a style choice. The cache (`CachingConfiguration`, Caffeine, 10-minute `expireAfterWrite`, keyed by the
sorted distinct ticker list) exists to collapse repeat resolves within a burst of manual
triggers; it's always fully expired well before the next hourly run. Only the resolve step is
cached — the subsequent `GET /simple/price?ids={resolved ids}&vs_currencies={wallet currencies}`
call is never cached, so the price actually written is always fresh. A ticker CoinGecko has no
match for (typo, delisted) is skipped with a warning and keeps its last-known price, same
fallback as `stockpricesync`. The two CoinGecko calls are shared by every tenant, so the run
isolates its inputs: tickers and wallet currencies that do not match `^[A-Za-z0-9]{1,20}$` and
`^[A-Za-z]{3,5}$` are dropped and logged before any call, and when CoinGecko answers a batch with
400/404/414/422 the service retries one ticker (resolve) or one currency (prices) at a time and
skips only the one that fails, while a 5xx, 429 or network error still skips the run. A run where no
resolve or no price request succeeded is logged once as failed and `syncPrices()` returns `false`, so
the scheduler logs no completion; the manual trigger still answers 204. At the API
boundary the wallet `currency` is the `CurrencyCode` enum (`WalletCreateRequest`), and the crypto
`ticker` carries the same pattern plus `@Size` (`CryptoHoldingCreateRequest`,
`CryptoHoldingUpdateRequest`). Wallets stored before that can still hold another currency.
`CoinGeckoClient` lives in `cryptopricesync/http` (not `shared/`,
unlike `StocksClient` — CoinGecko has no other consumer in this codebase) and is registered via
`@ImportHttpServices(group = "coingecko")` in `config/http/CoinGeckoHttpClientsConfiguration`, base URL
set programmatically via `RestClientHttpServiceGroupConfigurer` for the same reason documented
for brapi in `stockpricesync/CLAUDE.md` — no `spring.http.serviceclient.*` Boot auto-configuration exists in 4.1.0. Base
URL and the auth header name are plain properties with their real defaults declared once, in
`application.yaml` (`investlog.coingecko.base-url`/`api-key-header`, defaulting to
`api.coingecko.com`/`x-cg-demo-api-key`) — not a plan/tier abstraction, and not duplicated as
constants in `CoinGeckoHttpClientsConfiguration`. A paid CoinGecko Pro account sets
`COINGECKO_BASE_URL` and `COINGECKO_API_KEY_HEADER` (`https://pro-api.coingecko.com/api/v3` /
`x-cg-pro-api-key`); the two are deliberately **not** passed through `build-from-source/compose.yaml` the way `COINGECKO_KEY` is —
its `environment:` block always sets whatever it lists, blank or not, and Spring's
`${VAR:default}` only falls back on a fully-absent key, not an empty one, so a blank passthrough
would silently override the YAML default with an empty string and break the `RestClient` with
`URI with undefined scheme`. Skipping them there keeps the key genuinely absent for
the packaged stack, so `application.yaml`'s default actually applies; a Pro-plan user adds
both variables in their own Compose customization instead. The header is
added only when `investlog.coingecko.api-key`/`COINGECKO_KEY` is non-blank; both endpoints used
here work fully keyless on the demo tier, a key just raises the
practical rate ceiling. `CryptoPriceSyncRepository` reads each `ACTIVE` holding with its wallet currency
(joined through `finances.wallets`, filtered to `kind = 'CRYPTO'`) and prices it by ticker **and** that currency since, unlike stocks which are
always BRL on B3, a crypto wallet can be BRL or USD — the same ticker can need two different
prices written to two different sets of rows in the same sync run. Tests stub both CoinGecko
endpoints with WireMock, including a fixture that only returns the canonical coin for a
collision-prone symbol, asserting the service trusts CoinGecko's resolved id rather than the raw
ticker.
