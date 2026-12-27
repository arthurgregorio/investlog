package br.com.investlog.server.wallets.repositories

import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.jooq.finances.enums.WalletKind as JooqWalletKind
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.jooq.finances.tables.references.WALLET_CASH
import br.com.investlog.server.shared.exceptions.NotFoundException
import br.com.investlog.server.shared.utils.pagedModelOf
import br.com.investlog.server.wallets.rest.payloads.WalletKind
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import org.jooq.Condition
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PagedModel
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

@Repository
class WalletRepository(private val dsl: DSLContext) {

    fun findAll(userId: Long, pageable: Pageable): PagedModel<WalletResponse> {
        val content = findWallets(WALLETS.USER_ID.eq(userId), pageable.pageSize, pageable.offset.toInt())

        val total = dsl.fetchCount(dsl.selectFrom(WALLETS).where(WALLETS.USER_ID.eq(userId)))

        return pagedModelOf(content, pageable, total.toLong())
    }

    fun create(userId: Long, name: String, kind: WalletKind, currency: String): WalletResponse {
        val wallet = dsl.insertInto(WALLETS)
            .set(WALLETS.USER_ID, userId)
            .set(WALLETS.NAME, name)
            .set(WALLETS.KIND, kind.jooqWalletKind)
            .set(WALLETS.CURRENCY, currency)
            .returning()
            .fetchSingle()

        return findWallets(WALLETS.ID.eq(wallet.id)).single()
    }

    fun findByExternalId(userId: Long, externalId: UUID): WalletResponse? =
        findWallets(WALLETS.USER_ID.eq(userId).and(WALLETS.EXTERNAL_ID.eq(externalId))).singleOrNull()

    fun findOwnedWallet(userId: Long, externalId: UUID): OwnedWallet? =
        dsl.selectOwnedWallets()
            .where(WALLETS.USER_ID.eq(userId))
            .and(WALLETS.EXTERNAL_ID.eq(externalId))
            .fetchOne { record -> record.toOwnedWallet() }

    fun findInternalId(userId: Long, externalId: UUID): Long? = findOwnedWallet(userId, externalId)?.id

    fun findKind(walletId: Long): JooqWalletKind =
        dsl.select(WALLETS.KIND)
            .from(WALLETS)
            .where(WALLETS.ID.eq(walletId))
            .fetchSingle(WALLETS.KIND)!!

    fun lockWallets(walletIds: Collection<Long>) {
        val lockedIds = dsl.select(WALLETS.ID)
            .from(WALLETS)
            .where(WALLETS.ID.`in`(walletIds))
            .orderBy(WALLETS.ID)
            .forUpdate()
            .fetch(WALLETS.ID)

        if (lockedIds.size < walletIds.distinct().size) throw NotFoundException("Carteira não encontrada")
    }

    fun lockByExternalId(userId: Long, externalId: UUID): Long? =
        dsl.select(WALLETS.ID)
            .from(WALLETS)
            .where(WALLETS.USER_ID.eq(userId))
            .and(WALLETS.EXTERNAL_ID.eq(externalId))
            .forUpdate()
            .fetchOne(WALLETS.ID)

    fun lockAllOfUser(userId: Long) {
        dsl.select(WALLETS.ID)
            .from(WALLETS)
            .where(WALLETS.USER_ID.eq(userId))
            .orderBy(WALLETS.ID)
            .forUpdate()
            .fetch()
    }

    fun update(userId: Long, externalId: UUID, name: String): WalletResponse? {
        val updated = dsl.update(WALLETS)
            .set(WALLETS.NAME, name)
            .set(WALLETS.UPDATED_AT, OffsetDateTime.now())
            .where(WALLETS.USER_ID.eq(userId))
            .and(WALLETS.EXTERNAL_ID.eq(externalId))
            .returning(WALLETS.ID)
            .fetchOne() ?: return null

        return findWallets(WALLETS.ID.eq(updated.id)).single()
    }

    fun deleteByExternalId(userId: Long, externalId: UUID): Int =
        dsl.deleteFrom(WALLETS)
            .where(WALLETS.USER_ID.eq(userId))
            .and(WALLETS.EXTERNAL_ID.eq(externalId))
            .execute()

    private fun findWallets(condition: Condition, limit: Int = 1, offset: Int = 0): List<WalletResponse> {
        val page = dsl.select(
            WALLETS.ID, WALLETS.EXTERNAL_ID, WALLETS.NAME, WALLETS.KIND, WALLETS.CURRENCY, WALLETS.CREATED_AT,
            WALLETS.CASH_RECONCILED,
        )
            .from(WALLETS)
            .where(condition)
            .orderBy(WALLETS.CREATED_AT.desc())
            .limit(limit)
            .offset(offset)
            .asTable("page")
        val pageWalletId = page.field(WALLETS.ID)!!

        val holdings = HOLDINGS_OVERVIEW.`as`("holdings")
        val holdingCount = DSL.count().`as`("holding_count")
        val totalInvested = DSL.coalesce(DSL.sum(holdings.COST_BASIS), BigDecimal.ZERO).`as`("total_invested")
        val positionsValue = DSL.sum(holdings.CURRENT_VALUE).`as`("current_value")
        val totals = DSL.lateral(
            DSL.select(holdingCount, totalInvested, positionsValue)
                .from(holdings)
                .where(holdings.WALLET_ID.eq(pageWalletId))
                .and(holdings.STATUS.eq(HoldingStatus.ACTIVE))
        ).`as`("totals")
        val walletCash = DSL.lateral(
            DSL.select(WALLET_CASH.CASH)
                .from(WALLET_CASH)
                .where(WALLET_CASH.WALLET_ID.eq(pageWalletId))
        ).`as`("cash")

        val invested = totals.field(totalInvested)!!
        val value = totals.field(positionsValue)!!
        val gain = value.minus(invested).`as`("gain")
        val gainPercentage = DSL.`when`(
            invested.ne(BigDecimal.ZERO),
            DSL.round(value.minus(invested).div(invested), PERCENTAGE_SCALE).mul(BigDecimal("100")),
        ).`as`("gain_pct")
        val cash = DSL.coalesce(walletCash.field(WALLET_CASH.CASH)!!, BigDecimal.ZERO).`as`("cash")

        return dsl.select(
            page.field(WALLETS.EXTERNAL_ID), page.field(WALLETS.NAME), page.field(WALLETS.KIND),
            page.field(WALLETS.CURRENCY), page.field(WALLETS.CREATED_AT), page.field(WALLETS.CASH_RECONCILED),
            totals.field(holdingCount), invested, value, gain, gainPercentage, cash,
        )
            .from(page)
            .leftJoin(totals).on(DSL.trueCondition())
            .leftJoin(walletCash).on(DSL.trueCondition())
            .orderBy(page.field(WALLETS.CREATED_AT)!!.desc())
            .fetch { record ->
                val walletCashBalance = record.get(cash)!!
                val valueOfPositions = record.get(value)

                WalletResponse(
                    id = record.get(page.field(WALLETS.EXTERNAL_ID)!!)!!,
                    name = record.get(page.field(WALLETS.NAME)!!)!!,
                    kind = WalletKind.fromText(record.get(page.field(WALLETS.KIND)!!)!!.literal),
                    currency = record.get(page.field(WALLETS.CURRENCY)!!)!!,
                    holdingCount = record.get(totals.field(holdingCount)!!)!!,
                    totalInvested = record.get(invested)!!,
                    currentValue = if (walletCashBalance.signum() == 0) valueOfPositions else (valueOfPositions ?: BigDecimal.ZERO) + walletCashBalance,
                    gain = record.get(gain),
                    gainPct = record.get(gainPercentage),
                    cash = walletCashBalance,
                    cashReconciled = record.get(page.field(WALLETS.CASH_RECONCILED)!!)!!,
                    createdAt = record.get(page.field(WALLETS.CREATED_AT)!!)!!,
                )
            }
    }

    private companion object {
        const val PERCENTAGE_SCALE = 10
    }
}
