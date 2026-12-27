package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT

class MailDeliveryException(message: String, cause: Throwable) :
    DomainException(UNPROCESSABLE_CONTENT, message, cause = cause)
