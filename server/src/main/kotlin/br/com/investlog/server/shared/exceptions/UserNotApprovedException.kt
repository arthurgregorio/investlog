package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus.FORBIDDEN

class UserNotApprovedException(message: String) : DomainException(FORBIDDEN, message, "pending_approval")
