package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus.CONFLICT

class InvalidUserStatusTransitionException(message: String) : DomainException(CONFLICT, message)
