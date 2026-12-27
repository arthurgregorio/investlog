import { afterEach, describe, expect, it, vi } from 'vitest'
import { nextTick } from 'vue'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import HoldingsTable from './HoldingsTable.vue'
import { holdingsApi } from '@/api/holdings'
import type { HoldingRow } from '@/types'
import { setPhoneViewport } from '@/test/viewport'
import { pagedResponse } from '@/test/pagedResponseFixture'
import { holdingRow } from '@/test/holdingRowFixture'

vi.mock('@/api/holdings')

function pageOf(...content: HoldingRow[]) {
  return pagedResponse(content, { size: 2000 })
}

const HoldingDrawerStub = {
  name: 'HoldingDrawer',
  props: {
    row: { type: Object, required: true },
    convertToDisplayCurrency: { type: Boolean, required: true },
  },
  emits: ['close', 'deleted', 'relocated'],
  template: '<div data-testid="drawer">{{ row.id }}</div>',
}

const positionModalProps = {
  holdingId: { type: String, required: true },
  walletId: { type: String, required: true },
  kind: { type: String, required: true },
  walletCurrency: { type: String, required: true },
}

const AddPositionModalStub = {
  name: 'AddPositionModal',
  props: positionModalProps,
  emits: ['added', 'close'],
  template: '<div data-testid="add-position-modal">{{ holdingId }}</div>',
}

const UpdatePriceModalStub = {
  name: 'UpdatePriceModal',
  props: { ...positionModalProps, initialValue: { type: Number, default: null } },
  emits: ['updated', 'close'],
  template: '<div data-testid="update-price-modal">{{ holdingId }}:{{ initialValue }}</div>',
}

const firstRow = holdingRow({
  name: 'Petróleo Brasileiro',
  typeLabel: 'Ação PN',
  walletName: 'Carteira B3',
  quantity: 200,
  costBasis: 5652,
  currentPrice: 34.8,
  currentValue: 6960,
  gain: 1308,
  gainPct: 23.1,
})

const secondRow: HoldingRow = { ...firstRow, id: 'holding-2', ticker: 'VALE3', frozen: true }

const fundRow: HoldingRow = {
  ...firstRow,
  id: 'holding-3',
  kind: 'FUNDS',
  ticker: null,
  name: 'Tesouro IPCA+',
  quantity: null,
  currentPrice: null,
  currentValue: 3300,
}

interface TableProps {
  rows: HoldingRow[]
  page: number
  pageSize: number
  totalElements: number
  loading: boolean
  showWalletColumn: boolean
  convertToDisplayCurrency: boolean
  sortable: boolean
  sortKey: string | null
  sortDirection: 'asc' | 'desc'
  cash: number
  cashCurrency: string
}

let activeWrapper: VueWrapper | undefined

function mountTable(props: Partial<TableProps> = {}) {
  const wrapper = mount(HoldingsTable, {
    props: {
      rows: [firstRow, secondRow],
      loading: false,
      page: 0,
      pageSize: 20,
      totalElements: 2,
      ...props,
    },
    attachTo: document.body,
    global: {
      plugins: [createTestingPinia()],
      stubs: {
        HoldingDrawer: HoldingDrawerStub,
        AddPositionModal: AddPositionModalStub,
        UpdatePriceModal: UpdatePriceModalStub,
      },
    },
  })
  activeWrapper = wrapper
  return wrapper
}

type TableWrapper = ReturnType<typeof mountTable>

function bodyRows(wrapper: TableWrapper) {
  return wrapper.findAll('[data-testid="holding-row"]')
}

function bodyRow(wrapper: TableWrapper, displayName: string) {
  const row = bodyRows(wrapper).find(
    (candidate) => candidate.get('[data-testid="open-holding"]').text() === displayName,
  )
  if (!row) {
    throw new Error(`No holding row reads "${displayName}"`)
  }
  return row
}

function headerCell(wrapper: TableWrapper, label: string) {
  return wrapper.findAll('thead th').find((cell) => cell.text() === label)!
}

async function openFirstRow(wrapper: TableWrapper) {
  await bodyRow(wrapper, 'PETR4').trigger('click')
}

async function emitFromDrawer(wrapper: TableWrapper, event: string) {
  wrapper.getComponent(HoldingDrawerStub).vm.$emit(event)
  await flushPromises()
}

describe('HoldingsTable', () => {
  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('pins a cash row above the holdings only while there is cash, and forwards its actions', async () => {
    expect(mountTable().find('[data-testid="cash-row"]').exists()).toBe(false)
    activeWrapper?.unmount()

    const wrapper = mountTable({ cash: 250, cashCurrency: 'USD' })
    const firstBodyRow = wrapper.get('tbody tr')
    expect(firstBodyRow.attributes('data-testid')).toBe('cash-row')
    expect(wrapper.get('[data-testid="cash-row-value"]').text()).toBe('US$ 250,00')
    await wrapper.get('[data-testid="cash-row-transfer"]').trigger('click')
    await wrapper.get('[data-testid="cash-row-withdraw"]').trigger('click')

    expect(wrapper.emitted('transfer-cash')).toHaveLength(1)
    expect(wrapper.emitted('withdraw-cash')).toHaveLength(1)
  })

  it('renders one row per holding and marks the frozen one', () => {
    const wrapper = mountTable()

    expect(bodyRows(wrapper)).toHaveLength(2)
    expect(bodyRow(wrapper, 'PETR4').classes()).not.toContain('is-frozen')
    expect(bodyRow(wrapper, 'VALE3').classes()).toContain('is-frozen')
    expect(bodyRow(wrapper, 'VALE3').find('[data-testid="frozen-tag"]').exists()).toBe(true)
  })

  it('heads the columns with the slim layout and a screen-reader label for the actions', () => {
    const wrapper = mountTable({ showWalletColumn: true })

    expect(wrapper.findAll('thead th').map((cell) => cell.text())).toEqual([
      'Ativo',
      'Carteira · tipo',
      'Qtd.',
      'Preço médio',
      'Preço atual',
      'Valor atual',
      'Resultado',
      'Ações',
    ])
    const actionsLabel = wrapper.get('thead [data-testid="actions-label"]')
    expect(actionsLabel.text()).toBe('Ações')
    expect(actionsLabel.classes()).toContain('is-sr-only')
  })

  it('names the second column Tipo and drops the wallet reference when there is no wallet column', () => {
    const wrapper = mountTable()

    expect(wrapper.findAll('thead th')[1].text()).toBe('Tipo')
    expect(bodyRow(wrapper, 'PETR4').find('[data-testid="wallet-ref"]').exists()).toBe(false)
    expect(bodyRow(wrapper, 'PETR4').find('[data-testid="type-tag"]').exists()).toBe(true)
  })

  it('renders plain headers unless the table is sortable', () => {
    expect(mountTable({ showWalletColumn: true }).find('thead th button').exists()).toBe(false)

    expect(
      mountTable({ sortable: true, showWalletColumn: true }).findAll('thead th button'),
    ).toHaveLength(5)
  })

  it('only sorts by wallet when the wallet column is shown', () => {
    expect(mountTable({ sortable: true }).findAll('thead th button')).toHaveLength(4)
  })

  it('sorts the Ativo column by asset only when the table is sortable', async () => {
    expect(headerCell(mountTable(), 'Ativo').classes()).not.toContain('sort-th')

    const wrapper = mountTable({ sortable: true })
    const assetHeader = headerCell(wrapper, 'Ativo')
    expect(assetHeader.classes()).toEqual(['sort-th'])

    await assetHeader.trigger('click')

    expect(wrapper.emitted('sort')).toEqual([['asset']])
  })

  it('emits the sort key of the clicked header and marks the active one', async () => {
    const wrapper = mountTable({ sortable: true, sortKey: 'gainPct', sortDirection: 'asc' })

    expect(headerCell(wrapper, 'Resultado').get('[data-testid="sort-icon"]').classes()).toContain(
      'sort-icon-active',
    )
    expect(
      headerCell(wrapper, 'Valor atual').get('[data-testid="sort-icon"]').classes(),
    ).not.toContain('sort-icon-active')

    await headerCell(wrapper, 'Valor atual').trigger('click')

    expect(wrapper.emitted('sort')).toEqual([['current']])
  })

  it('keeps quantity and average price as plain headers even when sortable', () => {
    const wrapper = mountTable({ sortable: true })

    expect(headerCell(wrapper, 'Qtd.').classes()).not.toContain('sort-th')
    expect(headerCell(wrapper, 'Preço médio').classes()).not.toContain('sort-th')
  })

  it('opens the drawer for a clicked row and highlights that row', async () => {
    const wrapper = mountTable({ convertToDisplayCurrency: true })

    await openFirstRow(wrapper)

    const drawer = wrapper.getComponent(HoldingDrawerStub)
    expect(drawer.text()).toBe('holding-1')
    expect(drawer.props('convertToDisplayCurrency')).toBe(true)
    expect(bodyRow(wrapper, 'PETR4').classes()).toContain('is-current')
    expect(bodyRow(wrapper, 'VALE3').classes()).not.toContain('is-current')
  })

  it('opens the drawer from the ticker button too', async () => {
    const wrapper = mountTable()

    await bodyRow(wrapper, 'VALE3').get('button[data-testid="open-holding"]').trigger('click')

    expect(wrapper.getComponent(HoldingDrawerStub).text()).toBe('holding-2')
  })

  it('switches the drawer to another row', async () => {
    const wrapper = mountTable()

    await openFirstRow(wrapper)
    await bodyRow(wrapper, 'VALE3').trigger('click')

    expect(wrapper.findAllComponents(HoldingDrawerStub)).toHaveLength(1)
    expect(wrapper.getComponent(HoldingDrawerStub).text()).toBe('holding-2')
  })

  it('closes the drawer and hands focus back to the row it was opened from', async () => {
    const wrapper = mountTable()
    await openFirstRow(wrapper)

    await emitFromDrawer(wrapper, 'close')

    expect(wrapper.findComponent(HoldingDrawerStub).exists()).toBe(false)
    expect(bodyRow(wrapper, 'PETR4').classes()).not.toContain('is-current')
    expect(document.activeElement).toBe(
      bodyRow(wrapper, 'PETR4').get('button[data-testid="open-holding"]').element,
    )
  })

  it('closes on a removed holding', async () => {
    const wrapper = mountTable()
    await openFirstRow(wrapper)

    await emitFromDrawer(wrapper, 'deleted')

    expect(wrapper.findComponent(HoldingDrawerStub).exists()).toBe(false)
  })

  it('closes and reports a relocated holding', async () => {
    const wrapper = mountTable()
    await openFirstRow(wrapper)

    await emitFromDrawer(wrapper, 'relocated')

    expect(wrapper.findComponent(HoldingDrawerStub).exists()).toBe(false)
    expect(wrapper.emitted('relocated')).toHaveLength(1)
  })

  it('closes the drawer when told to from outside', async () => {
    const wrapper = mountTable()
    await openFirstRow(wrapper)

    await wrapper.vm.closeDrawer()
    await nextTick()

    expect(wrapper.findComponent(HoldingDrawerStub).exists()).toBe(false)
  })

  it('does nothing when asked to close a drawer that is not open', async () => {
    const wrapper = mountTable()

    await wrapper.vm.closeDrawer()

    expect(wrapper.findComponent(HoldingDrawerStub).exists()).toBe(false)
  })

  it('keeps to the open holding when another one in the wallet shares its ticker', async () => {
    const twin = { ...firstRow, id: 'holding-twin', gain: 99 }
    vi.mocked(holdingsApi.findAll).mockResolvedValue(pageOf(twin, { ...firstRow, gain: 10 }))
    vi.mocked(holdingsApi.findAllForReport).mockResolvedValue([{ ...twin, gain: 109 }])
    const wrapper = mountTable()
    await openFirstRow(wrapper)

    await wrapper.setProps({ rows: [secondRow] })
    await flushPromises()

    expect(wrapper.getComponent(HoldingDrawerStub).props('row')).toMatchObject({
      id: firstRow.id,
      gain: 10,
    })
  })

  it.each([
    ['resolves', () => Promise.resolve(pageOf({ ...firstRow, gain: 1 }))],
    ['fails', () => Promise.reject(new Error('500'))],
  ])('ignores an older lookup that %s after a newer reload', async (_outcome, olderAnswer) => {
    let answerOlder = () => {}
    vi.mocked(holdingsApi.findAll)
      .mockReturnValueOnce(new Promise((resolve) => (answerOlder = () => resolve(olderAnswer()))))
      .mockResolvedValueOnce(pageOf({ ...firstRow, gain: 10 }))
    const wrapper = mountTable()
    await openFirstRow(wrapper)

    await wrapper.setProps({ rows: [secondRow] })
    await wrapper.setProps({ rows: [{ ...secondRow }] })
    await flushPromises()
    answerOlder()
    await flushPromises()

    expect(wrapper.getComponent(HoldingDrawerStub).props('row').gain).toBe(10)
  })

  it('follows its holding with fresh figures when a change moves it to another page', async () => {
    vi.mocked(holdingsApi.findAll).mockResolvedValue(pageOf({ ...firstRow, gain: 10 }))
    const wrapper = mountTable()
    await openFirstRow(wrapper)

    await wrapper.setProps({ rows: [secondRow] })
    await flushPromises()

    expect(holdingsApi.findAll).toHaveBeenCalledWith({ walletId: firstRow.walletId, size: 2000 })
    expect(wrapper.getComponent(HoldingDrawerStub).props('row').gain).toBe(10)
  })

  it('closes the drawer when its holding is gone from the wallet', async () => {
    vi.mocked(holdingsApi.findAll).mockResolvedValue(pageOf())
    const wrapper = mountTable()
    await openFirstRow(wrapper)

    await wrapper.setProps({ rows: [secondRow] })
    await flushPromises()

    expect(wrapper.findComponent(HoldingDrawerStub).exists()).toBe(false)
    await wrapper.setProps({ rows: [firstRow, secondRow] })
    expect(wrapper.findComponent(HoldingDrawerStub).exists()).toBe(false)
  })

  it('keeps the open holding as it was when it cannot be looked up', async () => {
    vi.mocked(holdingsApi.findAll).mockRejectedValue(new Error('500'))
    const wrapper = mountTable()
    await openFirstRow(wrapper)

    await wrapper.setProps({ rows: [secondRow] })
    await flushPromises()

    expect(wrapper.getComponent(HoldingDrawerStub).props('row')).toEqual(firstRow)
  })

  it('keeps the drawer open when the rows reload with its holding still there', async () => {
    const wrapper = mountTable()
    await openFirstRow(wrapper)

    await wrapper.setProps({ rows: [{ ...firstRow, gain: 10 }, secondRow] })

    expect(wrapper.getComponent(HoldingDrawerStub).text()).toBe('holding-1')
  })

  it('opens the purchase modal from the row without opening the drawer', async () => {
    const wrapper = mountTable()

    await bodyRow(wrapper, 'PETR4').get('[data-testid="row-add-position"]').trigger('click')

    expect(wrapper.get('[data-testid="add-position-modal"]').text()).toBe('holding-1')
    expect(wrapper.findComponent(HoldingDrawerStub).exists()).toBe(false)
    wrapper.getComponent(AddPositionModalStub).vm.$emit('added')
    wrapper.getComponent(AddPositionModalStub).vm.$emit('close')
    await nextTick()
    expect(wrapper.emitted('position-added')).toHaveLength(1)
    expect(wrapper.find('[data-testid="add-position-modal"]').exists()).toBe(false)
  })

  it('opens the price modal from the row with the current price, or the value for a fund', async () => {
    const wrapper = mountTable({ rows: [firstRow, fundRow] })

    await bodyRow(wrapper, 'PETR4').get('[data-testid="row-update-price"]').trigger('click')
    expect(wrapper.get('[data-testid="update-price-modal"]').text()).toBe('holding-1:34.8')
    wrapper.getComponent(UpdatePriceModalStub).vm.$emit('updated')
    wrapper.getComponent(UpdatePriceModalStub).vm.$emit('close')
    await nextTick()
    expect(wrapper.emitted('position-added')).toHaveLength(1)
    expect(wrapper.find('[data-testid="update-price-modal"]').exists()).toBe(false)

    await bodyRow(wrapper, 'Tesouro IPCA+').get('[data-testid="row-update-price"]').trigger('click')
    expect(wrapper.get('[data-testid="update-price-modal"]').text()).toBe('holding-3:3300')
    expect(wrapper.findComponent(HoldingDrawerStub).exists()).toBe(false)
  })

  it('shows no pager when every row fits on one page', () => {
    expect(mountTable().find('[data-testid="table-foot"]').exists()).toBe(false)
  })

  it('closes the drawer and emits the zero-based page when the pager moves', async () => {
    const wrapper = mountTable({ page: 0, pageSize: 1, totalElements: 2 })
    await openFirstRow(wrapper)

    await wrapper.get('[data-testid="table-foot"] [aria-label="Próxima página"]').trigger('click')

    expect(wrapper.emitted('page-change')).toEqual([[1]])
    expect(wrapper.findComponent(HoldingDrawerStub).exists()).toBe(false)
  })

  it('shows the loading overlay only while loading', () => {
    expect(mountTable().find('.loading-overlay').exists()).toBe(false)
    expect(mountTable({ loading: true }).find('.loading-overlay').exists()).toBe(true)
  })
})

describe('HoldingsTable on a phone', () => {
  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('drops the header and follows the viewport back to the desktop columns', async () => {
    setPhoneViewport(true)
    const wrapper = mountTable({ cash: 100 })

    expect(wrapper.get('table').classes()).toContain('phone-table')
    expect(wrapper.find('thead').exists()).toBe(false)
    expect(bodyRow(wrapper, 'PETR4').findAll('td')).toHaveLength(2)

    setPhoneViewport(false)
    await nextTick()

    expect(wrapper.get('table').classes()).not.toContain('phone-table')
    expect(wrapper.find('thead').exists()).toBe(true)
    expect(bodyRow(wrapper, 'PETR4').findAll('td')).toHaveLength(8)
  })

  it('keeps the drawer reachable from a phone row', async () => {
    setPhoneViewport(true)
    const wrapper = mountTable()

    await openFirstRow(wrapper)

    expect(wrapper.get('[data-testid="drawer"]').text()).toBe('holding-1')
  })
})
