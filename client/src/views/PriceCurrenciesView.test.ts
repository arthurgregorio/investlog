import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import PriceCurrenciesView from './PriceCurrenciesView.vue'
import { stockPriceSyncApi } from '@/api/stockPriceSync'
import { cryptoPriceSyncApi } from '@/api/cryptoPriceSync'
import { useAuthStore } from '@/stores/auth'
import { useConfigurationsStore } from '@/stores/configurations'
import { useRatesStore } from '@/stores/rates'
import type { CurrencyRate } from '@/types'

vi.mock('@/api/stockPriceSync', () => ({ stockPriceSyncApi: { forceSync: vi.fn() } }))
vi.mock('@/api/cryptoPriceSync', () => ({ cryptoPriceSyncApi: { forceSync: vi.fn() } }))

const rates: CurrencyRate[] = [
  { currencyCode: 'BRL', rate: 1 },
  { currencyCode: 'USD', rate: 5.2 },
  { currencyCode: 'EUR', rate: 6.1 },
]

let activeWrapper: VueWrapper | undefined

function flushPromises() {
  return new Promise((resolve) => setTimeout(resolve, 0))
}

async function mountView(
  options: { demoModeEnabled?: boolean; configurations?: Record<string, string> } = {},
) {
  const { demoModeEnabled = false, configurations = {} } = options
  const wrapper = mount(PriceCurrenciesView, {
    global: { plugins: [createTestingPinia()], config: { errorHandler: () => undefined } },
    attachTo: document.body,
  })
  activeWrapper = wrapper
  const ratesStore = useRatesStore()
  ratesStore.rates = rates
  const configurationsStore = useConfigurationsStore()
  configurationsStore.values = configurations
  useAuthStore().session = {
    name: 'Admin',
    email: 'admin@admin.com',
    role: 'ADMIN',
    status: 'APPROVED',
    authProvider: 'LOCAL',
    demoModeEnabled,
  }
  await flushPromises()
  return { wrapper, ratesStore, configurationsStore }
}

function rateRow(wrapper: VueWrapper, currencyCode: string) {
  return wrapper
    .findAll('[data-testid="rate-row"]')
    .find((row) => row.find('[data-testid="currency-chip"]').text() === currencyCode)!
}

const STOCK_SYNC = 'Atualizar preços das ações brasileiras automaticamente'
const CRYPTO_SYNC = 'Atualizar preços das criptomoedas automaticamente'
const DOLLAR_SYNC = 'Atualizar cotação do dólar automaticamente'
const INFLATION_SYNC = 'Atualizar o índice de inflação (IPCA) automaticamente'
const WALLET_SNAPSHOT = 'Registrar o valor das carteiras ao fim do dia'

function switches(wrapper: VueWrapper) {
  return wrapper.findAll<HTMLInputElement>('input[type="checkbox"]')
}

function switchOf(wrapper: VueWrapper, label: string) {
  return wrapper
    .findAll('label')
    .find((candidate) => candidate.text() === label)!
    .get<HTMLInputElement>('input[type="checkbox"]')
}

function syncButton(wrapper: VueWrapper, subject: string) {
  return wrapper
    .findAll('[data-testid="settings-action"]')
    .find((action) => action.text().includes(subject))!
    .get('button')
}

describe('PriceCurrenciesView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('loads the rates and the configurations on mount', async () => {
    const { ratesStore, configurationsStore } = await mountView()

    expect(ratesStore.load).toHaveBeenCalledTimes(1)
    expect(configurationsStore.load).toHaveBeenCalledTimes(1)
  })

  it('lists every rate and marks the base currency instead of offering an input', async () => {
    const { wrapper } = await mountView()

    expect(wrapper.findAll('[data-testid="rate-row"]')).toHaveLength(3)
    expect(wrapper.find('[data-testid="base-currency-chip"]').text()).toContain('BRL')
    expect(rateRow(wrapper, 'BRL').find('[data-testid="rate-base"]').text()).toContain('Moeda base')
    expect(rateRow(wrapper, 'BRL').find('input').exists()).toBe(false)
    expect(rateRow(wrapper, 'USD').find('input').element.value).toBe('5,2')
    expect(rateRow(wrapper, 'EUR').find('input').element.value).toBe('6,1')
  })

  it('upserts an edited rate when the input loses focus', async () => {
    const { wrapper, ratesStore } = await mountView()

    const input = rateRow(wrapper, 'USD').find('input')
    await input.setValue('5,5')
    await input.trigger('blur')
    await flushPromises()

    expect(ratesStore.upsertRate).toHaveBeenCalledWith('USD', 5.5)
    expect(document.body.textContent).toContain('Taxa de conversão atualizada.')
  })

  it.each([['0'], ['-'], ['']])(
    'discards the draft rate "%s" without calling the store',
    async (draft) => {
      const { wrapper, ratesStore } = await mountView()

      const input = rateRow(wrapper, 'USD').find('input')
      await input.setValue(draft)
      await input.trigger('blur')
      await flushPromises()

      expect(ratesStore.upsertRate).not.toHaveBeenCalled()
      expect(document.body.textContent).not.toContain('Taxa de conversão atualizada.')
    },
  )

  it('does nothing when the input is blurred without being edited', async () => {
    const { wrapper, ratesStore } = await mountView()

    await rateRow(wrapper, 'EUR').find('input').trigger('blur')
    await flushPromises()

    expect(ratesStore.upsertRate).not.toHaveBeenCalled()
  })

  it('reflects each stored toggle value on its switch', async () => {
    const { wrapper } = await mountView({
      configurations: {
        stock_price_sync_enabled: 'true',
        crypto_price_sync_enabled: 'false',
        usd_price_sync_enabled: 'true',
        ipca_sync_enabled: 'true',
        wallet_snapshot_enabled: 'false',
      },
    })

    expect(switches(wrapper).map((toggle) => toggle.element.checked)).toEqual([
      true,
      false,
      true,
      true,
      false,
    ])
  })

  it('reflects a stored enabled wallet snapshot value on its switch', async () => {
    const { wrapper } = await mountView({ configurations: { wallet_snapshot_enabled: 'true' } })

    expect(switchOf(wrapper, WALLET_SNAPSHOT).element.checked).toBe(true)
  })

  it('lists every automatic routine, the wallet snapshot last, under "Rotinas automáticas"', async () => {
    const { wrapper } = await mountView()

    const routinesSection = wrapper
      .findAll('[data-testid="settings-section"]')
      .find((card) => card.find('[data-testid="settings-title"]').text() === 'Rotinas automáticas')!
    expect(routinesSection.findAll('.switch').map((toggle) => toggle.text())).toEqual([
      'Atualizar preços das ações brasileiras automaticamente',
      'Atualizar preços das criptomoedas automaticamente',
      'Atualizar cotação do dólar automaticamente',
      'Atualizar o índice de inflação (IPCA) automaticamente',
      'Registrar o valor das carteiras ao fim do dia',
    ])
  })

  it('writes the stock toggle through the configurations store', async () => {
    const { wrapper, configurationsStore } = await mountView()

    await switchOf(wrapper, STOCK_SYNC).setValue(true)
    await flushPromises()

    expect(configurationsStore.updateConfiguration).toHaveBeenCalledWith(
      'stock_price_sync_enabled',
      'true',
    )
    expect(document.body.textContent).toContain('Rotina automática ativada.')
  })

  it('writes the crypto toggle through the configurations store', async () => {
    const { wrapper, configurationsStore } = await mountView({
      configurations: { crypto_price_sync_enabled: 'true' },
    })

    await switchOf(wrapper, CRYPTO_SYNC).setValue(false)
    await flushPromises()

    expect(configurationsStore.updateConfiguration).toHaveBeenCalledWith(
      'crypto_price_sync_enabled',
      'false',
    )
    expect(document.body.textContent).toContain('Rotina automática desativada.')
  })

  it('writes the dollar toggle through the configurations store', async () => {
    const { wrapper, configurationsStore } = await mountView()

    await switchOf(wrapper, DOLLAR_SYNC).setValue(true)
    await flushPromises()

    expect(configurationsStore.updateConfiguration).toHaveBeenCalledWith(
      'usd_price_sync_enabled',
      'true',
    )
  })

  it('writes the inflation toggle through the configurations store', async () => {
    const { wrapper, configurationsStore } = await mountView()

    await switchOf(wrapper, INFLATION_SYNC).setValue(true)
    await flushPromises()

    expect(configurationsStore.updateConfiguration).toHaveBeenCalledWith(
      'ipca_sync_enabled',
      'true',
    )
  })

  it('turns the wallet snapshot on through the configurations store', async () => {
    const { wrapper, configurationsStore } = await mountView()

    await switchOf(wrapper, WALLET_SNAPSHOT).setValue(true)
    await flushPromises()

    expect(configurationsStore.updateConfiguration).toHaveBeenCalledWith(
      'wallet_snapshot_enabled',
      'true',
    )
    expect(document.body.textContent).toContain('Rotina automática ativada.')
  })

  it('turns the wallet snapshot off through the configurations store', async () => {
    const { wrapper, configurationsStore } = await mountView({
      configurations: { wallet_snapshot_enabled: 'true' },
    })

    await switchOf(wrapper, WALLET_SNAPSHOT).setValue(false)
    await flushPromises()

    expect(configurationsStore.updateConfiguration).toHaveBeenCalledWith(
      'wallet_snapshot_enabled',
      'false',
    )
    expect(document.body.textContent).toContain('Rotina automática desativada.')
  })

  it('forces a stock price sync and confirms with a toast', async () => {
    vi.mocked(stockPriceSyncApi.forceSync).mockResolvedValue(undefined)
    const { wrapper } = await mountView()

    await syncButton(wrapper, 'das ações').trigger('click')
    await flushPromises()

    expect(stockPriceSyncApi.forceSync).toHaveBeenCalledTimes(1)
    expect(cryptoPriceSyncApi.forceSync).not.toHaveBeenCalled()
    expect(document.body.textContent).toContain('Preços de ações atualizados.')
  })

  it('forces a crypto price sync and confirms with a toast', async () => {
    vi.mocked(cryptoPriceSyncApi.forceSync).mockResolvedValue(undefined)
    const { wrapper } = await mountView()

    await syncButton(wrapper, 'das criptomoedas').trigger('click')
    await flushPromises()

    expect(cryptoPriceSyncApi.forceSync).toHaveBeenCalledTimes(1)
    expect(stockPriceSyncApi.forceSync).not.toHaveBeenCalled()
    expect(document.body.textContent).toContain('Preços de criptomoedas atualizados.')
  })

  it('leaves the sync button usable again and shows no success toast when the sync fails', async () => {
    vi.mocked(stockPriceSyncApi.forceSync).mockRejectedValue(new Error('boom'))
    const { wrapper } = await mountView()

    await syncButton(wrapper, 'das ações').trigger('click')
    await flushPromises()

    expect(document.body.textContent).not.toContain('Preços de ações atualizados.')
    expect(syncButton(wrapper, 'das ações').classes()).not.toContain('is-loading')
  })

  it('shows no demo-mode notice and keeps every control enabled outside demo mode', async () => {
    const { wrapper } = await mountView()

    expect(wrapper.find('article').exists()).toBe(false)
    expect(switches(wrapper).every((toggle) => !toggle.element.disabled)).toBe(true)
    expect(wrapper.get<HTMLSelectElement>('select').element.disabled).toBe(false)
    expect(
      wrapper
        .findAll<HTMLButtonElement>('[data-testid="settings-action"] button')
        .every((button) => !button.element.disabled),
    ).toBe(true)
  })

  it('disables the toggles and the manual syncs in demo mode and explains why', async () => {
    const { wrapper } = await mountView({ demoModeEnabled: true })

    const notices = wrapper.findAll('article')
    expect(notices).toHaveLength(1)
    expect(notices[0].classes()).toContain('is-warning')
    expect(notices[0].text()).toContain('Indisponível no modo demonstração.')
    expect(notices[0].text()).toContain(
      'As rotinas automáticas e as ações administrativas não podem ser usadas.',
    )
    expect(switches(wrapper).every((toggle) => toggle.element.disabled)).toBe(true)
    expect(wrapper.get<HTMLSelectElement>('select').element.disabled).toBe(true)
    expect(
      wrapper
        .findAll<HTMLButtonElement>('[data-testid="settings-action"] button')
        .every((button) => button.element.disabled),
    ).toBe(true)
  })

  it('shows the loading overlay only while the rates store is loading', async () => {
    const { wrapper, ratesStore } = await mountView()

    expect(wrapper.find('.loading-overlay').exists()).toBe(false)

    ratesStore.loading = true
    await flushPromises()
    expect(wrapper.findAll('.loading-overlay')).toHaveLength(1)

    ratesStore.loading = false
    await flushPromises()
    expect(wrapper.find('.loading-overlay').exists()).toBe(false)
  })

  it('shows the loading overlay only while the configurations store is loading', async () => {
    const { wrapper, configurationsStore } = await mountView()

    expect(wrapper.find('.loading-overlay').exists()).toBe(false)

    configurationsStore.loading = true
    await flushPromises()
    expect(wrapper.findAll('.loading-overlay')).toHaveLength(1)

    configurationsStore.loading = false
    await flushPromises()
    expect(wrapper.find('.loading-overlay').exists()).toBe(false)
  })
})

describe('PriceCurrenciesView rate load failure', () => {
  it('shows the error in place of the content and retries', async () => {
    const { wrapper, ratesStore } = await mountView()
    ratesStore.error = new Error('500')
    await flushPromises()

    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(true)

    vi.mocked(ratesStore.load).mockClear()
    await wrapper.get('[data-testid="load-error"] button').trigger('click')

    expect(ratesStore.load).toHaveBeenCalledOnce()
  })
})

describe('PriceCurrenciesView configuration load failure', () => {
  it('shows the error in place of the content and retries', async () => {
    const { wrapper, configurationsStore } = await mountView()
    configurationsStore.error = new Error('500')
    await flushPromises()

    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(true)
    expect(wrapper.text()).not.toContain('Atualizar cotação do dólar automaticamente')

    vi.mocked(configurationsStore.load).mockClear()
    await wrapper.get('[data-testid="load-error"] button').trigger('click')

    expect(configurationsStore.load).toHaveBeenCalledOnce()
  })
})

describe('PriceCurrenciesView failed save', () => {
  it('puts a toggle that could not be saved back to the saved position', async () => {
    const { wrapper, configurationsStore } = await mountView()
    vi.mocked(configurationsStore.updateConfiguration).mockRejectedValue(new Error('500'))
    const toggle = () => switchOf(wrapper, STOCK_SYNC)

    await toggle().setValue(true)
    await flushPromises()

    expect(toggle().element.checked).toBe(false)
  })
})
