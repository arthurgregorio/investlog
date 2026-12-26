import axios, { type AxiosError } from 'axios'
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

declare module 'axios' {
  interface AxiosRequestConfig {
    inlineErrorStatuses?: readonly number[] | 'any'
    answersUnauthorized?: boolean
  }
}

function isSessionProbe(url: string | undefined): boolean {
  return url === '/auth/session'
}

function isShownInline(error: AxiosError): boolean {
  const statuses = error.config?.inlineErrorStatuses
  if (statuses === 'any') return true
  return statuses?.includes(error.response?.status ?? 0) ?? false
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
    if (error.response?.status === 401 && !error.config?.answersUnauthorized) {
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
    if (isShownInline(error)) {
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
