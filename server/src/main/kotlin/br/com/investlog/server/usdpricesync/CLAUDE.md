# USD rate sync

The failure and toggle rules shared by the three price syncs are in `stockpricesync/CLAUDE.md`.

`usdpricesync` — no REST controller. Refreshes the USD reference rate on
`@Scheduled(cron = "0 0 7,18 * * *", zone = "America/Sao_Paulo")`, twice daily.
