package br.com.investlog.server.config

import br.com.investlog.server.shared.exceptions.AccountNotLocalException
import br.com.investlog.server.shared.exceptions.BaseCurrencyRateException
import br.com.investlog.server.shared.exceptions.CashNotCoveredException
import br.com.investlog.server.shared.exceptions.DemoModeProtectedAccountException
import br.com.investlog.server.shared.exceptions.DemoModeRestrictedException
import br.com.investlog.server.shared.exceptions.FrozenHoldingException
import br.com.investlog.server.shared.exceptions.HoldingTypeKindInUseException
import br.com.investlog.server.shared.exceptions.HoldingTypeKindMismatchException
import br.com.investlog.server.shared.exceptions.InvalidCashOperationException
import br.com.investlog.server.shared.exceptions.InvalidConfigurationValueException
import br.com.investlog.server.shared.exceptions.InvalidCredentialsException
import br.com.investlog.server.shared.exceptions.InvalidCurrencyCodeException
import br.com.investlog.server.shared.exceptions.InvalidIncomeBatchException
import br.com.investlog.server.shared.exceptions.InvalidIncomeException
import br.com.investlog.server.shared.exceptions.InvalidLotUpdateException
import br.com.investlog.server.shared.exceptions.InvalidMailSettingsException
import br.com.investlog.server.shared.exceptions.InvalidRecoveryTokenException
import br.com.investlog.server.shared.exceptions.InvalidReinvestmentException
import br.com.investlog.server.shared.exceptions.InvalidStrategyException
import br.com.investlog.server.shared.exceptions.InvalidTotpCodeException
import br.com.investlog.server.shared.exceptions.InvalidUserStatusTransitionException
import br.com.investlog.server.shared.exceptions.InvalidWalletMoveException
import br.com.investlog.server.shared.exceptions.InvalidWithdrawalException
import br.com.investlog.server.shared.exceptions.MailDeliveryException
import br.com.investlog.server.shared.exceptions.NotFoundException
import br.com.investlog.server.shared.exceptions.SelfActionNotAllowedException
import br.com.investlog.server.shared.exceptions.TooManyLoginAttemptsException
import br.com.investlog.server.shared.exceptions.TooManyRecoveryAttemptsException
import br.com.investlog.server.shared.exceptions.TooManyRegistrationAttemptsException
import br.com.investlog.server.shared.exceptions.TooManyTotpAttemptsException
import br.com.investlog.server.shared.exceptions.TotpAlreadyEnabledException
import br.com.investlog.server.shared.exceptions.TotpRequiredException
import br.com.investlog.server.shared.exceptions.UserNotApprovedException
import br.com.investlog.server.shared.exceptions.UserOwnsDataException
import br.com.investlog.server.shared.exceptions.WalletKindMismatchException
import br.com.investlog.server.shared.exceptions.WithdrawalNotDeletableException
import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.validation.ConstraintViolationException
import org.springframework.context.support.DefaultMessageSourceResolvable
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus.BAD_REQUEST
import org.springframework.http.HttpStatus.CONFLICT
import org.springframework.http.HttpStatus.FORBIDDEN
import org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR
import org.springframework.http.HttpStatus.NOT_FOUND
import org.springframework.http.HttpStatus.TOO_MANY_REQUESTS
import org.springframework.http.HttpStatus.UNAUTHORIZED
import org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT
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
        ex: MethodArgumentNotValidException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {

        br.com.investlog.server.config.logger.debug(ex) { "Data validation failed" }

        return invalidDataResponse(ex.allErrors.map(DefaultMessageSourceResolvable::getDefaultMessage))
    }

    override fun handleHandlerMethodValidationException(
        ex: HandlerMethodValidationException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {

        br.com.investlog.server.config.logger.debug(ex) { "Parameter validation failed" }

        return invalidDataResponse(ex.allErrors.map { error -> error.defaultMessage })
    }

    private fun invalidDataResponse(errors: List<String?>): ResponseEntity<Any> {

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, "Falha na validação dos dados enviados")
        problemDetail.title = "Erro de validação"
        problemDetail.setProperty("errors", errors)
        problemDetail.setProperty("timestamp", Instant.now())

        return ResponseEntity.status(BAD_REQUEST).body(problemDetail)
    }

    override fun handleHttpMessageNotReadable(
        ex: HttpMessageNotReadableException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {

        val invalidCurrency = generateSequence<Throwable>(ex) { it.cause }
            .filterIsInstance<InvalidCurrencyCodeException>()
            .firstOrNull()
            ?: return super.handleHttpMessageNotReadable(ex, headers, status, request)

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, invalidCurrency.message)
        problemDetail.setProperty("timestamp", Instant.now())

        return ResponseEntity.status(BAD_REQUEST).body(problemDetail)
    }

    @ExceptionHandler(NotFoundException::class)
    fun handleNotFound(ex: NotFoundException): ProblemDetail {

        val message = ex.message ?: "Recurso não encontrado"

        val problemDetail = ProblemDetail.forStatusAndDetail(NOT_FOUND, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(InvalidCredentialsException::class)
    fun handleInvalidCredentials(ex: InvalidCredentialsException): ProblemDetail {

        val message = ex.message ?: "Credenciais inválidas"

        val problemDetail = ProblemDetail.forStatusAndDetail(UNAUTHORIZED, message)
        problemDetail.setProperty("error", "invalid_credentials")
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(SelfActionNotAllowedException::class)
    fun handleSelfActionNotAllowed(ex: SelfActionNotAllowedException): ProblemDetail {

        val message = ex.message ?: "Esta ação não pode ser aplicada à sua própria conta"

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(BaseCurrencyRateException::class)
    fun handleBaseCurrencyRate(ex: BaseCurrencyRateException): ProblemDetail {
        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, ex.message!!)
        problemDetail.setProperty("timestamp", Instant.now())
        return problemDetail
    }

    @ExceptionHandler(InvalidWithdrawalException::class)
    fun handleInvalidWithdrawal(ex: InvalidWithdrawalException): ProblemDetail {

        val message = ex.message ?: "Resgate inválido"

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(WalletKindMismatchException::class)
    fun handleWalletKindMismatch(ex: WalletKindMismatchException): ProblemDetail {

        val message = ex.message ?: "Esta carteira não aceita esse tipo de investimento"

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(InvalidLotUpdateException::class)
    fun handleInvalidLotUpdate(ex: InvalidLotUpdateException): ProblemDetail {

        val message = ex.message ?: "Alteração de compra inválida"

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(InvalidWalletMoveException::class)
    fun handleInvalidWalletMove(ex: InvalidWalletMoveException): ProblemDetail {

        val message = ex.message ?: "Movimentação inválida"

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(InvalidStrategyException::class)
    fun handleInvalidStrategy(ex: InvalidStrategyException): ProblemDetail {

        val message = ex.message ?: "Estratégia inválida"

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(InvalidReinvestmentException::class)
    fun handleInvalidReinvestment(ex: InvalidReinvestmentException): ProblemDetail {

        val message = ex.message ?: "Reinvestimento inválido"

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(InvalidCashOperationException::class)
    fun handleInvalidCashOperation(ex: InvalidCashOperationException): ProblemDetail {

        val message = ex.message ?: "Operação de caixa inválida"

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(InvalidConfigurationValueException::class)
    fun handleInvalidConfigurationValue(ex: InvalidConfigurationValueException): ProblemDetail {

        val message = ex.message ?: "Valor de configuração inválido"

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(InvalidIncomeException::class)
    fun handleInvalidIncome(ex: InvalidIncomeException): ProblemDetail {
        val message = ex.message ?: "Provento inválido"
        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, message)
        problemDetail.setProperty("timestamp", Instant.now())
        return problemDetail
    }

    @ExceptionHandler(InvalidIncomeBatchException::class)
    fun handleInvalidIncomeBatch(ex: InvalidIncomeBatchException): ProblemDetail {
        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, ex.message!!)
        problemDetail.setProperty("lineErrors", ex.lineErrors)
        problemDetail.setProperty("timestamp", Instant.now())
        return problemDetail
    }

    @ExceptionHandler(CashNotCoveredException::class)
    fun handleCashNotCovered(ex: CashNotCoveredException): ProblemDetail {

        val message = ex.message ?: "O caixa não cobre as movimentações seguintes"

        val problemDetail = ProblemDetail.forStatusAndDetail(CONFLICT, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(WithdrawalNotDeletableException::class)
    fun handleWithdrawalNotDeletable(ex: WithdrawalNotDeletableException): ProblemDetail {

        val message = ex.message ?: "Este resgate não pode ser desfeito"

        val problemDetail = ProblemDetail.forStatusAndDetail(CONFLICT, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(UserOwnsDataException::class)
    fun handleUserOwnsData(ex: UserOwnsDataException): ProblemDetail {

        val problemDetail = ProblemDetail.forStatusAndDetail(CONFLICT, ex.message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(FrozenHoldingException::class)
    fun handleFrozenHolding(ex: FrozenHoldingException): ProblemDetail {

        val message = ex.message ?: "Esta posição está congelada"

        val problemDetail = ProblemDetail.forStatusAndDetail(CONFLICT, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(HoldingTypeKindMismatchException::class)
    fun handleHoldingTypeKindMismatch(ex: HoldingTypeKindMismatchException): ProblemDetail {

        val message = ex.message ?: "Tipo não se aplica a este tipo de carteira"

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(HoldingTypeKindInUseException::class)
    fun handleHoldingTypeKindInUse(ex: HoldingTypeKindInUseException): ProblemDetail {

        val message = ex.message ?: "Este tipo ainda está em uso"

        val problemDetail = ProblemDetail.forStatusAndDetail(CONFLICT, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(UserNotApprovedException::class)
    fun handleUserNotApproved(ex: UserNotApprovedException): ProblemDetail {

        val message = ex.message ?: "Sua conta não está aprovada"

        val problemDetail = ProblemDetail.forStatusAndDetail(FORBIDDEN, message)
        problemDetail.setProperty("error", "pending_approval")
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(TotpRequiredException::class)
    fun handleTotpRequired(ex: TotpRequiredException): ProblemDetail {

        val message = ex.message ?: "Código TOTP obrigatório"

        val problemDetail = ProblemDetail.forStatusAndDetail(UNAUTHORIZED, message)
        problemDetail.setProperty("error", "totp_required")
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(InvalidTotpCodeException::class)
    fun handleInvalidTotpCode(ex: InvalidTotpCodeException): ProblemDetail {

        val message = ex.message ?: "Código TOTP inválido"

        val problemDetail = ProblemDetail.forStatusAndDetail(UNAUTHORIZED, message)
        problemDetail.setProperty("error", "invalid_totp_code")
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(TooManyTotpAttemptsException::class)
    fun handleTooManyTotpAttempts(ex: TooManyTotpAttemptsException): ProblemDetail {

        val message = ex.message ?: "Muitas tentativas de código TOTP inválidas"

        val problemDetail = ProblemDetail.forStatusAndDetail(TOO_MANY_REQUESTS, message)
        problemDetail.setProperty("error", "too_many_totp_attempts")
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(TooManyRegistrationAttemptsException::class)
    fun handleTooManyRegistrationAttempts(ex: TooManyRegistrationAttemptsException): ProblemDetail {

        val message = ex.message ?: "Muitas tentativas de cadastro"

        val problemDetail = ProblemDetail.forStatusAndDetail(TOO_MANY_REQUESTS, message)
        problemDetail.setProperty("error", "too_many_registration_attempts")
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(TooManyRecoveryAttemptsException::class)
    fun handleTooManyRecoveryAttempts(ex: TooManyRecoveryAttemptsException): ProblemDetail {

        val message = ex.message ?: "Muitos pedidos de recuperação de senha"

        val problemDetail = ProblemDetail.forStatusAndDetail(TOO_MANY_REQUESTS, message)
        problemDetail.setProperty("error", "too_many_recovery_attempts")
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(InvalidRecoveryTokenException::class)
    fun handleInvalidRecoveryToken(ex: InvalidRecoveryTokenException): ProblemDetail {

        val message = ex.message ?: "Link de recuperação inválido"

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, message)
        problemDetail.setProperty("error", "invalid_token")
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(TooManyLoginAttemptsException::class)
    fun handleTooManyLoginAttempts(ex: TooManyLoginAttemptsException): ProblemDetail {

        val message = ex.message ?: "Muitas tentativas de login inválidas"

        val problemDetail = ProblemDetail.forStatusAndDetail(TOO_MANY_REQUESTS, message)
        problemDetail.setProperty("error", "too_many_login_attempts")
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(TotpAlreadyEnabledException::class)
    fun handleTotpAlreadyEnabled(ex: TotpAlreadyEnabledException): ProblemDetail {

        val message = ex.message ?: "O TOTP já está habilitado"

        val problemDetail = ProblemDetail.forStatusAndDetail(CONFLICT, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(InvalidUserStatusTransitionException::class)
    fun handleInvalidUserStatusTransition(ex: InvalidUserStatusTransitionException): ProblemDetail {

        val message = ex.message ?: "Transição de status de usuário inválida"

        val problemDetail = ProblemDetail.forStatusAndDetail(CONFLICT, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(DemoModeProtectedAccountException::class)
    fun handleDemoModeProtectedAccount(ex: DemoModeProtectedAccountException): ProblemDetail {

        val message = ex.message ?: "Esta ação está desabilitada para a conta protegida do administrador de demonstração."

        val problemDetail = ProblemDetail.forStatusAndDetail(FORBIDDEN, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(DemoModeRestrictedException::class)
    fun handleDemoModeRestricted(ex: DemoModeRestrictedException): ProblemDetail {

        val message = ex.message ?: "Indisponível no modo demonstração."

        val problemDetail = ProblemDetail.forStatusAndDetail(FORBIDDEN, message)
        problemDetail.setProperty("error", "demo_mode")
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(InvalidMailSettingsException::class)
    fun handleInvalidMailSettings(ex: InvalidMailSettingsException): ProblemDetail {

        val message = ex.message ?: "Configuração de e-mail inválida"

        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(MailDeliveryException::class)
    fun handleMailDelivery(ex: MailDeliveryException): ProblemDetail {

        val message = ex.message ?: "Não foi possível enviar o e-mail"

        val problemDetail = ProblemDetail.forStatusAndDetail(UNPROCESSABLE_CONTENT, message)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(AccountNotLocalException::class)
    fun handleAccountNotLocal(ex: AccountNotLocalException): ProblemDetail {

        val problemDetail = ProblemDetail.forStatusAndDetail(
            BAD_REQUEST,
            ex.message ?: "Esta ação está disponível apenas para contas locais"
        )
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(ConstraintViolationException::class)
    fun handleConstraintViolation(ex: ConstraintViolationException): ProblemDetail {

        br.com.investlog.server.config.logger.error(ex) { "Constraint violation occurred" }

        val errors = ex.constraintViolations.map { it.message }
        val problemDetail = ProblemDetail.forStatusAndDetail(BAD_REQUEST, "Falha na validação")

        problemDetail.title = "Erro de validação"
        problemDetail.setProperty("errors", errors)
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(DataIntegrityViolationException::class)
    fun handleDataIntegrityViolation(ex: DataIntegrityViolationException): ProblemDetail {

        br.com.investlog.server.config.logger.error(ex) { "Data integrity violation occurred" }

        val problemDetail = ProblemDetail.forStatusAndDetail(CONFLICT, "A solicitação conflita com dados existentes")
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }

    @ExceptionHandler(AccessDeniedException::class)
    fun handleAccessDenied(ex: AccessDeniedException): Nothing = throw ex

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(ex: Exception): ProblemDetail {

        br.com.investlog.server.config.logger.error(ex) { "Unexpected exception occurred" }

        val problemDetail = ProblemDetail.forStatusAndDetail(INTERNAL_SERVER_ERROR, "Ocorreu um erro inesperado")
        problemDetail.setProperty("timestamp", Instant.now())

        return problemDetail
    }
}
