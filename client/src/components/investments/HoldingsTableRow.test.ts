import { describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import HoldingsTableRow from './HoldingsTableRow.vue'
import { fmt } from '@/composables/useFormat'
import { useCurrencyStore } from '@/stores/currency'
import type { HoldingRow } from '@/types'
import { holdingRow } from '@/test/holdingRowFixture'

const stockRow = holdingRow({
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

const fundRow: HoldingRow = {
  ...stockRow,
  id: 'holding-2',
  kind: 'FUNDS',
  name: 'Tesouro IPCA+',
  ticker: null,
  typeLabel: null,
  walletCurrency: 'BRL',
  quantity: null,
  currentPrice: null,
  currentValue: 3300,
}

interface RowProps {
  row: HoldingRow
  current: boolean
  showWalletColumn: boolean
  convertToDisplayCurrency: boolean
  phone?: boolean
  spanActions?: boolean
}

function mountRow(props: Partial<RowProps> = {}) {
  const pinia = createTestingPinia()
  const currencyStore = useCurrencyStore()
  currencyStore.displayCurrency = 'BRL'
  vi.mocked(currencyStore.convert).mockImplementation((amount) => amount * 5)
  const rowProps: RowProps = {
    row: stockRow,
    current: false,
    showWalletColumn: false,
    convertToDisplayCurrency: false,
    ...props,
  }
  return mount(
    {
      components: { HoldingsTableRow },
      setup: () => ({ rowProps }),
      template: '<table><tbody><HoldingsTableRow v-bind="rowProps" /></tbody></table>',
    },
    { global: { plugins: [pinia] } },
  )
}

function cellText(wrapper: ReturnType<typeof mountRow>, column: string) {
  return wrapper.get(`[data-testid="row-cell-${column}"]`).text()
}

function rowEmitted(wrapper: ReturnType<typeof mountRow>, event: string) {
  return wrapper.findComponent(HoldingsTableRow).emitted(event)
}

describe('HoldingsTableRow', () => {
  it('dates the value of a fund, and nothing on a stock', () => {
    const fund = mountRow({
      row: { ...fundRow, valueUpdatedOn: '2026-11-10', daysSinceValueUpdate: 45 },
    })

    const note = fund.get('[data-testid="row-value-date"]')
    expect(note.text()).toBe('10/11/2026')
    expect(note.classes()).toContain('has-text-warning-on-scheme')
    expect(fund.text()).toContain('Valor atualizado pela última vez em 10/11/2026, há 45 dias')
    expect(mountRow().find('[data-testid="row-value-date"]').exists()).toBe(false)
  })

  it('shows the ticker as the drawer button, the holding name and the type tag', () => {
    const wrapper = mountRow()

    const opener = wrapper.get('button[data-testid="open-holding"]')
    expect(opener.text()).toBe('AAPL')
    expect(opener.attributes('aria-haspopup')).toBe('dialog')
    expect(opener.attributes('data-open-holding')).toBe('holding-1')
    expect(wrapper.get('[data-testid="holding-subtitle"]').text()).toBe('Apple')
    expect(wrapper.get('[data-testid="type-tag"]').text()).toBe('Ação')
    expect(wrapper.get('[data-testid="ticker-badge"]').text()).toBe('AAPL')
  })

  it('shows quantity, average price, current price, value and result in the wallet currency', () => {
    const wrapper = mountRow()

    expect(wrapper.findAll('[data-testid^="row-cell-"]')).toHaveLength(5)
    expect(cellText(wrapper, 'quantity')).toBe('10')
    expect(cellText(wrapper, 'average-price')).toBe(fmt.money(150, 'USD'))
    expect(cellText(wrapper, 'current-price')).toBe(fmt.money(200, 'USD'))
    expect(cellText(wrapper, 'value')).toBe(fmt.money(2000, 'USD'))
    expect(cellText(wrapper, 'gain')).toContain(fmt.moneySigned(500, 'USD'))
    expect(wrapper.text()).not.toContain('PM ')
  })

  it('converts every figure into the display currency when asked to', () => {
    const wrapper = mountRow({ convertToDisplayCurrency: true })

    expect(cellText(wrapper, 'average-price')).toBe(fmt.money(750, 'BRL'))
    expect(cellText(wrapper, 'current-price')).toBe(fmt.money(1000, 'BRL'))
    expect(cellText(wrapper, 'value')).toBe(fmt.money(10000, 'BRL'))
    expect(cellText(wrapper, 'gain')).toContain(fmt.moneySigned(2500, 'BRL'))
  })

  it('shows a fund by name with dashes for quantity, average price and current price', () => {
    const wrapper = mountRow({ row: fundRow })

    expect(wrapper.get('button[data-testid="open-holding"]').text()).toBe('Tesouro IPCA+')
    expect(wrapper.get('[data-testid="holding-subtitle"]').text()).toBe('Fundo de investimento')
    expect(wrapper.get('[data-testid="type-tag"]').text()).toBe('Fundo')
    expect(cellText(wrapper, 'quantity')).toBe('—')
    expect(cellText(wrapper, 'average-price')).toBe('—')
    expect(cellText(wrapper, 'current-price')).toBe('—')
    expect(cellText(wrapper, 'value')).toBe(fmt.money(3300, 'BRL'))
  })

  it('labels a typed crypto by its type and an untyped crypto or stock by their kind', () => {
    expect(
      mountRow({ row: { ...stockRow, kind: 'CRYPTO', typeLabel: 'Moeda' } })
        .get('[data-testid="type-tag"]')
        .text(),
    ).toBe('Moeda')
    expect(
      mountRow({ row: { ...stockRow, kind: 'CRYPTO', typeLabel: null } })
        .get('[data-testid="type-tag"]')
        .text(),
    ).toBe('Cripto')
    expect(
      mountRow({ row: { ...stockRow, typeLabel: null } })
        .get('[data-testid="type-tag"]')
        .text(),
    ).toBe('Ação')
  })

  it('shows dashes for a holding without a price, a current value or a gain', () => {
    const wrapper = mountRow({
      row: { ...stockRow, currentPrice: null, currentValue: null, gain: null, gainPct: null },
    })

    expect(cellText(wrapper, 'current-price')).toBe('—')
    expect(cellText(wrapper, 'value')).toBe('—')
    expect(cellText(wrapper, 'gain')).toBe('—')
  })

  it('shows a dash for the average price when the quantity is zero', () => {
    const wrapper = mountRow({ row: { ...stockRow, quantity: 0 } })

    expect(cellText(wrapper, 'average-price')).toBe('—')
  })

  it('swaps the ticker square for the frozen badge and marks the row frozen', () => {
    const wrapper = mountRow({ row: { ...stockRow, frozen: true } })

    const row = wrapper.get('[data-testid="holding-row"]')
    expect(row.classes()).toContain('is-frozen')
    expect(row.find('[data-testid="ticker-badge"]').exists()).toBe(false)
    expect(row.get('[data-testid="frozen-tag"]').classes()).toContain('ticker-badge')
  })

  it('adds the wallet reference above the type tag only when asked to', () => {
    expect(mountRow().find('[data-testid="wallet-ref"]').exists()).toBe(false)

    const wrapper = mountRow({ showWalletColumn: true })
    expect(wrapper.get('[data-testid="wallet-ref"]').text()).toBe('Carteira EUA')
    expect(wrapper.findAll('td')).toHaveLength(8)
  })

  it('highlights the row whose drawer is open', () => {
    expect(mountRow().get('tr').classes()).not.toContain('is-current')
    expect(mountRow({ current: true }).get('tr').classes()).toContain('is-current')
  })

  it('asks to open the drawer from a row click and from the ticker button', async () => {
    const wrapper = mountRow()

    await wrapper.get('tr').trigger('click')
    await wrapper.get('button[data-testid="open-holding"]').trigger('click')

    expect(rowEmitted(wrapper, 'open')).toHaveLength(2)
  })

  it('offers a labelled buy and price button that do not open the drawer', async () => {
    const wrapper = mountRow()

    const addButton = wrapper.get('[data-testid="row-add-position"]')
    const priceButton = wrapper.get('[data-testid="row-update-price"]')
    expect(addButton.attributes('aria-label')).toBe('Registrar nova compra — AAPL')
    expect(priceButton.attributes('aria-label')).toBe('Atualizar preço — AAPL')

    await addButton.trigger('click')
    await priceButton.trigger('click')

    expect(rowEmitted(wrapper, 'add-position')).toHaveLength(1)
    expect(rowEmitted(wrapper, 'update-price')).toHaveLength(1)
    expect(rowEmitted(wrapper, 'open')).toBeUndefined()
  })

  it('words the row buttons for a fund', () => {
    const wrapper = mountRow({ row: fundRow })

    expect(wrapper.get('[data-testid="row-add-position"]').attributes('aria-label')).toBe(
      'Registrar novo aporte — Tesouro IPCA+',
    )
    expect(wrapper.get('[data-testid="row-update-price"]').attributes('aria-label')).toBe(
      'Atualizar valor atual — Tesouro IPCA+',
    )
  })

  it('disables the buy button on a frozen holding', () => {
    const wrapper = mountRow({ row: { ...stockRow, frozen: true } })

    expect(wrapper.get('[data-testid="row-add-position"]').attributes('disabled')).toBeDefined()
    expect(wrapper.get('[data-testid="row-update-price"]').attributes('disabled')).toBeUndefined()
  })
})

describe('HoldingsTableRow on a phone', () => {
  it('lists the holding in two cells with its value and result', () => {
    const wrapper = mountRow({ phone: true, showWalletColumn: true })

    expect(wrapper.findAll('td')).toHaveLength(2)
    expect(wrapper.get('[data-testid="phone-quantity"]').text()).toBe(
      `10 × ${fmt.money(200, 'USD')}`,
    )
    expect(wrapper.get('[data-testid="phone-kind"] [data-testid="wallet-ref"]').text()).toBe(
      'Carteira EUA',
    )
    expect(wrapper.get('[data-testid="phone-kind"] [data-testid="type-tag"]').text()).toBe('Ação')
    expect(wrapper.get('[data-testid="phone-figures"]').text()).toContain(fmt.money(2000, 'USD'))
    const gain = wrapper.get('[data-testid="phone-figures"] [data-testid="gain"]')
    expect(gain.classes()).toContain('gl-stacked')
    expect(gain.text()).toContain(fmt.moneySigned(500, 'USD'))
    expect(wrapper.find('[data-testid="row-add-position"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="row-update-price"]').exists()).toBe(false)
  })

  it('leaves out the quantity line and the wallet where they do not apply', () => {
    const wrapper = mountRow({ phone: true, row: fundRow })

    expect(wrapper.find('[data-testid="phone-quantity"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="wallet-ref"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="phone-figures"]').attributes('colspan')).toBeUndefined()
  })

  it('spans the action column of the cash row and shows a dash without a value', () => {
    const wrapper = mountRow({
      phone: true,
      spanActions: true,
      row: { ...stockRow, currentPrice: null, currentValue: null, gain: null },
    })

    expect(wrapper.get('[data-testid="phone-figures"]').attributes('colspan')).toBe('2')
    expect(wrapper.get('[data-testid="phone-figures"]').text()).toBe('——')
  })

  it('dates the value of a fund under it, and warns once it is over 30 days old', () => {
    const dated = { ...fundRow, valueUpdatedOn: '2026-11-01', daysSinceValueUpdate: 31 }
    const wrapper = mountRow({ phone: true, row: dated })

    const note = wrapper.get('[data-testid="phone-figures"] [data-testid="row-value-date"]')
    expect(note.text()).toBe(fmt.date('2026-11-01'))
    expect(note.classes()).toContain('has-text-warning-on-scheme')
    expect(mountRow({ phone: true }).find('[data-testid="row-value-date"]').exists()).toBe(false)
  })

  it('opens the drawer from anywhere on the row', async () => {
    const wrapper = mountRow({ phone: true })

    await wrapper.get('tr').trigger('click')
    await wrapper.get('button[data-testid="open-holding"]').trigger('click')

    expect(rowEmitted(wrapper, 'open')).toHaveLength(2)
  })
})
