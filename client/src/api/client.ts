import axios from 'axios'
import { ToastProgrammatic } from 'buefy'
import { router } from '@/router'
import { rememberPostLoginRedirect } from '@/router/postLoginRedirect'
import { recordServerActivity } from '@/api/serverActivity'
import { useAuthStore } from '@/stores/auth'
import { escapeHtml } from '@/utils/escapeHtml'

const toast = new ToastProgrammatic()

export const apiClient = axios.create({
  baseURL: '/private/v1',
  headers: { 'Content-Type': 'application/json' },
})

const SILENT_ERROR_CODES = new Set([
  'totp_required',
  'invalid_totp_code',
  'invalid_credentials',
  'too_many_recovery_attempts',
  'invalid_token',
])

// 401s from these endpoints are user-facing form outcomes (wrong password/code) that the
// calling view already reports inline — not a dead/expired session, so they're never silenced
// by URL alone here and fall through to SILENT_ERROR_CODES / the toast below as before.
const AUTH_FORM_ENDPOINTS = [
  '/auth/login',
  '/auth/totp/enroll',
  '/auth/totp/verify',
  '/profile/password',
]

function isAuthFormRequest(url: string | undefined): boolean {
  return url !== undefined && AUTH_FORM_ENDPOINTS.some((endpoint) => url.startsWith(endpoint))
}

function isSessionProbe(url: string | undefined): boolean {
  return url === '/auth/session'
}

// These endpoints' callers read `response.data.errors` themselves and show the specific
// field-validation message inline, next to the password input — the generic toast would just
// be redundant noise on top of that. Every other endpoint keeps the toast as its only feedback.
const PASSWORD_VALIDATION_ENDPOINTS = [
  /^\/auth\/register$/,
  /^\/auth\/recover-password$/,
  /^\/profile\/password$/,
  /^\/users\/[^/]+\/password$/,
]

function isPasswordValidationRequest(url: string | undefined): boolean {
  return url !== undefined && PASSWORD_VALIDATION_ENDPOINTS.some((pattern) => pattern.test(url))
}

// Withdrawals report their rejection inside the modal, which keeps the entered values so the user
// can correct them. Unlike the password endpoints above, a rejected withdrawal carries only
// `detail` and no `errors` array, so it needs its own branch rather than that array-guarded one.
const WITHDRAWAL_ENDPOINT = /^\/wallets\/[^/]+\/(stock|crypto|fund)-holdings\/[^/]+\/withdrawals$/

function isWithdrawalRequest(url: string | undefined): boolean {
  return url !== undefined && WITHDRAWAL_ENDPOINT.test(url)
}

const INCOME_ENDPOINT = /^(\/wallets\/[^/]+\/stock-holdings\/[^/]+\/income(\/[^/]+)?|\/income)$/

function isIncomeFormError(error: {
  config?: { method?: string; url?: string }
  response?: { status?: number }
}): boolean {
  return (
    ['post', 'put'].includes(error.config?.method ?? '') &&
    [400, 409].includes(error.response?.status ?? 0) &&
    INCOME_ENDPOINT.test(error.config?.url ?? '')
  )
}

const MAIL_SETTINGS_INLINE_ERRORS = [
  { method: 'put', url: /^\/mail-settings$/, status: 400 },
  { method: 'post', url: /^\/mail-settings\/test$/, status: 422 },
]

function isMailSettingsInlineError(error: {
  config?: { method?: string; url?: string }
  response?: { status?: number }
}): boolean {
  return MAIL_SETTINGS_INLINE_ERRORS.some(
    (inlineError) =>
      error.config?.method === inlineError.method &&
      error.response?.status === inlineError.status &&
      inlineError.url.test(error.config?.url ?? ''),
  )
}

const HOLDING_LEDGER_ENDPOINT = /^\/wallets\/[^/]+\/(stock|crypto|fund)-holdings\/[^/]+\/ledger$/

function isNextLedgerPageRequest(
  config: { url?: string; params?: { page?: number } } = {},
): boolean {
  return HOLDING_LEDGER_ENDPOINT.test(config.url ?? '') && (config.params?.page ?? 0) > 0
}

const HOLDING_DETAILS_ENDPOINT = /^\/wallets\/[^/]+\/(stock|crypto|fund)-holdings\/[^/]+\/details$/

function isHoldingDetailsSave(config: { method?: string; url?: string } = {}): boolean {
  return config.method === 'put' && HOLDING_DETAILS_ENDPOINT.test(config.url ?? '')
}

apiClient.interceptors.response.use(
  (response) => {
    recordServerActivity()
    return response
  },
  (error) => {
    if (axios.isCancel(error)) {
      return Promise.reject(error)
    }
    if (error.response) {
      recordServerActivity()
    }
    if (error.response?.status === 401 && !isAuthFormRequest(error.config?.url)) {
      const auth = useAuthStore()
      if (auth.session) {
        void auth.expireSession('expired')
      } else if (!isSessionProbe(error.config?.url) && router.currentRoute.value.name !== 'login') {
        rememberPostLoginRedirect(router.currentRoute.value.fullPath)
        router.push({ name: 'login' })
      }
      return Promise.reject(error)
    }
    if (SILENT_ERROR_CODES.has(error.response?.data?.error)) {
      return Promise.reject(error)
    }
    if (
      error.response?.status === 400 &&
      Array.isArray(error.response?.data?.errors) &&
      isPasswordValidationRequest(error.config?.url)
    ) {
      return Promise.reject(error)
    }
    if (error.response?.status === 400 && isWithdrawalRequest(error.config?.url)) {
      return Promise.reject(error)
    }
    if (isIncomeFormError(error)) {
      return Promise.reject(error)
    }
    if (isMailSettingsInlineError(error)) {
      return Promise.reject(error)
    }
    if (isHoldingDetailsSave(error.config)) {
      return Promise.reject(error)
    }
    if (isNextLedgerPageRequest(error.config)) {
      return Promise.reject(error)
    }
    const message: string =
      error.response?.data?.detail ??
      error.response?.data?.message ??
      'Erro ao comunicar com o servidor.'
    toast.open({ message: escapeHtml(message), type: 'is-danger', duration: 4000 })
    return Promise.reject(error)
  },
)
