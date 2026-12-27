package br.com.investlog.server.fundholdings.rest.payloads

import br.com.investlog.server.shared.validation.BoundedAmount
import br.com.investlog.server.shared.validation.HOLDING_NAME_TOO_LONG
import br.com.investlog.server.shared.validation.MAXIMUM_HOLDING_NAME_LENGTH
import br.com.investlog.server.shared.validation.TrimmedStringDeserializer
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.PositiveOrZero
import jakarta.validation.constraints.Size
import tools.jackson.databind.annotation.JsonDeserialize
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class FundHoldingCreateRequest(
    @field:NotNull
    val typeId: UUID,
    val segmentId: UUID? = null,
    val strategyClassId: UUID? = null,
    @field:JsonDeserialize(using = TrimmedStringDeserializer::class)
    @field:NotBlank(message = "O nome do fundo é obrigatório")
    @field:Size(max = MAXIMUM_HOLDING_NAME_LENGTH, message = HOLDING_NAME_TOO_LONG)
    val name: String,
    @field:Valid @field:NotNull
    val contribution: ContributionCreateRequest,
    @field:PositiveOrZero(message = "O valor atual não pode ser negativo")
    @field:BoundedAmount
    val currentValue: BigDecimal? = null,
    @field:PositiveOrZero(message = "A taxa de administração não pode ser negativa")
    @field:BoundedAmount
    val administrationFeeRate: BigDecimal? = null,
    @field:PositiveOrZero(message = "A taxa de performance não pode ser negativa")
    @field:BoundedAmount
    val performanceFeeRate: BigDecimal? = null,
    val maturityDate: LocalDate? = null,
    @field:JsonDeserialize(using = TrimmedStringDeserializer::class)
    @field:Size(max = MAXIMUM_ISSUER_LENGTH, message = ISSUER_TOO_LONG)
    val issuer: String? = null,
    val liquidity: FundLiquidity? = null,
    val fgcCoverage: FgcCoverage? = null,
)
