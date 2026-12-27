package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus.UNAUTHORIZED

class InvalidCredentialsException(message: String) : DomainException(UNAUTHORIZED, message, "invalid_credentials")
