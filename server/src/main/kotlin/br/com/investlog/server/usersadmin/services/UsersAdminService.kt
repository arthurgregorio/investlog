package br.com.investlog.server.usersadmin.services

import br.com.investlog.server.auth.security.LoginAttemptLimiter
import br.com.investlog.server.auth.security.TotpAttemptLimiter
import br.com.investlog.server.jooq.system.tables.records.UsersRecord
import br.com.investlog.server.mail.services.AccountMailNotifier
import br.com.investlog.server.profile.rest.payloads.AccentColor
import br.com.investlog.server.shared.exceptions.AccountNotLocalException
import br.com.investlog.server.shared.exceptions.InvalidUserStatusTransitionException
import br.com.investlog.server.shared.exceptions.NotFoundException
import br.com.investlog.server.shared.exceptions.SelfActionNotAllowedException
import br.com.investlog.server.shared.exceptions.UserOwnsDataException
import br.com.investlog.server.shared.security.AuthProvider
import br.com.investlog.server.shared.security.CurrentUser
import br.com.investlog.server.shared.security.CurrentUser.Status
import br.com.investlog.server.shared.security.CurrentUserProvider
import br.com.investlog.server.shared.security.DemoModeGuard
import br.com.investlog.server.usersadmin.repositories.UsersAdminRepository
import br.com.investlog.server.usersadmin.rest.payloads.PasswordResetRequest
import br.com.investlog.server.usersadmin.rest.payloads.RoleUpdateRequest
import br.com.investlog.server.usersadmin.rest.payloads.UserAdminResponse
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PagedModel
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class UsersAdminService(
    private val currentUserProvider: CurrentUserProvider,
    private val usersAdminRepository: UsersAdminRepository,
    private val passwordEncoder: PasswordEncoder,
    private val totpAttemptLimiter: TotpAttemptLimiter,
    private val loginAttemptLimiter: LoginAttemptLimiter,
    private val demoModeGuard: DemoModeGuard,
    private val accountMailNotifier: AccountMailNotifier,
) {

    fun findAll(pageable: Pageable): PagedModel<UserAdminResponse> {
        requireApprovedCaller()
        return usersAdminRepository.findAll(pageable)
    }

    @Transactional
    fun approve(externalId: UUID): UserAdminResponse {
        requireApprovedCaller()
        val user = requireUser(externalId)
        requireCurrentStatus(user, Status.PENDING, "aprovar")
        val approvedUser = usersAdminRepository.updateStatus(user.id!!, Status.APPROVED)
        accountMailNotifier.notifyAccountApproved(approvedUser.name, approvedUser.email, AccentColor.fromText(user.accentColor))
        return approvedUser
    }

    @Transactional
    fun block(externalId: UUID): UserAdminResponse {
        val caller = requireApprovedCaller()
        val user = requireUser(externalId)
        requireNotSelf(caller, user)
        demoModeGuard.assertNotProtectedAdminAccount(user.email!!)
        requireCurrentStatus(user, Status.APPROVED, "bloquear")
        return updateStatus(externalId, Status.BLOCKED)
    }

    @Transactional
    fun unblock(externalId: UUID): UserAdminResponse {
        requireApprovedCaller()
        val user = requireUser(externalId)
        requireCurrentStatus(user, Status.BLOCKED, "desbloquear")
        return updateStatus(externalId, Status.APPROVED)
    }

    @Transactional
    fun changeRole(externalId: UUID, request: RoleUpdateRequest): UserAdminResponse {
        val caller = requireApprovedCaller()
        val user = requireUser(externalId)
        requireNotSelf(caller, user)
        demoModeGuard.assertNotProtectedAdminAccount(user.email!!)
        return usersAdminRepository.updateRole(user.id!!, request.role)
    }

    @Transactional
    fun resetTotp(externalId: UUID): UserAdminResponse {
        requireApprovedCaller()
        val user = requireUser(externalId)
        totpAttemptLimiter.clearAllFor(user.email!!)
        return usersAdminRepository.resetTotp(user.id!!)
    }

    @Transactional
    fun delete(externalId: UUID) {
        val caller = requireApprovedCaller()
        val user = requireUser(externalId)
        requireNotSelf(caller, user)
        demoModeGuard.assertNotProtectedAdminAccount(user.email!!)
        requireNoOwnedData(user)
        usersAdminRepository.deleteByExternalId(externalId)
    }

    @Transactional
    fun resetPassword(externalId: UUID, request: PasswordResetRequest): UserAdminResponse {
        val caller = requireApprovedCaller()
        val user = requireUser(externalId)
        requireNotSelf(caller, user)

        if (AuthProvider.valueOf(user.authProvider!!) != AuthProvider.LOCAL) {
            throw AccountNotLocalException("Redefinições de senha estão disponíveis apenas para contas locais")
        }

        demoModeGuard.assertNotProtectedAdminAccount(user.email!!)

        loginAttemptLimiter.clearAllFor(user.email!!)

        return usersAdminRepository.updatePasswordHash(user.id!!, passwordEncoder.encode(request.newPassword)!!)
    }

    private fun requireNoOwnedData(user: UsersRecord) {
        usersAdminRepository.lockById(user.id!!)

        if (usersAdminRepository.ownsWalletOrStrategy(user.id!!)) {
            throw UserOwnsDataException(USER_OWNS_DATA_MESSAGE)
        }
    }

    private fun updateStatus(externalId: UUID, status: Status): UserAdminResponse {
        val user = requireUser(externalId)
        return usersAdminRepository.updateStatus(user.id!!, status)
    }

    private fun requireApprovedCaller(): CurrentUser = currentUserProvider.getCurrentUser()

    private fun requireUser(externalId: UUID): UsersRecord =
        usersAdminRepository.findByExternalId(externalId)
            ?: throw NotFoundException("Usuário $externalId não encontrado")

    private fun requireNotSelf(caller: CurrentUser, user: UsersRecord) {
        if (user.id == caller.id) {
            throw SelfActionNotAllowedException("Esta ação não pode ser aplicada à sua própria conta")
        }
    }

    private fun requireCurrentStatus(user: UsersRecord, expected: Status, action: String) {
        if (Status.valueOf(user.status!!) != expected) {
            throw InvalidUserStatusTransitionException("Não é possível $action um usuário cujo status atual não é ${expected.name}")
        }
    }

    companion object {
        private const val USER_OWNS_DATA_MESSAGE =
            "Este usuário ainda tem carteiras ou estratégias e não pode ser removido. " +
                "Ele precisa excluir esses dados antes. Enquanto isso, você pode bloqueá-lo."
    }
}
