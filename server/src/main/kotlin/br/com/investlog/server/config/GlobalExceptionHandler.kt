package br.com.investlog.server.config

import br.com.investlog.server.shared.exceptions.DomainException
import br.com.investlog.server.shared.exceptions.InvalidCurrencyCodeException
import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.validation.ConstraintViolationException
import org.springframework.context.support.DefaultMessageSourceResolvable
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus.BAD_REQUEST
import org.springframework.http.HttpStatus.CONFLICT
import org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.access.AccessDeniedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.method.annotation.HandlerMethodValidationException
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler
import java.time.Instant

private val logger = KotlinLogging.logger {}

@RestControllerAdvice
class GlobalExceptionHandler : ResponseEntityExceptionHandler() {

    override fun handleMethodArgumentNotValid(
        exception: MethodArgumentNotValidException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {

        br.com.investlog.server.config.logger.debug(exception) { "Data validation failed" }

        return invalidDataResponse(exception.allErrors.map(DefaultMessageSourceResolvable::getDefaultMessage))
    }

    override fun handleHandlerMethodValidationException(
        exception: HandlerMethodValidationException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {

        br.com.investlog.server.config.logger.debug(exception) { "Parameter validation failed" }

        return invalidDataResponse(exception.allErrors.map { error -> error.defaultMessage })
    }

    private fun invalidDataResponse(errors: List<String?>): ResponseEntity<Any> {

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, "Falha na validação dos dados enviados")
        problemDetail.title = "Erro de validação"
        problemDetail.setProperty("errors", errors)
        problemDetail.setProperty("timestamp", Instant.now())

        return ResponseEntity.status(BAD_REQUEST).body(problemDetail)
    }

    override fun handleHttpMessageNotReadable(
        exception: HttpMessageNotReadableException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {

        val invalidCurrency = generateSequence<Throwable>(exception) { it.cause }
            .filterIsInstance<InvalidCurrencyCodeException>()
            .firstOrNull()
            ?: return super.handleHttpMessageNotReadable(exception, headers, status, request)

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, invalidCurrency.message)
        problemDetail.setProperty("timestamp", Instant.now())

        return ResponseEntity.status(BAD_REQUEST).body(problemDetail)
    }

    @ExceptionHandler(DomainException::class)
    fun handleDomainException(exception: DomainException): ProblemDetail {

        val problemDetail = ProblemDetail.forStatusAndDetail(exception.status, exception.message)
        exception.errorCode?.let { errorCode -> problemDetail.setProperty("error", errorCode) }
        exception.responseProperties().forEach(problemDetail::setProperty)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(ConstraintViolationException::class)
    fun handleConstraintViolation(exception: ConstraintViolationException): ProblemDetail {

        br.com.investlog.server.config.logger.error(exception) { "Constraint violation occurred" }

        val errors = exception.constraintViolations.map { it.message }
        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, "Falha na validação")

        problemDetail.title = "Erro de validação"
        problemDetail.setProperty("errors", errors)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(DataIntegrityViolationException::class)
    fun handleDataIntegrityViolation(exception: DataIntegrityViolationException): ProblemDetail {

        br.com.investlog.server.config.logger.error(exception) { "Data integrity violation occurred" }

        val problemDetail = ProblemDetail.forStatusAndDetail(CONFLICT, "A solicitação conflita com dados existentes")
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(AccessDeniedException::class)
    fun handleAccessDenied(exception: AccessDeniedException): Nothing = throw exception

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(exception: Exception): ProblemDetail {

        br.com.investlog.server.config.logger.error(exception) { "Unexpected exception occurred" }

        val problemDetail = ProblemDetail.forStatusAndDetail(INTERNAL_SERVER_ERROR, "Ocorreu um erro inesperado")
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }
}
