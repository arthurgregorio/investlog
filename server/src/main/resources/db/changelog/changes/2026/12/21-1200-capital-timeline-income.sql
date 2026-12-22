CREATE OR REPLACE VIEW finances.capital_timeline AS
SELECT
    wallets.id AS wallet_id,
    wallets.user_id,
    date_trunc('month', replay.event_date::TIMESTAMP)::DATE AS month,
    CASE replay.event_type
        WHEN 'TRANSFER_IN' THEN replay.amount
        WHEN 'TRANSFER_OUT' THEN -replay.amount
        WHEN 'CASH_WITHDRAWAL' THEN -replay.amount
        ELSE replay.new_money
    END AS own_money_amount,
    0::NUMERIC AS reinvested_profit_amount,
    COALESCE(currency_rates.rate, 1) AS rate
FROM finances.wallets
CROSS JOIN LATERAL finances.wallet_cash_replay(wallets.id) AS replay
LEFT JOIN finances.currency_rates ON currency_rates.currency_code = wallets.currency
WHERE replay.event_type NOT IN ('WITHDRAWAL', 'INCOME')

UNION ALL

SELECT
    wallets.id,
    wallets.user_id,
    date_trunc('month', stock_lots.lot_date::TIMESTAMP)::DATE,
    stock_lots.purchase_amount,
    0::NUMERIC,
    COALESCE(currency_rates.rate, 1)
FROM finances.stock_lots
JOIN finances.stock_holdings ON stock_holdings.id = stock_lots.stock_holding_id
JOIN finances.wallets ON wallets.id = stock_holdings.wallet_id
LEFT JOIN finances.currency_rates ON currency_rates.currency_code = wallets.currency
WHERE stock_lots.origin IN ('MOVE', 'REINVESTMENT')
  AND stock_lots.purchase_amount IS NOT NULL

UNION ALL

SELECT
    wallets.id,
    wallets.user_id,
    date_trunc('month', crypto_lots.lot_date::TIMESTAMP)::DATE,
    crypto_lots.purchase_amount,
    0::NUMERIC,
    COALESCE(currency_rates.rate, 1)
FROM finances.crypto_lots
JOIN finances.crypto_holdings ON crypto_holdings.id = crypto_lots.crypto_holding_id
JOIN finances.wallets ON wallets.id = crypto_holdings.wallet_id
LEFT JOIN finances.currency_rates ON currency_rates.currency_code = wallets.currency
WHERE crypto_lots.origin IN ('MOVE', 'REINVESTMENT')
  AND crypto_lots.purchase_amount IS NOT NULL

UNION ALL

SELECT
    wallets.id,
    wallets.user_id,
    date_trunc('month', fund_contributions.contribution_date::TIMESTAMP)::DATE,
    fund_contributions.purchase_amount,
    0::NUMERIC,
    COALESCE(currency_rates.rate, 1)
FROM finances.fund_contributions
JOIN finances.fund_holdings ON fund_holdings.id = fund_contributions.fund_holding_id
JOIN finances.wallets ON wallets.id = fund_holdings.wallet_id
LEFT JOIN finances.currency_rates ON currency_rates.currency_code = wallets.currency
WHERE fund_contributions.origin IN ('MOVE', 'REINVESTMENT')
  AND fund_contributions.purchase_amount IS NOT NULL

UNION ALL

SELECT
    wallets.id,
    wallets.user_id,
    date_trunc('month', results.result_date::TIMESTAMP)::DATE,
    CASE WHEN results.result_type = 'REINVESTMENT' THEN -results.net_amount ELSE 0 END,
    results.profit,
    COALESCE(currency_rates.rate, 1)
FROM finances.results
LEFT JOIN finances.stock_holdings ON stock_holdings.id = results.stock_holding_id
LEFT JOIN finances.crypto_holdings ON crypto_holdings.id = results.crypto_holding_id
LEFT JOIN finances.fund_holdings ON fund_holdings.id = results.fund_holding_id
JOIN finances.wallets ON wallets.id = COALESCE(
    stock_holdings.wallet_id,
    crypto_holdings.wallet_id,
    fund_holdings.wallet_id
)
LEFT JOIN finances.currency_rates ON currency_rates.currency_code = wallets.currency

UNION ALL

SELECT
    wallets.id,
    wallets.user_id,
    date_trunc('month', stock_income.income_date::TIMESTAMP)::DATE,
    0::NUMERIC,
    stock_income.net_amount,
    COALESCE(currency_rates.rate, 1)
FROM finances.stock_income
JOIN finances.stock_holdings ON stock_holdings.id = stock_income.stock_holding_id
JOIN finances.wallets ON wallets.id = stock_holdings.wallet_id
LEFT JOIN finances.currency_rates ON currency_rates.currency_code = wallets.currency;
