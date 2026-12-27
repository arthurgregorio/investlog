import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { createMemoryHistory, createRouter } from 'vue-router'
import { authApi } from '@/api/auth'
import type { AuthConfigResponse } from '@/types'
import ForgotPasswordView from './ForgotPasswordView.vue'

vi.mock('@/api/auth', () => ({
  authApi: { fetchConfig: vi.fn(), forgotPassword: vi.fn() },
}))

const EMAIL = 'maria.souza@example.com'

function configWith(passwordRecoveryEnabled: boolean): AuthConfigResponse {
  return { googleAuthEnabled: false, demoModeEnabled: false, passwordRecoveryEnabled }
}

function rejectionWith(status: number, data: unknown) {
  const config = {} as InternalAxiosRequestConfig
  return new AxiosError('Request failed', String(status), config, null, {
    status,
    statusText: '',
    headers: {},
    config,
    data,
  })
}

describe('ForgotPasswordView', () => {
  beforeEach(() => {
    vi.mocked(authApi.fetchConfig).mockReset().mockResolvedValue(configWith(true))
    vi.mocked(authApi.forgotPassword).mockReset().mockResolvedValue(undefined)
  })

  async function openView() {
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/login', name: 'login', component: { template: '<div />' } },
        { path: '/forgot-password', name: 'forgot-password', component: ForgotPasswordView },
      ],
    })
    await router.push('/forgot-password')
    const wrapper = mount(ForgotPasswordView, { global: { plugins: [router] } })
    return { router, wrapper }
  }

  async function askForLink() {
    const { wrapper } = await openView()
    await flushPromises()
    await wrapper.find('input[type="email"]').setValue(EMAIL)
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    return wrapper
  }

  it('asks for the link and answers without saying whether the account exists', async () => {
    const wrapper = await askForLink()

    expect(authApi.forgotPassword).toHaveBeenCalledExactlyOnceWith(EMAIL)
    expect(wrapper.find('h1').text()).toBe('Confira seu e-mail')
    expect(wrapper.find('[data-testid="auth-subtitle"]').text()).toBe(
      `Se ${EMAIL} estiver cadastrado, você vai receber um link para criar uma nova senha. Olhe também a caixa de spam.`,
    )
    expect(wrapper.find('form').exists()).toBe(false)
  })

  it('shows the too-many-requests message and keeps the typed e-mail', async () => {
    vi.mocked(authApi.forgotPassword).mockRejectedValueOnce(
      rejectionWith(429, { error: 'too_many_recovery_attempts' }),
    )

    const wrapper = await askForLink()

    expect(wrapper.find('[data-testid="auth-error"]').text()).toBe(
      'Muitas tentativas seguidas. Por segurança, espere alguns minutos antes de tentar de novo.',
    )
    expect(wrapper.find<HTMLInputElement>('input[type="email"]').element.value).toBe(EMAIL)

    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(wrapper.find('[data-testid="auth-error"]').exists()).toBe(false)
    expect(wrapper.find('h1').text()).toBe('Confira seu e-mail')
  })

  it('keeps the form for any other failure, which the API client reports', async () => {
    vi.mocked(authApi.forgotPassword).mockRejectedValueOnce(rejectionWith(500, {}))

    const wrapper = await askForLink()

    expect(wrapper.find('form').exists()).toBe(true)
    expect(wrapper.find('[data-testid="auth-error"]').exists()).toBe(false)
  })

  it('sends one request when submitted twice in a row', async () => {
    const { wrapper } = await openView()
    await flushPromises()
    await wrapper.find('input[type="email"]').setValue(EMAIL)
    void wrapper.find('form').trigger('submit')
    void wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(authApi.forgotPassword).toHaveBeenCalledOnce()
  })

  it('points to an administrator, without ever showing the form, when e-mail is disabled', async () => {
    vi.mocked(authApi.fetchConfig).mockResolvedValue(configWith(false))

    const { wrapper } = await openView()
    expect(wrapper.find('form').exists()).toBe(false)

    await flushPromises()
    expect(wrapper.find('form').exists()).toBe(false)
    expect(wrapper.find('[data-testid="auth-subtitle"]').text()).toBe(
      'O envio de e-mails não está ativo neste InvestLog. Peça a um administrador para redefinir sua senha.',
    )
  })

  it('still offers the form when the configuration cannot be loaded', async () => {
    vi.mocked(authApi.fetchConfig).mockRejectedValue(rejectionWith(500, {}))

    const { wrapper } = await openView()
    await flushPromises()

    expect(wrapper.find('form').exists()).toBe(true)
  })

  it('goes back to the login', async () => {
    const { router, wrapper } = await openView()
    await flushPromises()

    await wrapper.find('[data-testid="back-to-login"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.name).toBe('login')
  })
})
