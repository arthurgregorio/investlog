import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { authApi } from '@/api/auth'
import { router } from '@/router'
import { forgetPostLoginRedirect, rememberPostLoginRedirect } from '@/router/postLoginRedirect'
import { resetUserStores } from '@/stores/resetUserStores'
import type { SessionResponse, TotpEnrollResponse } from '@/types'

export type LoginStatus =
  'authenticated' | 'needs_enrollment' | 'totp_required' | 'invalid_totp_code'

export type SessionEndReason = 'inactivity' | 'expired' | 'password-recovered'

async function enrollTotp(email: string, password: string): Promise<TotpEnrollResponse> {
  return authApi.enroll(email, password)
}

async function register(name: string, email: string, password: string): Promise<void> {
  await authApi.register(name, email, password)
}

export const useAuthStore = defineStore('auth', () => {
  const session = ref<SessionResponse | null>(null)
  const loading = ref(false)
  const endingSession = ref(false)
  const isAdmin = computed(() => session.value?.role === 'ADMIN')

  async function startSession(newSession: SessionResponse) {
    session.value = newSession
    await router.replace({ name: 'overview' })
  }

  async function endSession(reason?: SessionEndReason) {
    if (reason) {
      rememberPostLoginRedirect(router.currentRoute.value.fullPath)
    } else {
      forgetPostLoginRedirect()
    }
    endingSession.value = true
    const login = reason ? { name: 'login', query: { reason } } : { name: 'login' }
    try {
      await router.replace(login)
    } catch {
      window.location.replace(router.resolve(login).href)
    } finally {
      endingSession.value = false
      session.value = null
      resetUserStores()
    }
  }

  async function login(
    email: string,
    password: string,
    totpCode?: string,
    trustDevice?: boolean,
  ): Promise<LoginStatus> {
    const outcome = await authApi.login(email, password, totpCode, trustDevice)
    if (outcome.status === 'authenticated') {
      await startSession(outcome.session)
    }
    return outcome.status
  }

  async function verifyTotp(email: string, password: string, code: string): Promise<void> {
    await startSession(await authApi.verify(email, password, code))
  }

  async function linkGoogleAccount(linkToken: string, password: string): Promise<void> {
    await startSession(await authApi.linkGoogleAccount(linkToken, password))
  }

  async function logout() {
    await authApi.logout()
    await endSession()
  }

  async function expireSession(reason: SessionEndReason) {
    if (!session.value || endingSession.value) return
    authApi.logout().catch(() => undefined)
    await endSession(reason)
  }

  async function restoreSession() {
    loading.value = true
    try {
      session.value = await authApi.fetchSession()
    } catch {
      session.value = null
    } finally {
      loading.value = false
    }
  }

  return {
    session,
    loading,
    endingSession,
    isAdmin,
    login,
    enrollTotp,
    verifyTotp,
    linkGoogleAccount,
    register,
    logout,
    expireSession,
    restoreSession,
  }
})
