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
import { authApi } from './auth'
import { cashApi } from './cash'
import { holdingsApi } from './holdings'
import { incomeApi } from './income'
import { mailSettingsApi } from './mailSettings'
import { profileApi } from './profile'
import { reinvestmentsApi } from './reinvestments'
import { resultsApi } from './results'
import { strategiesApi } from './strategies'
import { usersAdminApi } from './usersAdmin'
import { walletDetailApi } from './walletDetail'
import { walletLedgerApi } from './walletLedger'
import { walletsApi } from './wallets'
import { walletMovesApi } from './walletMoves'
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

  it('toasts the reason the server gives to a request that declares nothing', async () => {
    const detail = 'Esta posição está congelada e não aceita novos lotes'
    apiClient.defaults.adapter = rejectWith(409, { status: 409, detail })

    await expect(apiClient.post('/anything', {})).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).toHaveBeenCalledWith({ message: detail, type: 'is-danger', duration: 4000 })
  })

  it.each([
    ['/auth/forgot-password', 429, { error: 'too_many_recovery_attempts' }],
    ['/auth/recover-password', 400, { error: 'invalid_token' }],
  ])('leaves a refused %s (%i) to the screen by its error code', async (url, status, data) => {
    apiClient.defaults.adapter = rejectWith(status, data)

    await expect(apiClient.post(url, {})).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).not.toHaveBeenCalled()
  })

  it('leaves a status the request declares to the screen', async () => {
    apiClient.defaults.adapter = rejectWith(409, { detail: 'Recusado' })

    await expect(
      apiClient.post('/anything', {}, { inlineErrorStatuses: [400, 409] }),
    ).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).not.toHaveBeenCalled()
  })

  it('still toasts a status the request does not declare', async () => {
    apiClient.defaults.adapter = rejectWith(500, { detail: 'Recusado' })

    await expect(
      apiClient.post('/anything', {}, { inlineErrorStatuses: [400] }),
    ).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).toHaveBeenCalledTimes(1)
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

describe('API functions whose screen shows the refusal', () => {
  const lot = { lotDate: '2026-10-01', quantity: 1, price: 1 }
  const contribution = { contributionDate: '2026-10-01', amount: 1 }
  const transfer = { destinationWalletId: 'w2', transferDate: '2026-10-01', amount: 1 }
  const bankWithdrawal = { withdrawalDate: '2026-10-01', amount: 1 }
  const withdrawal = { resultDate: '2026-10-01', quantity: 1, unitPrice: 1, fees: 0, taxes: 0 }
  const fundWithdrawal = { resultDate: '2026-10-01', amount: 1, fees: 0, taxes: 0 }
  const reinvestment = {
    sourceKind: 'STOCKS',
    sourceHoldingId: 'h1',
    destinationKind: 'STOCKS',
    destinationHoldingId: 'h2',
    reinvestmentDate: '2026-10-01',
    fees: 0,
    taxes: 0,
  } as const
  const income = { paymentDate: '2026-10-01', type: 'DIVIDEND', amount: 1 } as never

  const formActions: [string, number, () => Promise<unknown>][] = [
    ['a move', 400, () => walletMovesApi.move('w1', { destinationWalletId: 'w2', items: [] })],
    ['a reinvestment', 400, () => reinvestmentsApi.reinvest(reinvestment)],
    ['a reinvestment into a frozen holding', 409, () => reinvestmentsApi.reinvest(reinvestment)],
    ['a cash transfer', 400, () => cashApi.transfer('w1', transfer)],
    ['a bank withdrawal', 400, () => cashApi.withdrawToBank('w1', bankWithdrawal)],
    ['a reconciliation', 400, () => cashApi.markReconciled('w1')],
    ['a stock lot', 400, () => holdingsApi.addStockLot('w1', 'h1', lot)],
    ['a crypto lot', 400, () => holdingsApi.addCryptoLot('w1', 'h1', lot)],
    ['a fund contribution', 400, () => holdingsApi.addContribution('w1', 'h1', contribution)],
    ['a stock lot edit', 400, () => holdingsApi.updateStockLot('w1', 'h1', 'l1', lot)],
    ['a crypto lot edit', 400, () => holdingsApi.updateCryptoLot('w1', 'h1', 'l1', lot)],
    [
      'a contribution edit',
      400,
      () => holdingsApi.updateFundContribution('w1', 'h1', 'c1', contribution),
    ],
    ['a contribution plan', 400, () => strategiesApi.planContribution('s1', 10)],
    ['a stock redemption', 400, () => resultsApi.withdrawFromStockHolding('w1', 'h1', withdrawal)],
    [
      'a crypto redemption',
      400,
      () => resultsApi.withdrawFromCryptoHolding('w1', 'h1', withdrawal),
    ],
    [
      'a fund redemption',
      400,
      () => resultsApi.withdrawFromFundHolding('w1', 'h1', fundWithdrawal),
    ],
    ['a payment', 400, () => incomeApi.create('w1', 'h1', income)],
    ['a payment edit', 409, () => incomeApi.update('w1', 'h1', 'i1', income)],
    ['a batch of payments', 400, () => incomeApi.createMany([])],
  ]

  const refusalOnlyActions: typeof formActions = [
    ['the SMTP settings', 400, () => mailSettingsApi.save({} as never)],
    ['a test e-mail', 422, () => mailSettingsApi.sendTest('a@example.com')],
    ['a registration', 400, () => authApi.register('Nome', 'a@example.com', 'x')],
    ['a password recovery', 400, () => authApi.recoverPassword('t', 'a@example.com', 'x')],
    ['a password change', 400, () => profileApi.changePassword('a', 'b')],
    ['a password reset', 400, () => usersAdminApi.resetPassword('u1', 'b')],
  ]

  const networkError: AxiosAdapter = (config) =>
    Promise.reject(new AxiosError('Network Error', 'ERR_NETWORK', config))

  beforeEach(() => {
    toastOpen.mockClear()
  })

  it.each([...formActions, ...refusalOnlyActions])(
    'does not toast %s refused with %i',
    async (_label, status, run) => {
      apiClient.defaults.adapter = rejectWith(status, { detail: 'Recusado' })

      await expect(run()).rejects.toBeInstanceOf(AxiosError)

      expect(toastOpen).not.toHaveBeenCalled()
    },
  )

  it.each(formActions)(
    'leaves every other failure of %s to the form',
    async (_label, _status, run) => {
      for (const adapter of [rejectWith(500, { detail: 'Falhou' }), networkError]) {
        apiClient.defaults.adapter = adapter

        await expect(run()).rejects.toBeInstanceOf(AxiosError)
      }

      expect(toastOpen).not.toHaveBeenCalled()
    },
  )

  it.each(refusalOnlyActions)(
    'still toasts %s when the server fails',
    async (_label, _status, run) => {
      apiClient.defaults.adapter = rejectWith(500, { detail: 'Falhou' })

      await expect(run()).rejects.toBeInstanceOf(AxiosError)

      expect(toastOpen).toHaveBeenCalledTimes(1)
    },
  )
})

describe('sign-in forms answering 401', () => {
  beforeEach(() => {
    toastOpen.mockClear()
    auth.expireSession.mockClear()
    routerPush.mockClear()
    auth.session = { email: 'admin@admin.com' }
  })

  afterEach(() => {
    auth.session = null
  })

  it.each([
    ['login', () => authApi.login('a@example.com', 'x')],
    ['enrolment', () => authApi.enroll('a@example.com', 'x')],
    ['verification', () => authApi.verify('a@example.com', 'x', '000000')],
    ['password change', () => profileApi.changePassword('a', 'b')],
  ])('keeps the session when the %s is refused', async (_label, run) => {
    apiClient.defaults.adapter = rejectWith(401, { error: 'invalid_credentials' })

    await expect(run()).rejects.toBeInstanceOf(AxiosError)

    expect(auth.expireSession).not.toHaveBeenCalled()
    expect(routerPush).not.toHaveBeenCalled()
    expect(toastOpen).not.toHaveBeenCalled()
  })

  it('still expires the session on a 401 from a request that declares inline errors', async () => {
    apiClient.defaults.adapter = rejectWith(401, {})

    await expect(apiClient.get('/anything', { inlineErrorStatuses: 'any' })).rejects.toBeInstanceOf(
      AxiosError,
    )

    expect(auth.expireSession).toHaveBeenCalledWith('expired')
  })
})

describe('apiClient holding ledger errors', () => {
  beforeEach(() => {
    toastOpen.mockClear()
  })

  const ledgers = [
    ['stock', holdingsApi.getStockLedger],
    ['crypto', holdingsApi.getCryptoLedger],
    ['fund', holdingsApi.getFundLedger],
  ] as const

  it.each(ledgers)('leaves a failed next page of a %s holding to the list', async (_kind, read) => {
    apiClient.defaults.adapter = rejectWith(500, {})

    await expect(read('w-1', 'h-1', { page: 1, size: 10 })).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).not.toHaveBeenCalled()
  })

  it('stays quiet when the next page never reaches the server', async () => {
    apiClient.defaults.adapter = (config) =>
      Promise.reject(new AxiosError('Network Error', 'ERR_NETWORK', config))

    await expect(
      holdingsApi.getStockLedger('w-1', 'h-1', { page: 1, size: 10 }),
    ).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).not.toHaveBeenCalled()
  })

  it.each([
    [
      'the first page or a reload',
      () => holdingsApi.getStockLedger('w-1', 'h-1', { page: 0, size: 10 }),
    ],
  ])('still toasts when %s fails', async (_label, read) => {
    apiClient.defaults.adapter = rejectWith(500, {})

    await expect(read()).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).toHaveBeenCalledTimes(1)
  })
})

describe('apiClient reads shown by their screen', () => {
  beforeEach(() => {
    toastOpen.mockClear()
  })

  it.each([
    ['the wallet page', () => walletDetailApi.get('w-1')],
    ['the wallet ledger', () => walletLedgerApi.findAll('w-1', { page: 0, size: 10 })],
    ['the results summary', () => resultsApi.getSummary()],
    ['the stock income', () => incomeApi.findHoldings()],
    ['the reconciliation', () => cashApi.findReconciliation()],
  ])('leaves a failed load of %s to it', async (_label, read) => {
    apiClient.defaults.adapter = rejectWith(500, {})

    await expect(read()).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).not.toHaveBeenCalled()
  })

  it.each([
    ['the wallets', () => walletsApi.findAll()],
    ['an allocation', () => strategiesApi.findAllocation('s-1')],
  ])('still toasts a failed load of %s, which not every screen reports', async (_label, read) => {
    apiClient.defaults.adapter = rejectWith(500, {})

    await expect(read()).rejects.toBeInstanceOf(AxiosError)

    expect(toastOpen).toHaveBeenCalledTimes(1)
  })
})

describe('apiClient holding details errors', () => {
  beforeEach(() => {
    toastOpen.mockClear()
  })

  it.each(['STOCKS', 'CRYPTO', 'FUNDS'] as const)(
    'leaves a failed save of a %s holding to the edit dialog',
    async (kind) => {
      apiClient.defaults.adapter = rejectWith(400, { errors: ['O nome é obrigatório'] })

      await expect(
        holdingsApi.updateHoldingDetails(kind, 'w-1', 'h-1', {
          name: '',
          typeId: null,
          segmentId: null,
          strategyClassId: null,
        }),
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
