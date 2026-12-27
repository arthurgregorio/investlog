package br.com.investlog.server.walletmoves.repositories

import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.jooq.finances.tables.references.WALLET_MOVES
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import java.time.LocalDate
import java.util.UUID

@Repository
class WalletMoveRepository(private val dsl: DSLContext) {

    fun findWallet(userId: Long, externalId: UUID): MoveWallet? =
        dsl.select(WALLETS.ID, WALLETS.KIND, WALLETS.CURRENCY)
            .from(WALLETS)
            .where(WALLETS.USER_ID.eq(userId))
            .and(WALLETS.EXTERNAL_ID.eq(externalId))
            .fetchOne { record ->
                MoveWallet(
                    id = record.get(WALLETS.ID)!!,
                    kind = record.get(WALLETS.KIND)!!,
                    currency = record.get(WALLETS.CURRENCY)!!,
                )
            }

    fun insertAll(origin: MoveWallet, destination: MoveWallet, moves: List<WalletMoveRecord>, movedAt: LocalDate) {
        moves.fold(
            dsl.insertInto(
                WALLET_MOVES,
                WALLET_MOVES.ORIGIN_WALLET_ID,
                WALLET_MOVES.DESTINATION_WALLET_ID,
                WALLET_MOVES.KIND,
                WALLET_MOVES.ORIGIN_HOLDING_EXTERNAL_ID,
                WALLET_MOVES.DESTINATION_HOLDING_EXTERNAL_ID,
                WALLET_MOVES.HOLDING_NAME,
                WALLET_MOVES.TICKER,
                WALLET_MOVES.QUANTITY,
                WALLET_MOVES.MOVED_AT,
            )
        ) { insert, move ->
            insert.values(
                origin.id,
                destination.id,
                move.holding.kind,
                move.holding.externalId,
                move.destinationHolding.externalId,
                move.holding.name,
                move.holding.ticker,
                move.quantity,
                movedAt,
            )
        }
            .execute()
    }
}
