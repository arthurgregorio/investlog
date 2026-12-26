package br.com.investlog.server.shared

import org.jooq.DSLContext

fun DSLContext.openTransactions(): Int =
    fetchSingle(
        "SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() AND state LIKE 'idle in transaction%'",
    ).get(0, Int::class.java)
