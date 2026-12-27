UPDATE finances.fund_holdings
SET current_value_updated_on = COALESCE(
    (
        SELECT MAX(changes.snapshot_date)
        FROM (
            SELECT
                snapshot_date,
                current_value,
                LAG(snapshot_date) OVER (ORDER BY snapshot_date) AS previous_date,
                LAG(current_value) OVER (ORDER BY snapshot_date) AS previous_value
            FROM finances.holding_daily_snapshots
            WHERE kind = 'FUNDS'
              AND holding_id = fund_holdings.id
        ) AS changes
        WHERE changes.previous_date IS NOT NULL
          AND changes.current_value IS DISTINCT FROM changes.previous_value
    ),
    (fund_holdings.updated_at AT TIME ZONE 'America/Sao_Paulo')::DATE
);
