package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus.FORBIDDEN

class DemoModeRestrictedException(message: String) : DomainException(FORBIDDEN, message, "demo_mode")
