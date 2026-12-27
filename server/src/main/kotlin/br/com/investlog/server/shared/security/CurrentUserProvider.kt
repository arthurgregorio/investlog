package br.com.investlog.server.shared.security

import br.com.investlog.server.shared.exceptions.InvalidCredentialsException
import br.com.investlog.server.shared.exceptions.UserNotApprovedException
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.context.request.RequestAttributes
import org.springframework.web.context.request.RequestContextHolder

interface CurrentUserProvider {
    fun getCurrentUser(): CurrentUser
}

@Component
class SecurityContextCurrentUserProvider(private val userRepository: UserRepository) : CurrentUserProvider {

    override fun getCurrentUser(): CurrentUser {
        val sessionPrincipal = SecurityContextHolder.getContext().authentication?.principal as? CurrentUser
            ?: error("No authenticated user in the current security context")

        val user = findAccount(sessionPrincipal)
            ?.takeIf { it.externalId == sessionPrincipal.externalId }
            ?: throw InvalidCredentialsException("O usuário autenticado não existe mais")

        if (user.credentialsVersion != sessionPrincipal.credentialsVersion) {
            throw InvalidCredentialsException("A sessão foi encerrada porque a senha da conta mudou")
        }

        if (user.status != CurrentUser.Status.APPROVED) {
            throw UserNotApprovedException("O usuário ${user.email} não está aprovado")
        }

        return user
    }

    private fun findAccount(sessionPrincipal: CurrentUser): CurrentUser? {
        val request = RequestContextHolder.getRequestAttributes()
            ?: return userRepository.findByEmail(sessionPrincipal.email)

        val loaded = request.getAttribute(LOADED_ACCOUNT, RequestAttributes.SCOPE_REQUEST) as? LoadedAccount
        if (loaded?.sessionPrincipal == sessionPrincipal) return loaded.account

        return userRepository.findByEmail(sessionPrincipal.email)?.also { account ->
            request.setAttribute(LOADED_ACCOUNT, LoadedAccount(sessionPrincipal, account), RequestAttributes.SCOPE_REQUEST)
        }
    }

    private class LoadedAccount(val sessionPrincipal: CurrentUser, val account: CurrentUser)

    companion object {
        private val LOADED_ACCOUNT = "${SecurityContextCurrentUserProvider::class.java.name}.loadedAccount"
    }
}
