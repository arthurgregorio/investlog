package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus.FORBIDDEN

class DemoModeProtectedAccountException(message: String) : DomainException(FORBIDDEN, message)
