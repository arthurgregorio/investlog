import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import HoldingLedgerTable from './HoldingLedgerTable.vue'
import { useCurrencyStore } from '@/stores/currency'
import { stubIntersectionObserver } from '@/test/intersectionObserver'
import type { LedgerRow } from '@/utils/holdingLedger'
import type { HoldingRow } from '@/types'
import { holdingRow } from '@/test/holdingRowFixture'

const row = holdingRow({
  name: 'Apple',
  ticker: 'AAPL',
  typeLabel: 'Ação',
  walletName: 'Carteira EUA',
  walletCurrency: 'USD',
  costBasis: 1500,
  currentPrice: 200,
  currentValue: 2000,
  gain: 500,
  gainPct: 33.33,
})

const purchase: LedgerRow = {
  type: 'PURCHASE',
  id: 'lot-1',
  date: '2026-01-12',
  quantity: 10,
  unitPrice: 150,
  costs: null,
  amount: 1500,
  profit: null,
  incomeType: null,
  grossAmount: null,
  tax: null,
}

const withdrawal: LedgerRow = {
  type: 'WITHDRAWAL',
  id: 'w-1',
  date: '2026-05-10',
  quantity: -4,
  unitPrice: 200,
  costs: 5,
  amount: 795,
  profit: 195,
  incomeType: null,
  grossAmount: null,
  tax: null,
}

const losingWithdrawal: LedgerRow = { ...withdrawal, id: 'w-2', profit: -40 }

const reinvestment: LedgerRow = { ...withdrawal, type: 'REINVESTMENT', id: 'r-1' }

const fundContribution: LedgerRow = {
  ...purchase,
  id: 'c-1',
  quantity: null,
  unitPrice: null,
}

const payment: LedgerRow = {
  type: 'INCOME',
  id: 'i-1',
  date: '2026-12-14',
  quantity: null,
  unitPrice: null,
  costs: null,
  amount: 33,
  profit: null,
  incomeType: 'DISTRIBUTION',
  grossAmount: 33,
  tax: 0,
}

interface ListProps {
  entries: LedgerRow[]
  count: number
  hasMore: boolean
  loadingPage: boolean
  pageFailed: boolean
  isFund: boolean
  isAdmin: boolean
  row: HoldingRow
}

function mountList(props: Partial<ListProps> = {}, attachTo?: HTMLElement) {
  const pinia = createTestingPinia()
  const currencyStore = useCurrencyStore()
  currencyStore.displayCurrency = 'BRL'
  vi.mocked(currencyStore.convert).mockImplementation((amount) => amount * 5)
  return mount(HoldingLedgerTable, {
    props: {
      entries: [purchase, withdrawal],
      count: props.entries?.length ?? 2,
      hasMore: false,
      loadingPage: false,
      pageFailed: false,
      isFund: false,
      isAdmin: true,
      row,
      ...props,
    },
    global: { plugins: [pinia] },
    attachTo,
  })
}

function items(wrapper: ReturnType<typeof mountList>) {
  return wrapper.findAll('[data-testid="ledger-item"]')
}

function onlyItem(wrapper: ReturnType<typeof mountList>) {
  return wrapper.get('[data-testid="ledger-item"]')
}

function itemTagged(wrapper: ReturnType<typeof mountList>, tag: string) {
  const matches = items(wrapper).filter(
    (candidate) => candidate.get('[data-testid="ledger-tag"]').text() === tag,
  )
  if (matches.length !== 1) {
    throw new Error(`Expected one "${tag}" movement, found ${matches.length}`)
  }
  return matches[0]!
}

describe('HoldingLedgerTable', () => {
  it('lists a payment with its type and tax, and lets any user edit or remove it', async () => {
    const taxed: LedgerRow = { ...payment, incomeType: 'INTEREST_ON_EQUITY', tax: 4 }
    const wrapper = mountList({ entries: [taxed], isAdmin: false })
    const item = onlyItem(wrapper)

    expect(item.get('[data-testid="ledger-tag"]').classes()).toContain('lt-income')
    expect(item.get('[data-testid="ledger-detail"]').text()).toBe('JCP')
    expect(item.get('[data-testid="ledger-tax"]').text()).toBe('imposto R$ 20,00')
    expect(item.get('[data-testid="ledger-amount"]').text()).toBe('R$ 165,00')
    await item.get('[aria-label="Editar provento de 14/12/2026"]').trigger('click')
    await item.get('[aria-label="Remover provento de 14/12/2026"]').trigger('click')

    expect(wrapper.emitted('edit-income')).toEqual([[taxed]])
    expect(wrapper.emitted('delete-income')).toEqual([['i-1']])
    expect(wrapper.emitted('edit-purchase')).toBeUndefined()
    expect(wrapper.emitted('delete-withdrawal')).toBeUndefined()
  })

  it('leaves the tax line out of an untaxed payment', () => {
    const item = onlyItem(mountList({ entries: [payment] }))

    expect(item.find('[data-testid="ledger-tax"]').exists()).toBe(false)
  })

  it('heads the movements with their count', () => {
    const wrapper = mountList()

    expect(wrapper.get('[data-testid="ledger-title"]').text()).toBe('Movimentações')
    expect(wrapper.get('[data-testid="ledger-count"]').text()).toBe('2')
  })

  it('lists a purchase with its signed quantity and unit price in the display currency', () => {
    const purchaseItem = itemTagged(mountList(), 'Compra')

    expect(purchaseItem.get('[data-testid="ledger-tag"]').text()).toBe('Compra')
    expect(purchaseItem.get('[data-testid="ledger-date"]').text()).toBe('12/01/2026')
    expect(purchaseItem.get('[data-testid="ledger-detail"]').text()).toBe('+10 × R$ 750,00')
    expect(purchaseItem.get('[data-testid="ledger-amount"]').text()).toBe('R$ 7.500,00')
    expect(purchaseItem.find('[data-testid="ledger-costs"]').exists()).toBe(false)
    expect(purchaseItem.find('[data-testid="ledger-result"]').exists()).toBe(false)
  })

  it('lists a sale with its costs and a signed result without a label', () => {
    const saleItem = itemTagged(mountList(), 'Venda')

    expect(saleItem.get('[data-testid="ledger-tag"]').text()).toBe('Venda')
    expect(saleItem.get('[data-testid="ledger-detail"]').text()).toBe('−4 × R$ 1.000,00')
    expect(saleItem.get('[data-testid="ledger-costs"]').text()).toBe('taxas + impostos R$ 25,00')
    expect(saleItem.get('[data-testid="ledger-amount"]').text()).toBe('R$ 3.975,00')
    const result = saleItem.get('[data-testid="ledger-result"]')
    expect(result.text()).toBe('+R$ 975,00')
    expect(result.classes()).toContain('gl-up')
    expect(saleItem.text()).not.toContain('Resultado')
  })

  it('colours a losing sale as a loss', () => {
    const result = onlyItem(mountList({ entries: [losingWithdrawal] })).get(
      '[data-testid="ledger-result"]',
    )

    expect(result.text()).toBe('−R$ 200,00')
    expect(result.classes()).toContain('gl-down')
  })

  it('words a fund movement as Aporte and Resgate and describes it by its amount', () => {
    const wrapper = mountList({
      isFund: true,
      entries: [fundContribution, { ...withdrawal, quantity: null, unitPrice: null }],
    })

    expect(items(wrapper).map((item) => item.get('[data-testid="ledger-tag"]').text())).toEqual([
      'Aporte',
      'Resgate',
    ])
    expect(items(wrapper).map((item) => item.get('[data-testid="ledger-detail"]').text())).toEqual([
      'Valor aportado',
      'Valor resgatado',
    ])
  })

  it('tags a reinvestment, describes an amount-only one and offers no edit for it', () => {
    const wrapper = mountList({
      entries: [{ ...reinvestment, quantity: null, unitPrice: null }],
    })

    const reinvestmentItem = onlyItem(wrapper)
    expect(reinvestmentItem.get('[data-testid="ledger-tag"]').text()).toBe('Reinvestimento')
    expect(reinvestmentItem.get('[data-testid="ledger-tag"]').classes()).toContain(
      'lt-reinvestment',
    )
    expect(reinvestmentItem.get('[data-testid="ledger-detail"]').text()).toBe('Valor reinvestido')
    expect(reinvestmentItem.find('[data-testid="ledger-edit"]').exists()).toBe(false)
  })

  it('shows a quantity without a unit price on its own', () => {
    const wrapper = mountList({ entries: [{ ...withdrawal, unitPrice: null }] })

    expect(onlyItem(wrapper).get('[data-testid="ledger-detail"]').text()).toBe('−4')
  })

  it('emits delete-purchase and delete-withdrawal from the delete buttons', async () => {
    const wrapper = mountList()

    await itemTagged(wrapper, 'Compra').get('[data-testid="ledger-delete"]').trigger('click')
    await itemTagged(wrapper, 'Venda').get('[data-testid="ledger-delete"]').trigger('click')

    expect(wrapper.emitted('delete-purchase')).toEqual([['lot-1']])
    expect(wrapper.emitted('delete-withdrawal')).toEqual([['w-1']])
  })

  it('labels each delete button with the movement it removes', () => {
    const wrapper = mountList()

    expect(
      itemTagged(wrapper, 'Venda').get('[data-testid="ledger-delete"]').attributes('aria-label'),
    ).toBe('Remover venda de 10/05/2026')
  })

  it('offers no delete button for a reinvestment or to a non-admin', () => {
    expect(
      mountList({ entries: [reinvestment] })
        .find('[data-testid="ledger-delete"]')
        .exists(),
    ).toBe(false)
    expect(mountList({ isAdmin: false }).find('[data-testid="ledger-delete"]').exists()).toBe(false)
  })

  it('offers an edit button on purchases only and emits the purchase', async () => {
    const wrapper = mountList({ entries: [purchase, withdrawal, reinvestment] })

    const editButton = itemTagged(wrapper, 'Compra').get('[data-testid="ledger-edit"]')
    expect(editButton.attributes('aria-label')).toBe('Editar compra de 12/01/2026')
    expect(itemTagged(wrapper, 'Venda').find('[data-testid="ledger-edit"]').exists()).toBe(false)
    expect(itemTagged(wrapper, 'Reinvestimento').find('[data-testid="ledger-edit"]').exists()).toBe(
      false,
    )

    await editButton.trigger('click')

    expect(wrapper.emitted('edit-purchase')).toEqual([[purchase]])
  })

  it('offers the edit button to a non-admin and words it as a contribution for a fund', () => {
    const wrapper = mountList({ isAdmin: false, isFund: true, entries: [fundContribution] })

    expect(onlyItem(wrapper).get('[data-testid="ledger-edit"]').attributes('aria-label')).toBe(
      'Editar aporte de 12/01/2026',
    )
    expect(wrapper.find('[data-testid="ledger-delete"]').exists()).toBe(false)
  })

  it('shows every date as plain text, with no inline date editor', () => {
    const wrapper = mountList()

    expect(items(wrapper).map((item) => item.get('[data-testid="ledger-date"]').text())).toEqual([
      '12/01/2026',
      '10/05/2026',
    ])
    expect(wrapper.find('[data-testid="ledger-date"] button').exists()).toBe(false)
    expect(wrapper.find('.datepicker').exists()).toBe(false)
  })

  it('lists a payment with its label, type and net amount, and no costs or result', () => {
    const item = onlyItem(mountList({ entries: [payment] }))

    expect(item.get('[data-testid="ledger-tag"]').text()).toBe('Provento')
    expect(item.get('[data-testid="ledger-detail"]').text()).toBe('Rendimento')
    expect(item.get('[data-testid="ledger-amount"]').text()).toBe('R$ 165,00')
    expect(item.find('[data-testid="ledger-costs"]').exists()).toBe(false)
    expect(item.find('[data-testid="ledger-result"]').exists()).toBe(false)
  })

  describe('the line below the list', () => {
    let observer: ReturnType<typeof stubIntersectionObserver>

    beforeEach(() => {
      observer = stubIntersectionObserver()
    })

    afterEach(() => {
      vi.unstubAllGlobals()
    })

    function line(wrapper: ReturnType<typeof mountList>) {
      return wrapper.find('[data-testid="ledger-more"]')
    }

    it('heads the list with the count of the holding, not of the loaded entries', () => {
      const wrapper = mountList({ count: 23, hasMore: true })

      expect(wrapper.get('[data-testid="ledger-count"]').text()).toBe('23')
    })

    it('is absent while the whole history fits in one page', () => {
      expect(line(mountList({ count: 10 })).exists()).toBe(false)
    })

    it('says everything was loaded once the last of several pages is in', () => {
      expect(line(mountList({ count: 11 })).text()).toBe('Todas as movimentações foram carregadas')
    })

    it('offers to load more while there is a next page', async () => {
      const wrapper = mountList({ count: 23, hasMore: true })

      await line(wrapper).get('button').trigger('click')

      expect(line(wrapper).get('button').text()).toBe('Carregar mais')
      expect(wrapper.emitted('load-more')).toHaveLength(1)
    })

    it('shows a spinner while a page is loading', () => {
      const wrapper = mountList({ count: 23, hasMore: true, loadingPage: true })

      expect(line(wrapper).text()).toBe('Carregando mais movimentações…')
      expect(line(wrapper).find('.mdi-loading.mdi-spin').exists()).toBe(true)
      expect(line(wrapper).find('button').exists()).toBe(false)
    })

    it('reports a failed page and retries only on request', async () => {
      const wrapper = mountList({ count: 23, hasMore: true, pageFailed: true })

      expect(line(wrapper).text()).toContain('Não foi possível carregar mais movimentações.')
      expect(observer.active()).toHaveLength(0)
      await line(wrapper).get('button').trigger('click')

      expect(line(wrapper).get('button').text()).toBe('Tentar de novo')
      expect(wrapper.emitted('load-more')).toHaveLength(1)
    })

    async function mountPaged(attachTo?: HTMLElement) {
      const wrapper = mountList({ count: 23, hasMore: true }, attachTo)
      await flushPromises()
      return wrapper
    }

    it('asks for the next page when the line comes into view', async () => {
      const wrapper = await mountPaged()

      observer.active()[0].intersect(false)
      expect(wrapper.emitted('load-more')).toBeUndefined()
      observer.scrollIntoView()

      expect(wrapper.emitted('load-more')).toHaveLength(1)
      expect(observer.active()[0].target).toBe(line(wrapper).element)
    })

    it('watches again after a page arrives, so a line still in view loads the next one', async () => {
      const wrapper = await mountPaged()
      const [first] = observer.active()

      await wrapper.setProps({ loadingPage: true })
      expect(observer.active()).toHaveLength(0)
      await wrapper.setProps({ loadingPage: false, entries: [purchase, withdrawal, reinvestment] })

      expect(observer.active()).toHaveLength(1)
      expect(observer.active()[0]).not.toBe(first)
    })

    it('scrolls inside the drawer and stops watching when it goes away', async () => {
      const host = document.createElement('div')
      host.className = 'sidebar-content'
      host.appendChild(document.createElement('div'))
      document.body.appendChild(host)

      const wrapper = await mountPaged(host.firstElementChild as HTMLElement)

      expect(observer.active()[0].root).toBe(host)
      wrapper.unmount()
      expect(observer.active()).toHaveLength(0)
    })

    it('keeps the focus on the line while loading and returns it to the button', async () => {
      const wrapper = await mountPaged(document.body)
      line(wrapper).get('button').element.focus()

      await wrapper.setProps({ loadingPage: true })
      await flushPromises()
      expect(document.activeElement).toBe(line(wrapper).element)
      await wrapper.setProps({ loadingPage: false })
      await flushPromises()

      expect(document.activeElement).toBe(line(wrapper).get('button').element)
      wrapper.unmount()
    })

    it('leaves the focus alone when it was elsewhere', async () => {
      const wrapper = await mountPaged(document.body)

      await wrapper.setProps({ loadingPage: true })
      await flushPromises()

      expect(document.activeElement).toBe(document.body)
      wrapper.unmount()
    })
  })
})
