package br.com.investlog.server.shared.security

import br.com.investlog.server.config.InvestlogConfigurations
import br.com.investlog.server.shared.exceptions.DemoModeProtectedAccountException
import br.com.investlog.server.shared.exceptions.DemoModeRestrictedException
import org.springframework.stereotype.Component

@Component
class DemoModeGuard(investlogConfigurations: InvestlogConfigurations) {

    private val demoModeEnabled = investlogConfigurations.demoMode.enabled

    fun isDemoMode(): Boolean = demoModeEnabled

    fun assertNotDemoMode() {
        if (demoModeEnabled) {
            throw DemoModeRestrictedException("Indisponível no modo demonstração.")
        }
    }

    fun assertNotProtectedAdminAccount(email: String) {
        if (demoModeEnabled && email == AdminAccount.EMAIL) {
            throw DemoModeProtectedAccountException("Esta ação está desabilitada para a conta protegida do administrador de demonstração.")
        }
    }
}
