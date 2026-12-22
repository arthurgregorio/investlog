package br.com.investlog.server.stockincome.rest.payloads

import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size

data class IncomeBatchRequest(
    @field:NotNull(message = "Informe ao menos um provento")
    @field:Size(min = 1, max = 100, message = "Informe de 1 a 100 proventos")
    val payments: List<IncomeBatchLineRequest?>?,
)
