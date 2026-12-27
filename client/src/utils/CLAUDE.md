# Utilities

## Static presentation maps (`walletTypes.ts`)

`WALLET_TYPES: Record<WalletKind, WalletTypeMeta>` — accent colors, labels, icons per kind.
`badgeColor(ticker, kind)` — consistent hash-derived badge color per ticker.

## The rest of `src/utils/`

The rest of `src/utils/`: `apiErrors.ts` (`fieldValidationMessage` pulls the field message out of a
400 `ProblemDetail` so modals can show it inline; `failureMessage` also reads the server's `detail` at any status, for the forms that show every failure themselves), `passwordRules.ts` (the length bounds and
requirement checks `PasswordRequirementHint` renders), `escapeHtml.ts` (behind `safeHtml` in `useConfirmDialog` and the api client's error toast, because Buefy renders both messages with `innerHTML`), `userStatus.ts` (`statusTagType`, the tag colour per `UserStatus`, and `statusLabel`/`roleLabel`, the PT-BR names shown instead of the enum values), `holdingLabels.ts` (`holdingTypeLabel`, the type tag text of a holding: its asset type, else "Ação", "Cripto" or "Fundo" for its kind),
`saveBlob.ts` (saves a `Blob` through a temporary `<a download>`, used by `ExportReportModal`), `sortHoldingsByDisplayName.ts` (`holdingDisplayName`, ticker or else name, and the
pt-BR case-insensitive, numeric-aware A→Z order every holding picker uses), `investmentSort.ts` (the investments table sort keys, `DEFAULT_SORT` of Resultado highest first, the `nextSort` toggle and the `sortParam` `"<key>,<direction>"` string, shared by `useInvestmentFilters` and `WalletDetailView`), `appVersion.ts` (`APP_VERSION` from `VITE_APP_VERSION`, `'dev'` when
unset), `holdingLedger.ts` (`toLedgerRow`, one history entry as the drawer lists it, signing an exit's quantity, and `LEDGER_PAGE_SIZE`), `incomeLabels.ts` (the pt-BR name of each payment type),
`typedDate.ts` (`parseTypedDate`, what `DateInput` accepts typed: `dd/mm/yyyy` or eight digits),
`baseCurrency.ts` (`BASE_CURRENCY`, the fixed base of every exchange rate, not the display currency),
`isoDate.ts` (`toIsoDate`, the `yyyy-MM-dd` a form sends, taken from the date's local day; `fromIsoDate` reads it back as that local day, and `toDayNumber`/`fromDayNumber` count calendar days independently of the time zone, for the chart axis),
`maturity.ts` (a fund's maturity: `maturityText` with the day count inside `NEAR_MATURITY_DAYS`, `maturityToneClass` amber then red, `maturityDateText`/`nameWithMaturity` for pickers, and the tie-break `sortHoldingsByDisplayName` uses),
`goalLabels.ts` (the goal types' names, subtitles and titles), `goalProgress.ts` (the goal's status tag, caption and KPI cards), `goalSeries.ts` (the goal chart's points, range, legend and note),
`goalList.ts` (the icon, bar colour and row texts of a goal in the rail and on Visão geral), `strategyColor.ts` (a strategy's rail dot colour), 
`fundAttributes.ts` (the pt-BR names of a fund's liquidity and FGC coverage), `valueDate.ts` (`valueDateNote`, how old a fund's current value is, for the drawer and the table row; amber after `STALE_VALUE_DAYS`, nothing without a value),
`demoCredentials.ts` (the seeded demo login, used by `useLoginFlow` and `EmailSettingsView`).
