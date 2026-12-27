package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus.BAD_REQUEST

class HoldingTypeKindMismatchException(message: String) : DomainException(BAD_REQUEST, message)
