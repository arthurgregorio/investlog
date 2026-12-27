package br.com.investlog.server.shared.http.bcb

import br.com.investlog.server.shared.utils.DATE_PATTERN
import com.fasterxml.jackson.annotation.JsonFormat
import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.service.annotation.GetExchange
import java.math.BigDecimal
import java.time.LocalDate

interface SgsSeriesClient {

    @GetExchange("/dados/serie/bcdata.sgs.{series}/dados")
    fun getSeries(
        @PathVariable series: Int,
        @RequestParam("dataInicial") startDate: String,
        @RequestParam("dataFinal") endDate: String,
        @RequestParam("formato") format: String = "json",
    ): List<SgsSeriesEntry>
}

data class SgsSeriesEntry(
    @param:JsonProperty("data")
    @param:JsonFormat(pattern = DATE_PATTERN)
    val date: LocalDate,
    @param:JsonProperty("valor")
    val value: BigDecimal,
)
