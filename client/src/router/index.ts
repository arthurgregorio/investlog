import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { isPublicRoute } from '@/router/publicRoutes'
import { consumePostLoginRedirect, rememberPostLoginRedirect } from '@/router/postLoginRedirect'

export const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', redirect: { name: 'overview' } },
    { path: '/login', name: 'login', component: () => import('@/views/LoginView.vue') },
    {
      path: '/forgot-password',
      name: 'forgot-password',
      component: () => import('@/views/ForgotPasswordView.vue'),
    },
    {
      path: '/recover-password',
      name: 'recover-password',
      component: () => import('@/views/RecoverPasswordView.vue'),
    },
    {
      path: '/pending-approval',
      name: 'pending-approval',
      component: () => import('@/views/PendingApprovalView.vue'),
    },
    { path: '/overview', name: 'overview', component: () => import('@/views/OverviewView.vue') },
    {
      path: '/overview/resultados',
      name: 'overview-results',
      component: () => import('@/views/ResultsDashboardView.vue'),
    },
    {
      path: '/overview/resultados/proventos',
      name: 'income-entry',
      component: () => import('@/views/IncomeEntryView.vue'),
    },
    {
      path: '/overview/renda-fixa',
      name: 'overview-fixed-income',
      component: () => import('@/views/FixedIncomeView.vue'),
    },
    { path: '/wallets', name: 'wallets', component: () => import('@/views/WalletsView.vue') },
    {
      path: '/wallets/conciliar',
      name: 'cash-reconciliation',
      component: () => import('@/views/CashReconciliationView.vue'),
    },
    {
      path: '/wallets/:id',
      name: 'wallet-detail',
      component: () => import('@/views/WalletDetailView.vue'),
    },
    {
      path: '/investments',
      name: 'investments',
      component: () => import('@/views/InvestmentsView.vue'),
    },
    {
      path: '/strategies',
      name: 'strategies',
      component: () => import('@/views/StrategiesView.vue'),
    },
    {
      path: '/strategies/:id/plan',
      name: 'strategy-plan',
      component: () => import('@/views/ContributionPlannerView.vue'),
      props: true,
    },
    {
      path: '/notifications',
      name: 'notifications',
      component: () => import('@/views/NotificationsView.vue'),
    },
    { path: '/settings', redirect: { name: 'settings-price-currencies' } },
    {
      path: '/settings/price-currencies',
      name: 'settings-price-currencies',
      component: () => import('@/views/PriceCurrenciesView.vue'),
    },
    {
      path: '/settings/types',
      name: 'settings-types',
      component: () => import('@/views/TypesView.vue'),
    },
    {
      path: '/settings/users',
      name: 'settings-users',
      component: () => import('@/views/UsersView.vue'),
    },
    {
      path: '/settings/email',
      name: 'settings-email',
      component: () => import('@/views/EmailSettingsView.vue'),
    },
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: () => import('@/views/NotFoundView.vue'),
    },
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
