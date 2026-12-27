package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus.UNAUTHORIZED

class InvalidTotpCodeException(message: String) : DomainException(UNAUTHORIZED, message, "invalid_totp_code")
