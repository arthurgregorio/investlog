# `components/fixed-income/`

The pieces of Dashboards › Renda fixa (`views/FixedIncomeView.vue`, #805), all fed by `GET /fixed-income` through the `fixedIncome` store, in the display currency: `FixedIncomeKpis` (four totals), `IssuerWarnings` (one `b-message` per issuer above the FGC ceiling and one per issuer above the user's concentration limit), `IssuerExposureTable` (issuers, the "Sem emissor informado" line and how much of the FGC ceiling each uses) and `MaturityLadder` (one card per year that is not overdue, then the funds grouped as overdue, per year and undated; the grouping is `utils/fixedIncome.ts`).

The view shows an empty card in place of the table when no fund has an issuer, and in place of the ladder when none has a maturity date; with both missing the totals are hidden too. "Ajustar limite" and "Alterar" open `/notifications#concentration`.
