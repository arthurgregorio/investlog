import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AxiosError, CanceledError, type AxiosAdapter } from 'axios'

const toastOpen = vi.hoisted(() => vi.fn())
const auth = vi.hoisted(() => ({
  session: null as { email: string } | null,
  expireSession: vi.fn(),
}))
const routerPush = vi.hoisted(() => vi.fn())
const rememberPostLoginRedirect = vi.hoisted(() => vi.fn())

vi.mock('buefy', async (importOriginal) => ({
  ...(await importOriginal<typeof import('buefy')>()),
  ToastProgrammatic: class {
    open = toastOpen
  },
}))
vi.mock('@/router', () => ({
  router: {
    currentRoute: { value: { name: 'investments', fullPath: '/investments?type=STOCK' } },
    push: routerPush,
  },
}))
vi.mock('@/router/postLoginRedirect', () => ({ rememberPostLoginRedirect }))
vi.mock('@/stores/auth', () => ({ useAuthStore: () => auth }))

import { apiClient } from './client'
import { lastServerActivityAt } from './serverActivity'

function rejectWith(status: number, data: unknown): AxiosAdapter {
  return (config) =>
    Promise.reject(
      new AxiosError('Request failed', String(status), config, null, {
        status,
        statusText: '',
        headers: {},
        config,
        data,
      }),
    )
}

describe('apiClient error interceptor', () => {
  beforeEach(() => {
    toastOpen.mockClear()
  })

  it.each([
    [
      'a stock lot',
      '/wallets/w-1/stock-holdings/h-1/lots',
      'Esta posição está congelada e não aceita novos lotes',
    ],
    [
      'a crypto lot',
      '/wallets/w-1/crypto-holdings/h-1/lots',
      'Esta posição está congelada e não aceita novos lotes',
    ],
    [
      'a fund contribution',
      '/wallets/w-1/fund-holdings/h-1/contributions',
      'Esta posição está congelada e não aceita novos aportes',
    ],
    [
      'a reinvestment',
      '/reinvestments',
      'Tesouro Selic está congelado e não pode receber um reinvestimento',
    ],
  ])(
    'toasts the reason the server gives when %s hits a frozen holding',
    async (_label, url, detail) => {
      apiClient.defaults.adapter = rejectWith(409, { status: 409, detail })

      await expect(apiClient.post(url, {})).rejects.toBeInstanceOf(AxiosError)

      expect(toastOpen).toHaveBeenCalledWith({ message: detail, type: 'is-danger', duration: 4000 })
    },
  )

  it.each([
    ['/auth/forgot-password', 429, { error: 'too_many_recovery_attempts' }],
    ['/auth/recover-password', 400, { error: 'invalid_token' }],
    ['/auth/recover-password', 400, { errors: ['A senha deve conter um número'] }],
  ])('leaves a refused %s (%i) to the screen, which shows it inline', async (url, status, data) => {
    apiClient.defaults.adapter = rejectWith(status, data)

    await expect(apiClient.post(url, {})).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).not.toHaveBeenCalled()
  })

  it('leaves a refused SMTP settings save to the page, which shows it inline', async () => {
    apiClient.defaults.adapter = rejectWith(400, { errors: ['Informe o servidor SMTP'] })

    await expect(apiClient.put('/mail-settings', {})).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).not.toHaveBeenCalled()
  })

  it.each([
    ['post', '/wallets/w1/stock-holdings/h1/income', 400],
    ['put', '/wallets/w1/stock-holdings/h1/income/i1', 409],
    ['post', '/income', 400],
  ] as const)('leaves a refused payment to its form (%s %s)', async (method, url, status) => {
    apiClient.defaults.adapter = rejectWith(status, { detail: 'Recusado' })

    await expect(apiClient[method](url, {})).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).not.toHaveBeenCalled()
  })

  it.each([
    ['a refused removal', 'delete', '/wallets/w1/stock-holdings/h1/income/i1', 409],
    ['a payment that is not found', 'put', '/wallets/w1/stock-holdings/h1/income/i1', 404],
  ] as const)('still toasts %s', async (_case, method, url, status) => {
    apiClient.defaults.adapter = rejectWith(status, { detail: 'Recusado' })

    await expect(apiClient[method](url)).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).toHaveBeenCalled()
  })

  it('leaves a failed test email to the page, which shows the SMTP message inline', async () => {
    apiClient.defaults.adapter = rejectWith(422, { detail: '535 Authentication failed' })

    await expect(apiClient.post('/mail-settings/test', {})).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).not.toHaveBeenCalled()
  })

  it.each([
    ['a refused switch change', 'patch', '/mail-settings/enabled', 400],
    ['a forbidden settings save', 'put', '/mail-settings', 403],
    ['a test email the demo mode refuses', 'post', '/mail-settings/test', 403],
  ])('still toasts %s', async (_label, method, url, status) => {
    apiClient.defaults.adapter = rejectWith(status, { detail: 'Recusado' })

    await expect(apiClient.request({ method, url, data: {} })).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).toHaveBeenCalledWith({
      message: 'Recusado',
      type: 'is-danger',
      duration: 4000,
    })
  })

  it('escapes HTML in the server problem detail before the toast renders it', async () => {
    const detail = '<img src=x onerror=alert(1)>'
    apiClient.defaults.adapter = rejectWith(409, { status: 409, detail })

    await expect(apiClient.post('/reinvestments', {})).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).toHaveBeenCalledWith({
      message: '&lt;img src=x onerror=alert(1)&gt;',
      type: 'is-danger',
      duration: 4000,
    })
    const renderedMessage = toastOpen.mock.calls[0][0].message
    const container = document.createElement('div')
    container.innerHTML = renderedMessage
    expect(container.querySelector('img')).toBeNull()
    expect(container.textContent).toBe(detail)
  })

  it('falls back to a generic message when the server gives no reason', async () => {
    apiClient.defaults.adapter = rejectWith(409, {})

    await expect(apiClient.post('/reinvestments', {})).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).toHaveBeenCalledWith({
      message: 'Erro ao comunicar com o servidor.',
      type: 'is-danger',
      duration: 4000,
    })
  })
})

describe('apiClient session handling', () => {
  beforeEach(() => {
    vi.useFakeTimers({ now: new Date('2026-10-12T10:00:00Z') })
    toastOpen.mockClear()
    routerPush.mockClear()
    rememberPostLoginRedirect.mockClear()
    auth.expireSession.mockClear()
    auth.session = null
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('records server activity on a successful response', async () => {
    apiClient.defaults.adapter = (config) =>
      Promise.resolve({ data: {}, status: 200, statusText: 'OK', headers: {}, config })
    vi.setSystemTime(new Date('2026-10-12T10:05:00Z'))

    await apiClient.get('/wallets')

    expect(lastServerActivityAt()).toBe(new Date('2026-10-12T10:05:00Z').getTime())
  })

  it('records server activity on an error response', async () => {
    apiClient.defaults.adapter = rejectWith(409, {})
    vi.setSystemTime(new Date('2026-10-12T10:07:00Z'))

    await expect(apiClient.post('/reinvestments', {})).rejects.toBeInstanceOf(AxiosError)

    expect(lastServerActivityAt()).toBe(new Date('2026-10-12T10:07:00Z').getTime())
  })

  it('does not count a request that never reached the server as activity', async () => {
    apiClient.defaults.adapter = (config) =>
      Promise.reject(new AxiosError('Network Error', 'ERR_NETWORK', config))
    const before = lastServerActivityAt()
    vi.setSystemTime(new Date('2026-10-12T11:00:00Z'))

    await expect(apiClient.get('/wallets')).rejects.toBeInstanceOf(AxiosError)

    expect(lastServerActivityAt()).toBe(before)
  })

  it('expires a live session on a 401, without a toast', async () => {
    auth.session = { email: 'admin@admin.com' }
    apiClient.defaults.adapter = rejectWith(401, {})

    await expect(apiClient.get('/wallets')).rejects.toBeInstanceOf(AxiosError)

    expect(auth.expireSession).toHaveBeenCalledWith('expired')
    expect(routerPush).not.toHaveBeenCalled()
    expect(toastOpen).not.toHaveBeenCalled()
  })

  it('sends a visitor without a session to the login page on a 401', async () => {
    apiClient.defaults.adapter = rejectWith(401, {})

    await expect(apiClient.get('/wallets')).rejects.toBeInstanceOf(AxiosError)

    expect(auth.expireSession).not.toHaveBeenCalled()
    expect(rememberPostLoginRedirect).toHaveBeenCalledWith('/investments?type=STOCK')
    expect(routerPush).toHaveBeenCalledWith({ name: 'login' })
  })

  it('leaves a 401 from the boot-time session probe to the router guard', async () => {
    apiClient.defaults.adapter = rejectWith(401, {})

    await expect(apiClient.get('/auth/session')).rejects.toBeInstanceOf(AxiosError)

    expect(auth.expireSession).not.toHaveBeenCalled()
    expect(rememberPostLoginRedirect).not.toHaveBeenCalled()
    expect(routerPush).not.toHaveBeenCalled()
    expect(toastOpen).not.toHaveBeenCalled()
  })
})

describe('apiClient cancelled requests', () => {
  it('rejects a deliberately cancelled request without a toast', async () => {
    toastOpen.mockClear()
    apiClient.defaults.adapter = () => Promise.reject(new CanceledError())

    await expect(apiClient.get('/holdings/report/pdf')).rejects.toBeInstanceOf(CanceledError)

    expect(toastOpen).not.toHaveBeenCalled()
  })
})

describe('apiClient holding ledger errors', () => {
  beforeEach(() => {
    toastOpen.mockClear()
  })

  async function requestLedger(url: string, page: number) {
    apiClient.defaults.adapter = rejectWith(500, {})
    await expect(apiClient.get(url, { params: { page, size: 10 } })).rejects.toBeInstanceOf(
      AxiosError,
    )
  }

  it.each(['stock', 'crypto', 'fund'])(
    'leaves a failed next page of a %s holding to the list',
    async (kind) => {
      await requestLedger(`/wallets/w-1/${kind}-holdings/h-1/ledger`, 1)

      expect(toastOpen).not.toHaveBeenCalled()
    },
  )

  it.each([
    ['the first page or a reload', '/wallets/w-1/stock-holdings/h-1/ledger', 0],
    ['a page of the wallet ledger', '/wallets/w-1/ledger', 1],
  ])('still toasts when %s fails', async (_label, url, page) => {
    await requestLedger(url, page)

    expect(toastOpen).toHaveBeenCalledTimes(1)
  })
})

describe('apiClient holding details errors', () => {
  beforeEach(() => {
    toastOpen.mockClear()
  })

  it.each(['stock', 'crypto', 'fund'])(
    'leaves a failed save of a %s holding to the edit dialog',
    async (kind) => {
      apiClient.defaults.adapter = rejectWith(400, { errors: ['O nome é obrigatório'] })

      await expect(
        apiClient.put(`/wallets/w-1/${kind}-holdings/h-1/details`, {}),
      ).rejects.toBeInstanceOf(AxiosError)

      expect(toastOpen).not.toHaveBeenCalled()
    },
  )

  it('still toasts a failed request for another part of a holding', async () => {
    apiClient.defaults.adapter = rejectWith(500, {})

    await expect(apiClient.get('/wallets/w-1/stock-holdings/h-1')).rejects.toBeInstanceOf(
      AxiosError,
    )

    expect(toastOpen).toHaveBeenCalledTimes(1)
  })
})
