import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AxiosError, type AxiosAdapter } from 'axios'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'

const toastOpen = vi.hoisted(() => vi.fn())

vi.mock('buefy', async (importOriginal) => ({
  ...(await importOriginal<typeof import('buefy')>()),
  ToastProgrammatic: class {
    open = toastOpen
  },
}))
vi.mock('@/router', () => ({
  router: { currentRoute: { value: { name: 'wallets' } }, push: vi.fn() },
}))

import { apiClient } from './client'
import AddPositionModal from '@/components/investments/AddPositionModal.vue'
import EditHoldingModal from '@/components/investments/EditHoldingModal.vue'
import WithdrawCashModal from '@/components/wallets/WithdrawCashModal.vue'
import UsersView from '@/views/UsersView.vue'
import { pagedResponse } from '@/test/pagedResponseFixture'

function answerWith(status: number, data: unknown): AxiosAdapter {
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

const serverDown: AxiosAdapter = (config) =>
  Promise.reject(new AxiosError('Network Error', 'ERR_NETWORK', config))

const failures: [string, AxiosAdapter, string | null][] = [
  ['a refusal', answerWith(400, { detail: 'Recusado pelo servidor' }), 'Recusado pelo servidor'],
  ['a server error', answerWith(500, { detail: 'Falha no servidor' }), 'Falha no servidor'],
  ['a server that is down', serverDown, null],
]

let activeWrapper: VueWrapper | undefined

async function submitForm(wrapper: VueWrapper, amountSelector: string, submitLabel: string) {
  activeWrapper = wrapper
  await wrapper.get(amountSelector).setValue('10')
  const submit = wrapper.findAll('button').find((button) => button.text() === submitLabel)
  await submit!.trigger('click')
  await flushPromises()
}

function occurrences(wrapper: VueWrapper, message: string) {
  return wrapper.text().split(message).length - 1
}

describe('a failure its screen reports', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    toastOpen.mockClear()
  })

  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it.each(failures)(
    'shows %s on a cash withdrawal once, inside the modal',
    async (_label, adapter, reason) => {
      apiClient.defaults.adapter = adapter
      const wrapper = mount(WithdrawCashModal, {
        props: { walletId: 'w1', walletName: 'Ações', currency: 'BRL', cash: 500 },
        attachTo: document.body,
      })

      await submitForm(wrapper, 'input[inputmode="numeric"]', 'Sacar')

      expect(occurrences(wrapper, reason ?? 'Não foi possível registrar o saque.')).toBe(1)
      expect(toastOpen).not.toHaveBeenCalled()
    },
  )

  it.each(failures)(
    'shows %s on a new contribution once, inside the modal',
    async (_label, adapter, reason) => {
      apiClient.defaults.adapter = adapter
      const wrapper = mount(AddPositionModal, {
        props: { walletId: 'w1', holdingId: 'h1', kind: 'FUNDS', walletCurrency: 'BRL' },
        attachTo: document.body,
      })

      await submitForm(wrapper, 'input[inputmode="numeric"]', 'Registrar aporte')

      expect(occurrences(wrapper, reason ?? 'Não foi possível salvar o lançamento.')).toBe(1)
      expect(toastOpen).not.toHaveBeenCalled()
    },
  )

  it.each(failures)(
    'shows %s on a holding edit once, inside the modal',
    async (_label, adapter, reason) => {
      apiClient.defaults.adapter = (config) =>
        config.method === 'put'
          ? adapter(config)
          : Promise.resolve({
              data: config.url === '/strategies' ? [] : pagedResponse([]),
              status: 200,
              statusText: '',
              headers: {},
              config,
            })
      const wrapper = mount(EditHoldingModal, {
        props: {
          walletId: 'w1',
          walletName: 'Cripto',
          kind: 'CRYPTO',
          detail: {
            id: 'h1',
            walletId: 'w1',
            typeId: null,
            typeName: null,
            segmentId: null,
            segmentName: null,
            ticker: 'BTC',
            name: 'Bitcoin',
            currentPrice: 1,
            frozen: false,
            strategyClassId: undefined,
            firstPurchaseDate: null,
            realizedProfit: null,
            movementCount: 0,
          },
        },
        attachTo: document.body,
      })
      activeWrapper = wrapper
      await flushPromises()

      await wrapper
        .get('[data-testid="edit-holding-name"] input, input[data-testid="edit-holding-name"]')
        .setValue('Ouro digital')
      await wrapper.get('[data-testid="edit-holding-submit"]').trigger('click')
      await flushPromises()

      expect(occurrences(wrapper, reason ?? 'Não foi possível salvar o investimento.')).toBe(1)
      expect(toastOpen).not.toHaveBeenCalled()
    },
  )

  it.each(failures)(
    'shows %s on a screen that could not load with its retry alone',
    async (_label, adapter) => {
      apiClient.defaults.adapter = adapter
      activeWrapper = mount(UsersView)
      await flushPromises()

      expect(activeWrapper.findAll('[data-testid="load-error"]')).toHaveLength(1)
      expect(toastOpen).not.toHaveBeenCalled()
    },
  )

  it('cannot be closed while the request that owns its failure is running', async () => {
    let fail = () => {}
    apiClient.defaults.adapter = (config) =>
      new Promise((_resolve, reject) => {
        fail = () => reject(new AxiosError('Network Error', 'ERR_NETWORK', config))
      })
    const wrapper = mount(WithdrawCashModal, {
      props: { walletId: 'w1', walletName: 'Ações', currency: 'BRL', cash: 500 },
      attachTo: document.body,
    })

    await submitForm(wrapper, 'input[inputmode="numeric"]', 'Sacar')
    document.dispatchEvent(new KeyboardEvent('keyup', { key: 'Escape' }))
    await flushPromises()

    const cancel = wrapper.findAll('button').find((button) => button.text() === 'Cancelar')
    expect(cancel!.attributes('disabled')).toBeDefined()
    expect(wrapper.get('button[aria-label="Fechar"]').attributes('disabled')).toBeDefined()
    expect(wrapper.emitted('close')).toBeUndefined()

    fail()
    await flushPromises()

    expect(occurrences(wrapper, 'Não foi possível registrar o saque.')).toBe(1)
    expect(wrapper.get('button[aria-label="Fechar"]').attributes('disabled')).toBeUndefined()
    expect(toastOpen).not.toHaveBeenCalled()
  })
})
