package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus.TOO_MANY_REQUESTS

class TooManyLoginAttemptsException(message: String) : DomainException(TOO_MANY_REQUESTS, message, "too_many_login_attempts")
