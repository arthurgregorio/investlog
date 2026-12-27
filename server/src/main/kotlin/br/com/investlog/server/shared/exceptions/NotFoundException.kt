package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus.NOT_FOUND

class NotFoundException(message: String) : DomainException(NOT_FOUND, message)
