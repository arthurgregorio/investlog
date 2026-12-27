package br.com.investlog.server.auth.rest

import br.com.investlog.server.auth.rest.payloads.AuthConfigResponse
import br.com.investlog.server.auth.rest.payloads.ForgotPasswordRequest
import br.com.investlog.server.auth.rest.payloads.GoogleAccountLinkRequest
import br.com.investlog.server.auth.rest.payloads.LoginRequest
import br.com.investlog.server.auth.rest.payloads.RecoverPasswordRequest
import br.com.investlog.server.auth.rest.payloads.RegisterRequest
import br.com.investlog.server.auth.rest.payloads.SessionResponse
import br.com.investlog.server.auth.rest.payloads.TotpEnrollRequest
import br.com.investlog.server.auth.rest.payloads.TotpEnrollResponse
import br.com.investlog.server.auth.rest.payloads.TotpEnrollmentRequiredResponse
import br.com.investlog.server.auth.rest.payloads.TotpVerifyRequest
import br.com.investlog.server.auth.rest.payloads.TrustedDeviceResponse
import br.com.investlog.server.auth.services.AuthService
import br.com.investlog.server.auth.services.LoginResult
import br.com.investlog.server.auth.services.PasswordRecoveryService
import br.com.investlog.server.auth.services.TrustedDeviceService
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import jakarta.validation.Valid
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/auth")
class AuthController(
    private val authService: AuthService,
    private val trustedDeviceService: TrustedDeviceService,
    private val passwordRecoveryService: PasswordRecoveryService,
) {

    @PostMapping("/login")
    fun login(
        @Valid @RequestBody request: LoginRequest,
        servletRequest: HttpServletRequest,
        servletResponse: HttpServletResponse,
    ): ResponseEntity<Any> =
        when (val result = authService.login(request, servletRequest, servletResponse)) {
            is LoginResult.Authenticated -> ResponseEntity.ok(result.session)
            is LoginResult.EnrollmentRequired -> ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(TotpEnrollmentRequiredResponse())
        }

    @PostMapping("/totp/enroll")
    fun enrollTotp(
        @Valid @RequestBody request: TotpEnrollRequest,
        servletRequest: HttpServletRequest,
    ): ResponseEntity<TotpEnrollResponse> =
        ResponseEntity.ok(authService.enrollTotp(request, servletRequest))

    @PostMapping("/totp/verify")
    fun verifyTotp(
        @Valid @RequestBody request: TotpVerifyRequest,
        servletRequest: HttpServletRequest,
        servletResponse: HttpServletResponse,
    ): ResponseEntity<SessionResponse> =
        ResponseEntity.ok(authService.verifyTotp(request, servletRequest, servletResponse))

    @GetMapping("/session")
    fun session(): ResponseEntity<SessionResponse> = ResponseEntity.ok(authService.currentSession())

    @PostMapping("/logout")
    fun logout(servletRequest: HttpServletRequest): ResponseEntity<Void> {
        authService.logout(servletRequest)
        return ResponseEntity.ok().build()
    }

    @GetMapping("/trusted-devices")
    fun trustedDevices(): ResponseEntity<List<TrustedDeviceResponse>> =
        ResponseEntity.ok(trustedDeviceService.findAllForCurrentUser())

    @DeleteMapping("/trusted-devices/{externalId}")
    fun revokeTrustedDevice(@PathVariable externalId: UUID): ResponseEntity<Void> {
        trustedDeviceService.revoke(externalId)
        return ResponseEntity.noContent().build()
    }

    @GetMapping("/config")
    fun config(): ResponseEntity<AuthConfigResponse> = ResponseEntity.ok(authService.authConfig())

    @PostMapping("/register")
    fun register(@Valid @RequestBody request: RegisterRequest, servletRequest: HttpServletRequest): ResponseEntity<Void> {
        authService.register(request, servletRequest)
        return ResponseEntity.status(HttpStatus.CREATED).build()
    }

    @PostMapping("/forgot-password")
    fun forgotPassword(@Valid @RequestBody request: ForgotPasswordRequest, servletRequest: HttpServletRequest): ResponseEntity<Void> {
        passwordRecoveryService.requestRecovery(request, servletRequest)
        return ResponseEntity.accepted().build()
    }

    @PostMapping("/recover-password")
    fun recoverPassword(@Valid @RequestBody request: RecoverPasswordRequest): ResponseEntity<Void> {
        passwordRecoveryService.recover(request)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/google/link")
    fun linkGoogleAccount(
        @Valid @RequestBody request: GoogleAccountLinkRequest,
        servletRequest: HttpServletRequest,
        servletResponse: HttpServletResponse,
    ): ResponseEntity<SessionResponse> =
        ResponseEntity.ok(authService.linkGoogleAccount(request, servletRequest, servletResponse))
}
