package br.com.investlog.server.stockincome.rest.payloads

import br.com.investlog.server.jooq.finances.enums.IncomeType
import br.com.investlog.server.shared.validation.BoundedAmount
import jakarta.validation.constraints.AssertTrue
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotNull
import java.math.BigDecimal
import java.time.LocalDate

data class IncomeRequest(
    @field:NotNull(message = "A data do provento é obrigatória")
    val incomeDate: LocalDate?,

    @field:NotNull(message = "O tipo do provento é obrigatório")
    val type: IncomeType?,

    @field:NotNull(message = "O valor bruto é obrigatório")
    @field:DecimalMin(value = "0", inclusive = false, message = "O valor bruto deve ser maior que zero")
    @field:BoundedAmount
    val grossAmount: BigDecimal?,

    @field:DecimalMin(value = "0", message = "Os impostos não podem ser negativos")
    @field:BoundedAmount
    val tax: BigDecimal? = null,
) {
    @get:AssertTrue(message = "Os impostos precisam ser menores que o valor bruto")
    val isTaxBelowGrossAmount: Boolean
        get() = tax == null || grossAmount == null || tax < grossAmount
}
