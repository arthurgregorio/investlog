package br.com.investlog.server.fundholdings.repositories

import br.com.investlog.server.fundholdings.rest.payloads.ContributionCreateRequest
import br.com.investlog.server.fundholdings.rest.payloads.FgcCoverage
import br.com.investlog.server.fundholdings.rest.payloads.FundLiquidity
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.fundholdings.services.MaturityCalendar
import br.com.investlog.server.holdingledger.repositories.HoldingFigureFields
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.FUND_CONTRIBUTIONS
import br.com.investlog.server.jooq.finances.tables.references.FUND_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_TYPES
import br.com.investlog.server.jooq.finances.tables.references.SEGMENTS
import br.com.investlog.server.jooq.finances.tables.references.STRATEGIES
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_CLASSES
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.walletsnapshots.repositories.deleteHoldingSnapshots
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

@Repository
class FundHoldingRepository(
    private val dsl: DSLContext,
    private val maturityCalendar: MaturityCalendar,
) {

    fun create(
        walletInternalId: Long,
        typeInternalId: Long,
        segmentInternalId: Long?,
        strategyClassInternalId: Long?,
        name: String,
        currentValue: BigDecimal?,
        administrationFeeRate: BigDecimal?,
        performanceFeeRate: BigDecimal?,
        maturityDate: LocalDate?,
        issuer: String?,
        liquidity: FundLiquidity?,
        fgcCoverage: FgcCoverage?,
        contribution: ContributionCreateRequest
    ): FundHoldingResponse {
        val holdingId = dsl.insertInto(FUND_HOLDINGS)
            .set(FUND_HOLDINGS.WALLET_ID, walletInternalId)
            .set(FUND_HOLDINGS.HOLDING_TYPE_ID, typeInternalId)
            .set(FUND_HOLDINGS.SEGMENT_ID, segmentInternalId)
            .set(FUND_HOLDINGS.STRATEGY_CLASS_ID, strategyClassInternalId)
            .set(FUND_HOLDINGS.NAME, name)
            .set(FUND_HOLDINGS.CURRENT_VALUE, currentValue)
            .set(FUND_HOLDINGS.ADMINISTRATION_FEE_RATE, administrationFeeRate)
            .set(FUND_HOLDINGS.PERFORMANCE_FEE_RATE, performanceFeeRate)
            .set(FUND_HOLDINGS.MATURITY_DATE, maturityDate)
            .set(FUND_HOLDINGS.ISSUER, issuer)
            .set(FUND_HOLDINGS.LIQUIDITY, liquidity?.stored)
            .set(FUND_HOLDINGS.FGC_COVERAGE, fgcCoverage?.stored)
            .set(FUND_HOLDINGS.CURRENT_VALUE_UPDATED_ON, maturityCalendar.today())
            .returning(FUND_HOLDINGS.ID)
            .fetchSingle(FUND_HOLDINGS.ID)!!

        dsl.insertInto(FUND_CONTRIBUTIONS)
            .set(FUND_CONTRIBUTIONS.FUND_HOLDING_ID, holdingId)
            .set(FUND_CONTRIBUTIONS.CONTRIBUTION_DATE, contribution.contributionDate)
            .set(FUND_CONTRIBUTIONS.AMOUNT, contribution.amount)
            .execute()

        return findByInternalId(holdingId, walletInternalId)!!
    }

    fun findByExternalId(walletInternalId: Long, externalId: UUID): FundHoldingResponse? {
        val internalId = findInternalId(walletInternalId, externalId) ?: return null
        return findByInternalId(internalId, walletInternalId)
    }

    fun findInternalId(walletInternalId: Long, externalId: UUID): Long? =
        dsl.select(FUND_HOLDINGS.ID)
            .from(FUND_HOLDINGS)
            .where(FUND_HOLDINGS.WALLET_ID.eq(walletInternalId))
            .and(FUND_HOLDINGS.EXTERNAL_ID.eq(externalId))
            .fetchOne(FUND_HOLDINGS.ID)

    fun isFrozen(internalId: Long): Boolean =
        dsl.select(FUND_HOLDINGS.FROZEN)
            .from(FUND_HOLDINGS)
            .where(FUND_HOLDINGS.ID.eq(internalId))
            .fetchSingle(FUND_HOLDINGS.FROZEN)!!

    fun updateDetails(
        holdingInternalId: Long,
        typeInternalId: Long,
        segmentInternalId: Long?,
        name: String,
        maturityDate: LocalDate?,
        administrationFeeRate: BigDecimal?,
        performanceFeeRate: BigDecimal?,
        issuer: String?,
        liquidity: FundLiquidity?,
        fgcCoverage: FgcCoverage?,
    ) {
        dsl.update(FUND_HOLDINGS)
            .set(FUND_HOLDINGS.HOLDING_TYPE_ID, typeInternalId)
            .set(FUND_HOLDINGS.SEGMENT_ID, segmentInternalId)
            .set(FUND_HOLDINGS.NAME, name)
            .set(FUND_HOLDINGS.MATURITY_DATE, maturityDate)
            .set(FUND_HOLDINGS.ADMINISTRATION_FEE_RATE, administrationFeeRate)
            .set(FUND_HOLDINGS.PERFORMANCE_FEE_RATE, performanceFeeRate)
            .set(FUND_HOLDINGS.ISSUER, issuer)
            .set(FUND_HOLDINGS.LIQUIDITY, liquidity?.stored)
            .set(FUND_HOLDINGS.FGC_COVERAGE, fgcCoverage?.stored)
            .set(FUND_HOLDINGS.UPDATED_AT, OffsetDateTime.now())
            .where(FUND_HOLDINGS.ID.eq(holdingInternalId))
            .execute()
    }

    fun update(
        walletInternalId: Long,
        externalId: UUID,
        currentValue: BigDecimal?,
        frozen: Boolean?,
    ): FundHoldingResponse? {
        val existing = dsl.selectFrom(FUND_HOLDINGS)
            .where(FUND_HOLDINGS.WALLET_ID.eq(walletInternalId))
            .and(FUND_HOLDINGS.EXTERNAL_ID.eq(externalId))
            .fetchOne() ?: return null

        dsl.update(FUND_HOLDINGS)
            .set(FUND_HOLDINGS.CURRENT_VALUE, currentValue ?: existing.currentValue)
            .set(FUND_HOLDINGS.CURRENT_VALUE_UPDATED_ON, currentValue?.let { maturityCalendar.today() } ?: existing.currentValueUpdatedOn!!)
            .set(FUND_HOLDINGS.FROZEN, frozen ?: existing.frozen!!)
            .set(FUND_HOLDINGS.UPDATED_AT, OffsetDateTime.now())
            .where(FUND_HOLDINGS.ID.eq(existing.id))
            .execute()

        return findByInternalId(existing.id!!, walletInternalId)
    }

    fun deleteByExternalId(walletInternalId: Long, externalId: UUID): Int {
        val holdingId = dsl.deleteFrom(FUND_HOLDINGS)
            .where(FUND_HOLDINGS.WALLET_ID.eq(walletInternalId))
            .and(FUND_HOLDINGS.EXTERNAL_ID.eq(externalId))
            .returning(FUND_HOLDINGS.ID)
            .fetchOne(FUND_HOLDINGS.ID) ?: return 0
        dsl.deleteHoldingSnapshots(WalletKind.FUNDS, listOf(holdingId))
        return 1
    }

    private fun findByInternalId(internalId: Long, walletInternalId: Long): FundHoldingResponse? {
        val wallets = WALLETS.`as`("wallets")
        val holdingTypes = HOLDING_TYPES.`as`("holding_types")
        val segments = SEGMENTS.`as`("segments")
        val fundHoldings = FUND_HOLDINGS.`as`("fund_holdings")
        val strategyClasses = STRATEGY_CLASSES.`as`("strategy_classes")
        val strategies = STRATEGIES.`as`("strategies")

        val figures = HoldingFigureFields(WalletKind.FUNDS, fundHoldings.ID)

        return dsl.select(
            fundHoldings.EXTERNAL_ID,
            wallets.EXTERNAL_ID,
            holdingTypes.EXTERNAL_ID,
            holdingTypes.NAME,
            segments.EXTERNAL_ID,
            segments.NAME,
            fundHoldings.NAME,
            fundHoldings.CURRENT_VALUE,
            fundHoldings.ADMINISTRATION_FEE_RATE,
            fundHoldings.PERFORMANCE_FEE_RATE,
            fundHoldings.MATURITY_DATE,
            fundHoldings.ISSUER,
            fundHoldings.LIQUIDITY,
            fundHoldings.FGC_COVERAGE,
            fundHoldings.CURRENT_VALUE_UPDATED_ON,
            fundHoldings.FROZEN,
            strategies.EXTERNAL_ID,
            strategies.NAME,
            strategyClasses.EXTERNAL_ID,
            strategyClasses.NAME,
            figures.movementCount,
            figures.firstPurchaseDate,
            figures.realizedProfit
        )
            .from(fundHoldings)
            .join(wallets).on(wallets.ID.eq(fundHoldings.WALLET_ID))
            .join(holdingTypes).on(holdingTypes.ID.eq(fundHoldings.HOLDING_TYPE_ID))
            .leftJoin(segments).on(segments.ID.eq(fundHoldings.SEGMENT_ID))
            .join(strategyClasses).on(strategyClasses.ID.eq(fundHoldings.STRATEGY_CLASS_ID))
            .join(strategies).on(strategies.ID.eq(strategyClasses.STRATEGY_ID))
            .where(fundHoldings.ID.eq(internalId))
            .and(fundHoldings.WALLET_ID.eq(walletInternalId))
            .fetchOne { record ->
                FundHoldingResponse(
                    id = record.get(fundHoldings.EXTERNAL_ID)!!,
                    walletId = record.get(wallets.EXTERNAL_ID)!!,
                    typeId = record.get(holdingTypes.EXTERNAL_ID)!!,
                    typeName = record.get(holdingTypes.NAME)!!,
                    segmentId = record.get(segments.EXTERNAL_ID),
                    segmentName = record.get(segments.NAME),
                    name = record.get(fundHoldings.NAME)!!,
                    currentValue = record.get(fundHoldings.CURRENT_VALUE),
                    administrationFeeRate = record.get(fundHoldings.ADMINISTRATION_FEE_RATE),
                    performanceFeeRate = record.get(fundHoldings.PERFORMANCE_FEE_RATE),
                    maturityDate = record.get(fundHoldings.MATURITY_DATE),
                    daysToMaturity = maturityCalendar.daysTo(record.get(fundHoldings.MATURITY_DATE)),
                    issuer = record.get(fundHoldings.ISSUER),
                    liquidity = FundLiquidity.of(record.get(fundHoldings.LIQUIDITY)),
                    fgcCoverage = FgcCoverage.of(record.get(fundHoldings.FGC_COVERAGE)),
                    valueUpdatedOn = record.get(fundHoldings.CURRENT_VALUE_UPDATED_ON)!!,
                    daysSinceValueUpdate = maturityCalendar.daysSince(record.get(fundHoldings.CURRENT_VALUE_UPDATED_ON)!!),
                    frozen = record.get(fundHoldings.FROZEN)!!,
                    strategyId = record.get(strategies.EXTERNAL_ID)!!,
                    strategyName = record.get(strategies.NAME)!!,
                    strategyClassId = record.get(strategyClasses.EXTERNAL_ID)!!,
                    strategyClassName = record.get(strategyClasses.NAME)!!,
                    movementCount = record.get(figures.movementCount)!!,
                    firstPurchaseDate = record.get(figures.firstPurchaseDate),
                    realizedProfit = record.get(figures.realizedProfit),
                )
            }
    }
}
