# IPCA sync

`ipcasync` — no REST controller. Keeps `finances.ipca_index`, the monthly IPCA variation in percent (BCB SGS series 433, `shared/http/bcb/SgsSeriesClient`), on `@Scheduled(cron = "0 30 7 * * *", zone = "America/Sao_Paulo")`, gated by `ipca_sync_enabled` (off by default).

A run makes no request when the previous calendar month is already stored. Otherwise it asks from the month after the latest stored one, or from 60 months back on an empty table. The API answers 404 for a window with no values, which means nothing new and is not an error. No transaction is open while the API answers.
