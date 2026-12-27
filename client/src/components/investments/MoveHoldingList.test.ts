import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import MoveHoldingList from './MoveHoldingList.vue'
import type { MoveQuantity } from '@/composables/useMoveHoldingsForm'
import type { HoldingRow } from '@/types'
import { holdingRow } from '@/test/holdingRowFixture'

function holdingOf(overrides: Partial<HoldingRow>): HoldingRow {
  return holdingRow({
    id: 'holding-petr4',
    walletId: 'wallet-origin',
    walletName: 'Origem',
    quantity: 30,
    costBasis: 900,
    currentPrice: 35,
    currentValue: 1050,
    gain: 150,
    gainPct: 16.67,
    ...overrides,
  })
}

const petrobras = holdingOf({})
const fund = holdingOf({
  id: 'holding-fund',
  kind: 'FUNDS',
  ticker: null,
  name: 'Tesouro Selic',
  quantity: null,
  costBasis: 1000,
})

function mountList(
  props: {
    holdings?: HoldingRow[]
    loading?: boolean
    selected?: Record<string, boolean>
    quantities?: Record<string, MoveQuantity>
    moveAll?: boolean
  } = {},
) {
  return mount(MoveHoldingList, {
    props: {
      holdings: [petrobras, fund],
      loading: false,
      selected: {},
      quantities: {},
      moveAll: false,
      ...props,
    },
  })
}

function moveItem(wrapper: ReturnType<typeof mountList>, name: string) {
  const item = wrapper
    .findAll('[data-testid="move-item"]')
    .find((candidate) => candidate.get('[data-testid="move-item-name"]').text() === name)
  if (!item) {
    throw new Error(`No movable holding reads "${name}"`)
  }
  return item
}

function selectedItems(wrapper: ReturnType<typeof mountList>) {
  return wrapper
    .findAll('[data-testid="move-item"]')
    .filter((item) => item.classes().includes('is-selected'))
}

describe('MoveHoldingList', () => {
  it('lists each holding with its available quantity or cost basis', () => {
    const wrapper = mountList()

    expect(wrapper.findAll('[data-testid="move-item"]')).toHaveLength(2)
    expect(moveItem(wrapper, 'PETR4').text()).toContain('PETR4')
    expect(moveItem(wrapper, 'PETR4').text()).toContain('Disponível: 30')
    expect(moveItem(wrapper, 'Tesouro Selic').text()).toContain('Tesouro Selic')
    expect(moveItem(wrapper, 'Tesouro Selic').text()).toContain('R$')
  })

  it('explains an empty wallet once loading is over', () => {
    expect(mountList({ holdings: [] }).text()).toContain(
      'Nenhum investimento ativo nesta carteira.',
    )
    expect(mountList({ holdings: [], loading: true }).text()).not.toContain(
      'Nenhum investimento ativo nesta carteira.',
    )
  })

  it('emits select when a holding is checked', async () => {
    const wrapper = mountList()

    await moveItem(wrapper, 'PETR4').get('input[type="checkbox"]').setValue(true)

    expect(wrapper.emitted('select')).toEqual([['holding-petr4', true]])
  })

  it('shows a quantity input only for a selected stock and emits typed quantities', async () => {
    const wrapper = mountList({ selected: { 'holding-petr4': true, 'holding-fund': true } })

    expect(wrapper.findAll('input[data-testid="move-quantity"]')).toHaveLength(1)
    const quantityInput = wrapper.get('input[data-testid="move-quantity"]')
    expect(quantityInput.attributes('aria-label')).toBe('Quantidade de PETR4')
    expect(moveItem(wrapper, 'PETR4').classes()).toContain('is-selected')

    await quantityInput.setValue('12')

    expect(wrapper.emitted('update-quantity')?.slice(-1)[0]).toEqual(['holding-petr4', 12])
  })

  it('warns when the typed quantity exceeds the position', () => {
    const wrapper = mountList({
      selected: { 'holding-petr4': true },
      quantities: { 'holding-petr4': 31 },
    })

    expect(wrapper.text()).toContain('Maior que o disponível')
  })

  it('selects and locks every holding with "Mover tudo", hiding the quantity inputs', () => {
    const wrapper = mountList({ moveAll: true, selected: { 'holding-petr4': true } })

    expect(selectedItems(wrapper)).toHaveLength(2)
    expect(wrapper.find('[data-testid="move-quantity"]').exists()).toBe(false)
    const checkboxes = wrapper.findAll('[data-testid="move-item"] input[type="checkbox"]')
    expect(checkboxes.every((checkbox) => checkbox.attributes('disabled') !== undefined)).toBe(true)
  })

  it('toggles "Mover tudo" through v-model and disables it on an empty list', async () => {
    const wrapper = mountList()

    await wrapper.find('[data-testid="move-all"] input').setValue(true)
    expect(wrapper.emitted('update:moveAll')).toEqual([[true]])

    const emptyWrapper = mountList({ holdings: [] })
    expect(emptyWrapper.find('[data-testid="move-all"] input').attributes('disabled')).toBeDefined()
  })

  it('puts the maturity date before the amount of a dated fund', () => {
    const dated = { ...fund, maturityDate: '2027-01-15', daysToMaturity: 25 }
    const wrapper = mountList({ holdings: [dated] })

    expect(wrapper.get('[data-testid="move-item-detail"]').text()).toMatch(
      /^Vence em 15\/01\/2027 · R\$\s1\.000,00$/,
    )
  })

  it('names each checkbox after its holding', () => {
    const names = mountList()
      .findAll('[data-testid="move-item"] .b-checkbox')
      .map((checkbox) => checkbox.text())

    expect(names).toEqual(['PETR4', 'Tesouro Selic'])
  })
})
