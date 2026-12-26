-- Resets the Railway demo database to a clean, curated state.
--
-- Runs exclusively as the `investlog-demo-reset` Railway service (deploy.cronSchedule,
-- 3am UTC daily) — no application code in server/ triggers or depends on this. Not intended
-- for local dev or prod: it deletes every non-admin account and reloads admin's sample data
-- from scratch. admin@admin.com's login credentials and non-financial profile fields (name,
-- accent color, preferred currency, avatar) are untouched — only financial/demo data resets.
--
-- Order matters: wallets must go first (cascades to every holding/lot/contribution, admin's
-- included), so holding_types/segments have no remaining holding references and non-admin
-- users have no remaining wallet reference (finances.wallets.user_id has no ON DELETE CASCADE).
--
-- Wrapped in one transaction (with ON_ERROR_STOP=1 in the invoking psql call, see
-- Dockerfile.reset) so a failure at any step — including inside sample-data.sql — rolls back
-- the whole reset instead of leaving the demo wiped but not reloaded.

BEGIN;

-- 1. Wipe every wallet (and, via ON DELETE CASCADE, every holding/lot/contribution) for every
--    user, including admin. Wallet moves only SET NULL on wallet delete, so they go explicitly.
DELETE FROM finances.wallet_moves;
DELETE FROM finances.wallets;

-- 1b. Every strategy but each user's default "Sem estratégia" (its classes cascade). This has to
--     follow the wallet wipe: holdings point at their class ON DELETE RESTRICT, so a class can only
--     go once no holding references it. sample-data.sql recreates admin's strategies.
DELETE FROM finances.strategies WHERE NOT is_default;

-- 2. Global holding types (every kind) and segments — finances.holding_types/segments carry no
--    user_id, and deleting them is safe now that no holding references them. The migration's own
--    "Cripto" type goes too and sample-data.sql recreates it.
DELETE FROM finances.segments;
DELETE FROM finances.holding_types;

-- 3. Global currency rates. BRL is the base; USD is pinned to the rate the seeded USD wallet was
--    priced against, instead of Liquibase's default (24-1200-make-settings-global.xml,
--    changeset 24-1200-9).
DELETE FROM finances.currency_rates;
INSERT INTO finances.currency_rates (currency_code, rate, is_base)
VALUES ('BRL', 1, true), ('USD', 5.18, false);

-- 3b. The IPCA series is global and sample-data.sql only fills the months it does not find, so the demo's
--     goals are reloaded against the same values every night.
DELETE FROM finances.ipca_index;

-- 4. Every non-admin account. Safe now that all non-admin wallets are already gone —
--    deleting a user with a remaining wallet would otherwise violate wallets.user_id's FK.
--    trusted_devices.user_id has no ON DELETE CASCADE either, so their devices go first.
DELETE FROM system.trusted_devices
WHERE user_id IN (SELECT id FROM system.users WHERE email <> 'admin@admin.com');
DELETE FROM system.users WHERE email <> 'admin@admin.com';

-- 5. Recreate admin's sample wallets, holdings, lots, and snapshot history. \ir resolves relative to this
--    script's own location rather than psql's working directory.
\ir sample-data.sql

COMMIT;
