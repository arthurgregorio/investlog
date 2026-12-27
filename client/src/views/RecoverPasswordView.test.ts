import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { createMemoryHistory, createRouter } from 'vue-router'
import { authApi } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'
import RecoverPasswordView from './RecoverPasswordView.vue'
import { fieldByLabel } from '@/test/queries'

vi.mock('@/api/auth', () => ({ authApi: { recoverPassword: vi.fn() } }))

const EMAIL = 'maria.souza@example.com'
const RECOVERY_LINK = recoveryLink('abc123', EMAIL)

function recoveryLink(token: string, email: string) {
  return `/recover-password#token=${token}&email=${encodeURIComponent(email)}`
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

function fieldErrors(wrapper: VueWrapper) {
  return wrapper
    .findAll('p')
    .filter((paragraph) => paragraph.classes().includes('is-danger'))
    .map((paragraph) => paragraph.text())
}

describe('RecoverPasswordView', () => {
  beforeEach(() => {
    vi.mocked(authApi.recoverPassword).mockReset().mockResolvedValue(undefined)
  })

  async function openView(path = RECOVERY_LINK) {
    const pinia = createTestingPinia()
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/login', name: 'login', component: { template: '<div />' } },
        {
          path: '/forgot-password',
          name: 'forgot-password',
          component: { template: '<div />' },
        },
        { path: '/recover-password', name: 'recover-password', component: RecoverPasswordView },
      ],
    })
    await router.push(path)
    const wrapper = mount(RecoverPasswordView, { global: { plugins: [pinia, router] } })
    return { router, wrapper }
  }

  type Wrapper = Awaited<ReturnType<typeof openView>>['wrapper']

  async function fillPasswords(wrapper: Wrapper, password: string, confirmation: string) {
    await fieldByLabel(wrapper, 'Nova senha').setValue(password)
    await fieldByLabel(wrapper, 'Confirmar nova senha').setValue(confirmation)
  }

  async function savePassword(wrapper: Wrapper) {
    await fillPasswords(wrapper, 'Carteira2026', 'Carteira2026')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
  }

  it('says which account the new password is for', async () => {
    const { wrapper } = await openView()

    expect(wrapper.find('h1').text()).toBe('Criar nova senha')
    expect(wrapper.find('[data-testid="auth-subtitle"]').text()).toBe(`Para a conta ${EMAIL}.`)
  })

  it.each([
    ['nothing is typed', '', '', false],
    ['a requirement is missing', 'carteira2', 'carteira2', false],
    ['the confirmation is missing', 'Carteira2026', '', false],
    ['the confirmation is different', 'Carteira2026', 'Carteira2025', false],
    ['both match and meet the requirements', 'Carteira2026', 'Carteira2026', true],
  ])('sets whether it can save when %s', async (_case, password, confirmation, enabled) => {
    const { wrapper } = await openView()

    await fillPasswords(wrapper, password, confirmation)
    await wrapper.find('form').trigger('submit')

    expect(wrapper.find('button[type="submit"]').attributes('disabled') === undefined).toBe(enabled)
    expect(authApi.recoverPassword).toHaveBeenCalledTimes(enabled ? 1 : 0)
  })

  it('points out a different confirmation under its field', async () => {
    const { wrapper } = await openView()

    await fillPasswords(wrapper, 'Carteira2026', 'Carteira2025')
    expect(fieldErrors(wrapper)).toEqual(['As senhas não coincidem.'])

    await fillPasswords(wrapper, 'Carteira2026', 'Carteira2026')
    expect(fieldErrors(wrapper)).toEqual([])
  })

  it('saves the new password and goes to the login with the confirmation', async () => {
    const { router, wrapper } = await openView()

    await savePassword(wrapper)

    expect(authApi.recoverPassword).toHaveBeenCalledExactlyOnceWith('abc123', EMAIL, 'Carteira2026')
    expect(router.currentRoute.value.fullPath).toBe('/login?reason=password-recovered')
    expect(wrapper.find('h1').text()).toBe('Criar nova senha')
  })

  it.each(['maria+teste@example.com', 'maria&teste@example.com', 'maria%25teste@example.com'])(
    'sends the address %s exactly as the link carries it',
    async (email) => {
      const { wrapper } = await openView(recoveryLink('abc123', email))

      await savePassword(wrapper)

      expect(authApi.recoverPassword).toHaveBeenCalledExactlyOnceWith(
        'abc123',
        email,
        'Carteira2026',
      )
    },
  )

  it('starts over when another link opens in the same tab', async () => {
    vi.mocked(authApi.recoverPassword).mockRejectedValueOnce(
      rejectionWith(400, { error: 'invalid_token' }),
    )
    const { router, wrapper } = await openView()
    await savePassword(wrapper)
    expect(wrapper.find('h1').text()).toBe('Link inválido ou expirado')

    await router.push(recoveryLink('def456', 'joao@example.com'))
    await flushPromises()

    expect(wrapper.find('[data-testid="auth-subtitle"]').text()).toBe(
      'Para a conta joao@example.com.',
    )
    expect(wrapper.find<HTMLInputElement>('input').element.value).toBe('')

    await savePassword(wrapper)
    expect(authApi.recoverPassword).toHaveBeenLastCalledWith(
      'def456',
      'joao@example.com',
      'Carteira2026',
    )
  })

  it('ends a session still open in this browser, so the login is reachable', async () => {
    const { wrapper } = await openView()
    const auth = useAuthStore()
    auth.session = {
      name: 'Maria Souza',
      email: EMAIL,
      role: 'USER',
      status: 'APPROVED',
      authProvider: 'LOCAL',
      demoModeEnabled: false,
    }

    await savePassword(wrapper)

    expect(auth.expireSession).toHaveBeenCalledExactlyOnceWith('password-recovered')
  })

  it('replaces the form when the server refuses the link', async () => {
    vi.mocked(authApi.recoverPassword).mockRejectedValue(
      rejectionWith(400, { error: 'invalid_token' }),
    )
    const { router, wrapper } = await openView()

    await savePassword(wrapper)

    expect(wrapper.find('h1').text()).toBe('Link inválido ou expirado')
    expect(wrapper.find('form').exists()).toBe(false)

    await wrapper.find('[data-testid="request-new-link"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.name).toBe('forgot-password')
  })

  it.each([
    '/recover-password',
    '/recover-password#token=abc123',
    `/recover-password#email=${EMAIL}`,
    `/recover-password#token=&email=${EMAIL}`,
    `/recover-password?token=abc123&email=${EMAIL}`,
  ])('shows the invalid link straight away for %s', async (path) => {
    const { wrapper } = await openView(path)

    expect(wrapper.find('h1').text()).toBe('Link inválido ou expirado')
    expect(wrapper.find('form').exists()).toBe(false)
  })

  it('shows the password rule the server refused until the password changes', async () => {
    vi.mocked(authApi.recoverPassword).mockRejectedValue(
      rejectionWith(400, { errors: ['A senha é muito longa'] }),
    )
    const { wrapper } = await openView()

    await savePassword(wrapper)
    expect(fieldErrors(wrapper)).toEqual(['A senha é muito longa'])

    await fillPasswords(wrapper, 'Carteira2027', 'Carteira2027')
    expect(fieldErrors(wrapper)).toEqual([])
  })

  it('keeps the form for any other failure, which the API client reports', async () => {
    vi.mocked(authApi.recoverPassword).mockRejectedValue(rejectionWith(500, {}))
    const { wrapper } = await openView()

    await savePassword(wrapper)

    expect(wrapper.find('h1').text()).toBe('Criar nova senha')
    expect(wrapper.find<HTMLInputElement>('input').element.value).toBe('Carteira2026')
  })
})
