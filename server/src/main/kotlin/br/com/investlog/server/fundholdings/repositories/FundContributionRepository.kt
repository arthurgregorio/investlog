package br.com.investlog.server.fundholdings.repositories

import br.com.investlog.server.fundholdings.rest.payloads.ContributionCreateRequest
import br.com.investlog.server.fundholdings.rest.payloads.ContributionResponse
import br.com.investlog.server.fundholdings.rest.payloads.ContributionUpdateRequest
import br.com.investlog.server.jooq.finances.tables.references.FUND_CONTRIBUTIONS
import br.com.investlog.server.jooq.finances.tables.references.RESULTS
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.util.UUID

@Repository
class FundContributionRepository(
    private val dsl: DSLContext
) {

    fun addContribution(holdingInternalId: Long, request: ContributionCreateRequest): ContributionResponse {
        val record = dsl.insertInto(FUND_CONTRIBUTIONS)
            .set(FUND_CONTRIBUTIONS.FUND_HOLDING_ID, holdingInternalId)
            .set(FUND_CONTRIBUTIONS.CONTRIBUTION_DATE, request.contributionDate)
            .set(FUND_CONTRIBUTIONS.AMOUNT, request.amount)
            .returning()
            .fetchSingle()
        return ContributionResponse(
            id = record.externalId!!,
            contributionDate = record.contributionDate!!,
            amount = record.amount!!,
        )
    }

    fun updateContribution(
        holdingInternalId: Long,
        externalId: UUID,
        request: ContributionUpdateRequest,
    ): ContributionResponse? {
        val changes = buildMap<Field<*>, Any> {
            put(FUND_CONTRIBUTIONS.CONTRIBUTION_DATE, request.contributionDate)
            request.amount?.let { amount ->
                put(FUND_CONTRIBUTIONS.AMOUNT, amount)
                put(
                    FUND_CONTRIBUTIONS.PURCHASE_AMOUNT,
                    FUND_CONTRIBUTIONS.PURCHASE_AMOUNT.plus(DSL.`val`(amount).minus(FUND_CONTRIBUTIONS.AMOUNT)),
                )
            }
        }
        val record = dsl.update(FUND_CONTRIBUTIONS)
            .set(changes)
            .where(FUND_CONTRIBUTIONS.FUND_HOLDING_ID.eq(holdingInternalId))
            .and(FUND_CONTRIBUTIONS.EXTERNAL_ID.eq(externalId))
            .returning()
            .fetchOne() ?: return null
        return ContributionResponse(
            id = record.externalId!!,
            contributionDate = record.contributionDate!!,
            amount = record.amount!!,
        )
    }

    fun sumAmount(holdingInternalId: Long): BigDecimal =
        dsl.select(DSL.coalesce(DSL.sum(FUND_CONTRIBUTIONS.AMOUNT), BigDecimal.ZERO))
            .from(FUND_CONTRIBUTIONS)
            .where(FUND_CONTRIBUTIONS.FUND_HOLDING_ID.eq(holdingInternalId))
            .fetchSingle()
            .value1()

    fun sumWithdrawnCost(holdingInternalId: Long): BigDecimal =
        dsl.select(DSL.coalesce(DSL.sum(RESULTS.COST_BASIS), BigDecimal.ZERO))
            .from(RESULTS)
            .where(RESULTS.FUND_HOLDING_ID.eq(holdingInternalId))
            .fetchSingle()
            .value1()

    fun deleteByExternalId(holdingInternalId: Long, externalId: UUID): Int =
        dsl.deleteFrom(FUND_CONTRIBUTIONS)
            .where(FUND_CONTRIBUTIONS.FUND_HOLDING_ID.eq(holdingInternalId))
            .and(FUND_CONTRIBUTIONS.EXTERNAL_ID.eq(externalId))
            .execute()
}
