package br.com.investlog.server.shared.exceptions

import org.springframework.http.HttpStatus

abstract class DomainException(
    val status: HttpStatus,
    override val message: String,
    val errorCode: String? = null,
    cause: Throwable? = null,
) : RuntimeException(message, cause) {

    open fun responseProperties(): Map<String, Any> = emptyMap()
}
