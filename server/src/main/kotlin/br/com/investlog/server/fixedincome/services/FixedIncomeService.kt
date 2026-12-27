package br.com.investlog.server.fixedincome.services

import br.com.investlog.server.currencyrates.repositories.CurrencyRateRepository
import br.com.investlog.server.fixedincome.repositories.FixedIncomeRepository
import br.com.investlog.server.fixedincome.repositories.ValuedFund
import br.com.investlog.server.fixedincome.rest.payloads.ConcentrationSettingResponse
import br.com.investlog.server.fixedincome.rest.payloads.CoveredResponse
import br.com.investlog.server.fixedincome.rest.payloads.FixedIncomeFundResponse
import br.com.investlog.server.fixedincome.rest.payloads.FixedIncomeResponse
import br.com.investlog.server.fixedincome.rest.payloads.IssuerExposureResponse
import br.com.investlog.server.fixedincome.rest.payloads.MaturingSoonResponse
import br.com.investlog.server.fixedincome.rest.payloads.WithIssuerResponse
import br.com.investlog.server.fixedincome.rest.payloads.WithoutIssuerResponse
import br.com.investlog.server.fundholdings.rest.payloads.FgcCoverage
import br.com.investlog.server.fundholdings.services.MaturityCalendar
import br.com.investlog.server.notifications.repositories.NotificationPreferences
import br.com.investlog.server.notifications.repositories.NotificationPreferencesRepository
import br.com.investlog.server.overview.repositories.OverviewRepository
import br.com.investlog.server.shared.security.CurrentUserProvider
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode

@Service
@Transactional(readOnly = true)
class FixedIncomeService(
    private val currentUserProvider: CurrentUserProvider,
    private val fixedIncomeRepository: FixedIncomeRepository,
    private val overviewRepository: OverviewRepository,
    private val currencyRateRepository: CurrencyRateRepository,
    private val notificationPreferencesRepository: NotificationPreferencesRepository,
    private val maturityCalendar: MaturityCalendar,
) {

    fun find(): FixedIncomeResponse {
        val user = currentUserProvider.getCurrentUser()
        val displayRate = currencyRateRepository.findRateOrAnchor(user.preferredCurrency)
        val funds = fixedIncomeRepository.findValuedFunds(user.id, displayRate)
        val netWorth = overviewRepository.findSummary(user.id, user.preferredCurrency).totalCurrentValue
        val preferences = notificationPreferencesRepository.find(user.id)
        val fgcLimit = FGC_LIMIT_IN_REAIS
            .multiply(currencyRateRepository.findRateOrAnchor(FGC_LIMIT_CURRENCY))
            .divide(displayRate, CALCULATION_SCALE, RoundingMode.HALF_UP)
        val (fundsWithIssuer, fundsWithoutIssuer) = funds.partition { fund -> fund.issuer != null }
        val issuers = exposureByIssuer(fundsWithIssuer, netWorth, fgcLimit, preferences)

        return FixedIncomeResponse(
            currency = user.preferredCurrency,
            netWorth = netWorth,
            fgcLimit = fgcLimit,
            concentration = ConcentrationSettingResponse(
                enabled = preferences.concentrationAlertEnabled,
                limitPercentage = preferences.concentrationAlertLimitPercentage,
            ),
            withIssuer = WithIssuerResponse(
                amount = fundsWithIssuer.totalValue(),
                issuerCount = issuers.size,
                fundCount = fundsWithIssuer.size,
            ),
            covered = CoveredResponse(
                guaranteedAmount = issuers.sumOf { issuer -> issuer.coveredAmount.min(fgcLimit) },
                excessAmount = issuers.sumOf { issuer -> issuer.fgcExcessAmount },
            ),
            maturingIn12Months = maturingSoon(funds),
            withoutIssuer = WithoutIssuerResponse(
                amount = fundsWithoutIssuer.totalValue(),
                fundCount = fundsWithoutIssuer.size,
            ),
            issuers = issuers,
            funds = funds.map { fund ->
                FixedIncomeFundResponse(
                    holdingId = fund.holdingId,
                    walletId = fund.walletId,
                    name = fund.name,
                    issuer = fund.issuer,
                    maturityDate = fund.maturityDate,
                    daysToMaturity = maturityCalendar.daysTo(fund.maturityDate),
                    currentValue = fund.value,
                )
            },
        )
    }

    private fun exposureByIssuer(
        funds: List<ValuedFund>,
        netWorth: BigDecimal,
        fgcLimit: BigDecimal,
        preferences: NotificationPreferences,
    ): List<IssuerExposureResponse> = funds
        .groupBy { fund -> fund.issuer!!.trim().lowercase() }
        .values
        .map { issuerFunds -> exposureOf(issuerFunds, netWorth, fgcLimit, preferences) }
        .sortedWith(compareByDescending<IssuerExposureResponse> { issuer -> issuer.totalAmount }.thenBy { issuer -> issuer.issuer })

    private fun exposureOf(
        funds: List<ValuedFund>,
        netWorth: BigDecimal,
        fgcLimit: BigDecimal,
        preferences: NotificationPreferences,
    ): IssuerExposureResponse {
        val covered = funds.filter { fund -> fund.fgcCoverage == FgcCoverage.COVERED }.totalValue()
        val notCovered = funds.filter { fund -> fund.fgcCoverage == FgcCoverage.NOT_COVERED }.totalValue()
        val total = funds.totalValue()

        return IssuerExposureResponse(
            issuer = funds.maxBy { fund -> fund.value }.issuer!!.trim(),
            fundCount = funds.size,
            coveredAmount = covered,
            notCoveredAmount = notCovered,
            totalAmount = total,
            netWorthPercentage = percentageOf(total, netWorth),
            treasury = funds.any { fund -> fund.fgcCoverage == FgcCoverage.TREASURY },
            fgcExcessAmount = (covered - fgcLimit).max(BigDecimal.ZERO),
            fgcRemainingAmount = if (covered.signum() > 0) (fgcLimit - covered).max(BigDecimal.ZERO) else null,
            concentrationPercentage = percentageOf(notCovered, netWorth),
            overConcentration = preferences.concentrationAlertEnabled &&
                netWorth.signum() > 0 &&
                notCovered * ONE_HUNDRED > preferences.concentrationAlertLimitPercentage * netWorth,
        )
    }

    private fun maturingSoon(funds: List<ValuedFund>): MaturingSoonResponse {
        val today = maturityCalendar.today()
        val lastDay = today.plusMonths(12)
        val maturing = funds.filter { fund ->
            fund.maturityDate != null && fund.maturityDate > today && fund.maturityDate <= lastDay
        }

        return MaturingSoonResponse(
            amount = maturing.totalValue(),
            fundCount = maturing.size,
            nextMaturityDate = maturing.mapNotNull { fund -> fund.maturityDate }.minOrNull(),
        )
    }

    private fun List<ValuedFund>.totalValue(): BigDecimal = sumOf { fund -> fund.value }

    private fun percentageOf(part: BigDecimal, whole: BigDecimal): BigDecimal? =
        if (whole.signum() > 0) (part * ONE_HUNDRED).divide(whole, PERCENTAGE_SCALE, RoundingMode.HALF_UP) else null

    companion object {
        private val FGC_LIMIT_IN_REAIS = BigDecimal("250000")
        private const val FGC_LIMIT_CURRENCY = "BRL"
        private val ONE_HUNDRED = BigDecimal("100")
        private const val CALCULATION_SCALE = 8
        private const val PERCENTAGE_SCALE = 8
    }
}
