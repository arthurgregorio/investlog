# Stock price sync

Three schedulers refresh prices in place, each gated by its own `ConfigurationKey` toggle
(`STOCK_`/`CRYPTO_`/`USD_PRICE_SYNC_ENABLED`) read through `configurations`. `stockpricesync` and
`cryptopricesync` each expose one admin-only manual trigger; `usdpricesync` has no controller at
all. All three share the same failure rule: a ticker that 404s, times out or otherwise fails is
logged as a warning and skipped, keeping its last-known price, so one bad ticker never blocks a run.

`stockpricesync` — `StockPriceSyncScheduler` runs
`@Scheduled(cron = "0 0 10-18 * * MON-FRI", zone = "America/Sao_Paulo")` (B3 trading hours only)
and calls `StockPriceSyncService.syncPrices()`, which fetches every distinct `ticker` of the `ACTIVE`
rows in `finances.stock_holdings` and calls the `StocksClient` HTTP service (`GET
/v2/stocks/quote?symbols={ticker}` on [brapi.dev](https://brapi.dev/) — the current documented
endpoint; the legacy `/api/quote/{ticker}` still works but is explicitly called out as legacy in
brapi's own docs — one call per ticker, price nested under `results[].data.regularMarketPrice`)
to refresh `current_price`/`updated_at`. None of the three price syncs holds a transaction while its API
answers: they read, call, then write in one statement. The stock and crypto `UPDATE … FROM (VALUES …)`
only touches a holding that is still `ACTIVE`, with the same ticker and price it had when it was read, so
an edit made during the run wins. The read goes through `TransactionTemplate` because, under `NOT_SUPPORTED`, a bare query keeps its pooled
connection bound until the method returns. `StocksClient` lives in
`shared/http/brapi` rather than inside `stockpricesync` itself — it's a reusable brapi.dev
client, not owned by this one sync job — and is registered via `@ImportHttpServices(group =
"brapi")` in `config/http/BrApiHttpClientsConfiguration`; **Spring Boot
4.1.0 has no `spring.http.serviceclient.*` auto-configuration** (verified against the shipped
jars — no such properties exist), so the base URL and the `Authorization: Bearer
${investlog.brapi.token}` header (from `BRAPI_TOKEN` — brapi requires a token unlike CoinGecko's
keyless `/simple/price`) are set programmatically on the group's `RestClient.Builder` via a
`RestClientHttpServiceGroupConfigurer` bean, sourced from `investlog.brapi.base-url`/
`investlog.brapi.token`, not from Boot-managed YAML properties.
`config/core/SchedulingConfiguration` (`@EnableScheduling @Profile("!test")`) keeps the cron disabled during
tests; tests call `syncPrices()` directly and stub brapi with WireMock rather than a
hand-written fake (this codebase uses no object-mocking framework, but WireMock stubs HTTP, not
Kotlin objects, so it fits) — `org.wiremock:wiremock-standalone` (not the bare `wiremock`
artifact) is required, since the bare artifact's transitive Jetty version gets silently
mangled by Spring's dependency-management BOM. The manual `PATCH
/wallets/{walletId}/stock-holdings/{holdingId}` endpoint in `stockholdings` still works as an
override — a hand-edited price is simply overwritten again on a later scheduled run.
