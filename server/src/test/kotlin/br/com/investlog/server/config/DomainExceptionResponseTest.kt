package br.com.investlog.server.config

import br.com.investlog.server.shared.exceptions.AccountNotLocalException
import br.com.investlog.server.shared.exceptions.BaseCurrencyRateException
import br.com.investlog.server.shared.exceptions.CashNotCoveredException
import br.com.investlog.server.shared.exceptions.DemoModeProtectedAccountException
import br.com.investlog.server.shared.exceptions.DemoModeRestrictedException
import br.com.investlog.server.shared.exceptions.DomainException
import br.com.investlog.server.shared.exceptions.FrozenHoldingException
import br.com.investlog.server.shared.exceptions.GoogleAccountEmailInUseException
import br.com.investlog.server.shared.exceptions.HoldingTypeKindInUseException
import br.com.investlog.server.shared.exceptions.HoldingTypeKindMismatchException
import br.com.investlog.server.shared.exceptions.InvalidCashOperationException
import br.com.investlog.server.shared.exceptions.InvalidConfigurationValueException
import br.com.investlog.server.shared.exceptions.InvalidCredentialsException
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
import br.com.investlog.server.stockincome.rest.payloads.IncomeLineError
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatus.BAD_REQUEST
import org.springframework.http.HttpStatus.CONFLICT
import org.springframework.http.HttpStatus.FORBIDDEN
import org.springframework.http.HttpStatus.I_AM_A_TEAPOT
import org.springframework.http.HttpStatus.NOT_FOUND
import org.springframework.http.HttpStatus.TOO_MANY_REQUESTS
import org.springframework.http.HttpStatus.UNAUTHORIZED
import org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import kotlin.test.Test

class DomainExceptionResponseTest {

    @RestController
    class ThrowingController(private val exception: Exception) {

        @GetMapping("/throw")
        fun raise(): Unit = throw exception
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("mappings")
    fun `answers each domain exception with its status, detail and error code`(
        exception: Exception,
        status: HttpStatus,
        errorCode: String?,
    ) {
        mockMvcThrowing(exception).get("/throw").andExpect {
            status { isEqualTo(status.value()) }
            jsonPath("$.status") { value(status.value()) }
            jsonPath("$.detail") { value(exception.message) }
            jsonPath("$.timestamp") { exists() }
            if (errorCode == null) {
                jsonPath("$.error") { doesNotExist() }
            } else {
                jsonPath("$.error") { value(errorCode) }
            }
        }
    }

    @Test
    fun `answers a refused income batch with every line error`() {
        val exception = InvalidIncomeBatchException(listOf(IncomeLineError(index = 1, message = "Data inválida")))

        mockMvcThrowing(exception).get("/throw").andExpect {
            status { isBadRequest() }
            jsonPath("$.lineErrors[0].index") { value(1) }
            jsonPath("$.lineErrors[0].message") { value("Data inválida") }
        }
    }

    @Test
    fun `answers a domain exception the handler has never heard of from its own declaration`() {
        val exception = object : DomainException(I_AM_A_TEAPOT, "brand new", "brand_new") {

            override fun responseProperties(): Map<String, Any> = mapOf("retryAfterSeconds" to 30)
        }

        mockMvcThrowing(exception).get("/throw").andExpect {
            status { isEqualTo(I_AM_A_TEAPOT.value()) }
            jsonPath("$.detail") { value("brand new") }
            jsonPath("$.error") { value("brand_new") }
            jsonPath("$.retryAfterSeconds") { value(30) }
        }
    }

    private fun mockMvcThrowing(exception: Exception): MockMvc = MockMvcBuilders
        .standaloneSetup(ThrowingController(exception))
        .setControllerAdvice(GlobalExceptionHandler())
        .build()

    companion object {

        @JvmStatic
        fun mappings(): List<Arguments> = listOf(
            mapping(AccountNotLocalException("local accounts only"), BAD_REQUEST),
            mapping(BaseCurrencyRateException("base currency rate"), BAD_REQUEST),
            mapping(CashNotCoveredException("cash not covered"), CONFLICT),
            mapping(DemoModeProtectedAccountException("protected account"), FORBIDDEN),
            mapping(DemoModeRestrictedException("demo mode"), FORBIDDEN, "demo_mode"),
            mapping(FrozenHoldingException("frozen holding"), CONFLICT),
            mapping(GoogleAccountEmailInUseException("e-mail in use"), CONFLICT),
            mapping(HoldingTypeKindInUseException("kind in use"), CONFLICT),
            mapping(HoldingTypeKindMismatchException("kind mismatch"), BAD_REQUEST),
            mapping(InvalidCashOperationException("cash operation"), BAD_REQUEST),
            mapping(InvalidConfigurationValueException("configuration value"), BAD_REQUEST),
            mapping(InvalidCredentialsException("credentials"), UNAUTHORIZED, "invalid_credentials"),
            mapping(InvalidIncomeBatchException(emptyList()), BAD_REQUEST),
            mapping(InvalidIncomeException("income"), BAD_REQUEST),
            mapping(InvalidLotUpdateException(), BAD_REQUEST),
            mapping(InvalidMailSettingsException("mail settings"), BAD_REQUEST),
            mapping(InvalidRecoveryTokenException("recovery token"), BAD_REQUEST, "invalid_token"),
            mapping(InvalidReinvestmentException("reinvestment"), BAD_REQUEST),
            mapping(InvalidStrategyException("strategy"), BAD_REQUEST),
            mapping(InvalidTotpCodeException("totp code"), UNAUTHORIZED, "invalid_totp_code"),
            mapping(InvalidUserStatusTransitionException("status transition"), CONFLICT),
            mapping(InvalidWalletMoveException("wallet move"), BAD_REQUEST),
            mapping(InvalidWithdrawalException("withdrawal"), BAD_REQUEST),
            mapping(MailDeliveryException("delivery", IllegalStateException()), UNPROCESSABLE_CONTENT),
            mapping(NotFoundException("not found"), NOT_FOUND),
            mapping(SelfActionNotAllowedException("self action"), BAD_REQUEST),
            mapping(TooManyLoginAttemptsException("login attempts"), TOO_MANY_REQUESTS, "too_many_login_attempts"),
            mapping(TooManyRecoveryAttemptsException("recovery attempts"), TOO_MANY_REQUESTS, "too_many_recovery_attempts"),
            mapping(
                TooManyRegistrationAttemptsException("registration attempts"),
                TOO_MANY_REQUESTS,
                "too_many_registration_attempts",
            ),
            mapping(TooManyTotpAttemptsException("totp attempts"), TOO_MANY_REQUESTS, "too_many_totp_attempts"),
            mapping(TotpAlreadyEnabledException("totp enabled"), CONFLICT),
            mapping(TotpRequiredException("totp required"), UNAUTHORIZED, "totp_required"),
            mapping(UserNotApprovedException("not approved"), FORBIDDEN, "pending_approval"),
            mapping(UserOwnsDataException("owns data"), CONFLICT),
            mapping(WalletKindMismatchException("wallet kind"), BAD_REQUEST),
            mapping(WithdrawalNotDeletableException("not deletable"), CONFLICT),
        )

        private fun mapping(exception: Exception, status: HttpStatus, errorCode: String? = null): Arguments =
            Arguments.of(exception, status, errorCode)
    }
}
