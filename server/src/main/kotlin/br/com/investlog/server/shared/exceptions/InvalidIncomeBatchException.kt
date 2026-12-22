package br.com.investlog.server.shared.exceptions

import br.com.investlog.server.stockincome.rest.payloads.IncomeLineError

class InvalidIncomeBatchException(val lineErrors: List<IncomeLineError>) :
    RuntimeException("Há proventos com erro. Nada foi salvo.")
