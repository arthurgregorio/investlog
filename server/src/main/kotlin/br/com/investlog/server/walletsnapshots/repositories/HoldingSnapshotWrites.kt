package br.com.investlog.server.walletsnapshots.repositories

import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_DAILY_SNAPSHOTS
import org.jooq.DSLContext

fun DSLContext.deleteHoldingSnapshots(kind: WalletKind, holdingId: Long) {
    deleteFrom(HOLDING_DAILY_SNAPSHOTS)
        .where(HOLDING_DAILY_SNAPSHOTS.KIND.eq(kind))
        .and(HOLDING_DAILY_SNAPSHOTS.HOLDING_ID.eq(holdingId))
        .execute()
}

fun DSLContext.reassignHoldingSnapshots(kind: WalletKind, holdingId: Long, walletId: Long) {
    update(HOLDING_DAILY_SNAPSHOTS)
        .set(HOLDING_DAILY_SNAPSHOTS.WALLET_ID, walletId)
        .where(HOLDING_DAILY_SNAPSHOTS.KIND.eq(kind))
        .and(HOLDING_DAILY_SNAPSHOTS.HOLDING_ID.eq(holdingId))
        .execute()
}
