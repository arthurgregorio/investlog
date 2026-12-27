package br.com.investlog.server.shared.exceptions

import br.com.investlog.server.stockincome.rest.payloads.IncomeLineError
import org.springframework.http.HttpStatus.BAD_REQUEST

class InvalidIncomeBatchException(val lineErrors: List<IncomeLineError>) :
    DomainException(BAD_REQUEST, "Há proventos com erro. Nada foi salvo.") {

    override fun responseProperties(): Map<String, Any> = mapOf("lineErrors" to lineErrors)
}
