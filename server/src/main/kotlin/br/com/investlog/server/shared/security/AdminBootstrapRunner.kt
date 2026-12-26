package br.com.investlog.server.shared.security

import br.com.investlog.server.config.InvestlogConfigurations
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component

private val logger = KotlinLogging.logger {}

@Component
class AdminBootstrapRunner(
    private val userRepository: UserRepository,
    private val passwordEncoder: PasswordEncoder,
    investlogConfigurations: InvestlogConfigurations,
) : ApplicationRunner {

    private val adminDefaultPassword = investlogConfigurations.security.adminDefaultPassword

    override fun run(args: ApplicationArguments) {
        val admin = userRepository.findByEmail(AdminAccount.EMAIL) ?: return
        val existingHash = userRepository.findPasswordHashByEmail(AdminAccount.EMAIL)

        if (existingHash != null) return

        logger.warn { "Setting the seeded admin's password from investlog.security.admin-default-password — change it after first login." }
        userRepository.updatePasswordHash(admin.id, passwordEncoder.encode(adminDefaultPassword)!!)
    }
}
