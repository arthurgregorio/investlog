package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus.BAD_REQUEST

class InvalidCashOperationException(message: String) : DomainException(BAD_REQUEST, message)
