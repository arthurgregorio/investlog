import { createRouter, createWebHistory } from 'vue-router'

import OverviewView from '@/views/OverviewView.vue'
import ResultsDashboardView from '@/views/ResultsDashboardView.vue'
import IncomeEntryView from '@/views/IncomeEntryView.vue'
import WalletsView from '@/views/WalletsView.vue'
import WalletDetailView from '@/views/WalletDetailView.vue'
import CashReconciliationView from '@/views/CashReconciliationView.vue'
import InvestmentsView from '@/views/InvestmentsView.vue'
import StrategiesView from '@/views/StrategiesView.vue'
import ContributionPlannerView from '@/views/ContributionPlannerView.vue'
import NotificationsView from '@/views/NotificationsView.vue'
import PriceCurrenciesView from '@/views/PriceCurrenciesView.vue'
import TypesView from '@/views/TypesView.vue'
import UsersView from '@/views/UsersView.vue'
import EmailSettingsView from '@/views/EmailSettingsView.vue'
import LoginView from '@/views/LoginView.vue'
import ForgotPasswordView from '@/views/ForgotPasswordView.vue'
import RecoverPasswordView from '@/views/RecoverPasswordView.vue'
import NotFoundView from '@/views/NotFoundView.vue'
import PendingApprovalView from '@/views/PendingApprovalView.vue'
import { useAuthStore } from '@/stores/auth'
import { isPublicRoute } from '@/router/publicRoutes'
import { consumePostLoginRedirect, rememberPostLoginRedirect } from '@/router/postLoginRedirect'

export const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', redirect: { name: 'overview' } },
    { path: '/login', name: 'login', component: LoginView },
    { path: '/forgot-password', name: 'forgot-password', component: ForgotPasswordView },
    { path: '/recover-password', name: 'recover-password', component: RecoverPasswordView },
    { path: '/pending-approval', name: 'pending-approval', component: PendingApprovalView },
    { path: '/overview', name: 'overview', component: OverviewView },
    { path: '/overview/resultados', name: 'overview-results', component: ResultsDashboardView },
    { path: '/overview/resultados/proventos', name: 'income-entry', component: IncomeEntryView },
    { path: '/wallets', name: 'wallets', component: WalletsView },
    {
      path: '/wallets/conciliar',
      name: 'cash-reconciliation',
      component: CashReconciliationView,
    },
    { path: '/wallets/:id', name: 'wallet-detail', component: WalletDetailView },
    { path: '/investments', name: 'investments', component: InvestmentsView },
    { path: '/strategies', name: 'strategies', component: StrategiesView },
    {
      path: '/strategies/:id/plan',
      name: 'strategy-plan',
      component: ContributionPlannerView,
      props: true,
    },
    { path: '/notifications', name: 'notifications', component: NotificationsView },
    { path: '/settings', redirect: { name: 'settings-price-currencies' } },
    {
      path: '/settings/price-currencies',
      name: 'settings-price-currencies',
      component: PriceCurrenciesView,
    },
    { path: '/settings/types', name: 'settings-types', component: TypesView },
    { path: '/settings/users', name: 'settings-users', component: UsersView },
    { path: '/settings/email', name: 'settings-email', component: EmailSettingsView },
    { path: '/:pathMatch(.*)*', name: 'not-found', component: NotFoundView },
  ],
  scrollBehavior() {
    return { top: 0 }
  },
})

const ADMIN_ONLY_ROUTE_NAMES = new Set([
  'settings-price-currencies',
  'settings-types',
  'settings-users',
  'settings-email',
])

router.beforeEach((to) => {
  const auth = useAuthStore()

  if (!isPublicRoute(to.name) && !auth.session) {
    rememberPostLoginRedirect(to.fullPath)
    return { name: 'login' }
  }

  if (to.name === 'login' && auth.endingSession) {
    return true
  }

  if (to.name === 'login' && auth.session) {
    return auth.session.status === 'APPROVED' ? { name: 'overview' } : { name: 'pending-approval' }
  }

  if (auth.session && auth.session.status !== 'APPROVED' && !isPublicRoute(to.name)) {
    return { name: 'pending-approval' }
  }

  if (to.name === 'pending-approval' && auth.session?.status === 'APPROVED') {
    return { name: 'overview' }
  }

  if (auth.session?.status === 'APPROVED') {
    const redirect = consumePostLoginRedirect()
    if (redirect && redirect !== to.fullPath) {
      return redirect
    }
  }

  if (
    ADMIN_ONLY_ROUTE_NAMES.has(to.name as string) &&
    auth.session &&
    auth.session.role !== 'ADMIN'
  ) {
    return { name: 'overview' }
  }

  return true
})
