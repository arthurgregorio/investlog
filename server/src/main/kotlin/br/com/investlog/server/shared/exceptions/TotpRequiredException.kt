package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus.UNAUTHORIZED

class TotpRequiredException(message: String) : DomainException(UNAUTHORIZED, message, "totp_required")
