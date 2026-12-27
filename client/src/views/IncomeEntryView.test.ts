import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h } from 'vue'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import { createMemoryHistory, createRouter, RouterView } from 'vue-router'
import IncomeEntryView from './IncomeEntryView.vue'
import DateInput from '@/components/ui/DateInput.vue'
import IncomeModal from '@/components/investments/IncomeModal.vue'
import { incomeApi } from '@/api/income'
import { useAuthStore } from '@/stores/auth'
import { useOverviewStore } from '@/stores/overview'
import { useWalletsStore } from '@/stores/wallets'
import { invalidatePortfolio } from '@/stores/invalidatePortfolio'
import type { IncomeHolding } from '@/types'

vi.mock('@/api/income', () => ({ incomeApi: { findHoldings: vi.fn(), createMany: vi.fn() } }))

function holdingOf(overrides: Partial<IncomeHolding>): IncomeHolding {
  return {
    id: 'bbas',
    walletId: 'wallet-br',
    walletName: 'Ações e FIIs',
    walletCurrency: 'BRL',
    ticker: 'BBAS3',
    name: 'Banco do Brasil ON',
    status: 'ACTIVE',
    ...overrides,
  }
}

const holdings = [
  holdingOf({}),
  holdingOf({
    id: 'vcit',
    walletId: 'wallet-us',
    walletName: 'Exterior',
    walletCurrency: 'USD',
    ticker: 'VCIT',
    name: 'Vanguard',
  }),
  holdingOf({ id: 'fiqe', ticker: 'FIQE3', name: 'Unifique ON', status: 'COMPLETED' }),
]

let activeWrapper: VueWrapper | undefined

async function mountView() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/overview/resultados', name: 'overview-results', component: { render: () => null } },
      { path: '/overview/resultados/proventos', name: 'income-entry', component: IncomeEntryView },
      { path: '/login', name: 'login', component: { render: () => null } },
    ],
  })
  router.push('/overview/resultados/proventos')
  await router.isReady()

  const pinia = createTestingPinia()
  const Root = defineComponent({ render: () => h(RouterView) })
  activeWrapper = mount(Root, { global: { plugins: [pinia, router] }, attachTo: document.body })
  await flushPromises()
  return { wrapper: activeWrapper, router }
}

function inputOf(wrapper: VueWrapper, testId: string) {
  const element = wrapper.get(`[data-testid="${testId}"]`)
  return ['INPUT', 'SELECT'].includes(element.element.tagName)
    ? element
    : element.get('input, select')
}

function valueOf(wrapper: VueWrapper, testId: string) {
  return (inputOf(wrapper, testId).element as HTMLInputElement).value
}

async function addPayment(wrapper: VueWrapper, holdingId: string, gross: string, tax = '') {
  await inputOf(wrapper, 'income-holding').setValue(holdingId)
  await inputOf(wrapper, 'income-entry-gross').setValue(gross)
  if (tax) await inputOf(wrapper, 'income-entry-tax').setValue(tax)
  await wrapper.get('[data-testid="income-form"]').trigger('submit')
  await flushPromises()
}

function draftRows(wrapper: VueWrapper) {
  return wrapper.findAll('[data-testid="income-draft"]')
}

function draftTicker(row: ReturnType<typeof draftRows>[number]) {
  return row.get('[data-testid="draft-ticker"]').text().split(/\s+/)[0]
}

function draftRow(wrapper: VueWrapper, ticker: string) {
  return draftRows(wrapper).find((row) => draftTicker(row) === ticker)!
}

function registerButton(wrapper: VueWrapper) {
  return wrapper.get('[data-testid="income-register"]')
}

async function register(wrapper: VueWrapper) {
  await registerButton(wrapper).trigger('click')
  await flushPromises()
}

async function clickDialog(label: string) {
  Array.from(document.body.querySelectorAll<HTMLButtonElement>('.dialog button'))
    .find((button) => button.textContent?.trim() === label)!
    .click()
  await flushPromises()
}

function dialogText() {
  return document.body.querySelector('.dialog')?.textContent
}

function refusalOf(lineErrors?: { index: number; message: string }[]) {
  return {
    isAxiosError: true,
    response: { status: 400, data: { detail: 'Verifique os proventos.', lineErrors } },
  }
}

describe('IncomeEntryView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date('2026-12-21T12:00:00'))
    vi.mocked(incomeApi.findHoldings).mockResolvedValue(holdings)
  })

  afterEach(() => {
    vi.useRealTimers()
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('groups the stocks by wallet and puts the sold ones last', async () => {
    const { wrapper } = await mountView()

    const groups = wrapper.findAll('optgroup')
    expect(groups.map((group) => group.attributes('label'))).toEqual([
      'Ações e FIIs',
      'Exterior',
      'Vendidas',
    ])
    expect(wrapper.get('optgroup[label="Ações e FIIs"]').text()).toBe('BBAS3 · Banco do Brasil ON')
    expect(wrapper.get('optgroup[label="Vendidas"]').text()).toBe('FIQE3 · Unifique ON')
  })

  it('starts with an empty list that cannot be registered', async () => {
    const { wrapper } = await mountView()

    expect(wrapper.text()).toContain('Nenhum provento na lista')
    expect(registerButton(wrapper).text()).toBe('Registrar')
    expect(registerButton(wrapper).attributes('disabled')).toBeDefined()
    expect(wrapper.get('[data-testid="income-add"]').attributes('disabled')).toBeDefined()
    await wrapper.get('[data-testid="income-form"]').trigger('submit')
    expect(draftRows(wrapper)).toHaveLength(0)
  })

  it('adds payments newest first, keeping what the next one is likely to share', async () => {
    const { wrapper } = await mountView()
    await inputOf(wrapper, 'income-entry-type').setValue('INTEREST_ON_EQUITY')

    await addPayment(wrapper, 'bbas', '96,00', '16,80')

    expect(valueOf(wrapper, 'income-holding')).toBe('bbas')
    expect(valueOf(wrapper, 'income-entry-type')).toBe('INTEREST_ON_EQUITY')
    expect(valueOf(wrapper, 'income-entry-gross')).toBe('')
    expect(valueOf(wrapper, 'income-entry-tax')).toBe('')
    expect(document.activeElement).toBe(inputOf(wrapper, 'income-holding').element)
    expect(registerButton(wrapper).text()).toBe('Registrar 1 provento')

    await addPayment(wrapper, 'vcit', '1,48', '0,44')
    await addPayment(wrapper, 'fiqe', '54,00')

    expect(draftRows(wrapper).map(draftTicker)).toEqual(['FIQE3', 'VCIT', 'BBAS3'])
    const sold = draftRow(wrapper, 'FIQE3')
    expect(sold.text()).toContain('Vendida')
    expect(sold.text()).toContain('21/12/2026')
    const taxed = draftRow(wrapper, 'BBAS3')
    expect(taxed.text()).toContain('R$ 96,00')
    expect(taxed.text()).toContain('R$ 16,80')
    expect(taxed.text()).toContain('R$ 79,20')
    const totals = wrapper.get('[data-testid="income-totals"]').text()
    expect(totals).toContain('Proventos na lista3')
    expect(totals).toContain('Caixa de Ações e FIIsR$ 133,20')
    expect(totals).toContain('Caixa de ExteriorUS$ 1,04')
    expect(registerButton(wrapper).text()).toBe('Registrar 3 proventos')
  })

  it('takes a typed date and closes the calendar when a payment is added', async () => {
    const { wrapper } = await mountView()
    const dateField = wrapper.getComponent(DateInput).get('input')
    wrapper.getComponent(DateInput).findComponent({ name: 'BDatepicker' }).vm.togglePicker(true)
    await flushPromises()
    const calendar = wrapper.getComponent(DateInput).get('.dropdown')
    expect(calendar.classes()).toContain('is-active')

    await dateField.setValue('10/12/2026')
    await addPayment(wrapper, 'bbas', '312,00')

    expect(draftRow(wrapper, 'BBAS3').text()).toContain('10/12/2026')
    expect(calendar.classes()).not.toContain('is-active')
  })

  it('uses the currency of the chosen stock and marks an invalid date and tax', async () => {
    const { wrapper } = await mountView()
    await inputOf(wrapper, 'income-holding').setValue('vcit')
    expect(wrapper.get('[data-testid="income-form"]').text()).toContain('US$')

    await inputOf(wrapper, 'income-entry-gross').setValue('16,80')
    await inputOf(wrapper, 'income-entry-tax').setValue('96,00')
    wrapper.findComponent(DateInput).vm.$emit('update:modelValue', new Date('2026-12-28T00:00:00'))
    await flushPromises()

    expect(wrapper.text()).toContain('Maior que o bruto')
    expect(wrapper.text()).toContain('Não pode ser futura')
    expect(wrapper.get('[data-testid="income-add"]').attributes('disabled')).toBeDefined()
  })

  it('removes a line and edits another without calling the server', async () => {
    const { wrapper } = await mountView()
    await addPayment(wrapper, 'bbas', '10,00')
    await addPayment(wrapper, 'vcit', '2,00')

    await draftRow(wrapper, 'VCIT').get('[data-testid="draft-remove"]').trigger('click')
    expect(draftRows(wrapper)).toHaveLength(1)

    await draftRow(wrapper, 'BBAS3').get('[data-testid="draft-edit"]').trigger('click')
    const modal = wrapper.findComponent(IncomeModal)
    expect(modal.props()).toMatchObject({ draft: true, holdingLabel: 'BBAS3' })
    await inputOf(wrapper, 'income-gross').setValue('12,00')
    await wrapper.get('[data-testid="income-submit"]').trigger('click')
    await flushPromises()

    expect(wrapper.findComponent(IncomeModal).exists()).toBe(false)
    expect(draftRow(wrapper, 'BBAS3').text()).toContain('R$ 12,00')

    await draftRow(wrapper, 'BBAS3').get('[data-testid="draft-edit"]').trigger('click')
    await wrapper.get('[aria-label="Fechar"]').trigger('click')
    expect(wrapper.findComponent(IncomeModal).exists()).toBe(false)
    expect(incomeApi.createMany).not.toHaveBeenCalled()
  })

  it('registers every payment at once and goes back to Resultados without asking', async () => {
    vi.mocked(incomeApi.createMany).mockResolvedValue()
    const { wrapper, router } = await mountView()
    await addPayment(wrapper, 'bbas', '10,00')
    await addPayment(wrapper, 'vcit', '2,00', '0,50')

    await register(wrapper)

    expect(incomeApi.createMany).toHaveBeenCalledWith([
      { holdingId: 'bbas', incomeDate: '2026-12-21', type: 'DIVIDEND', grossAmount: 10, tax: 0 },
      { holdingId: 'vcit', incomeDate: '2026-12-21', type: 'DIVIDEND', grossAmount: 2, tax: 0.5 },
    ])
    expect(useWalletsStore().invalidate).toHaveBeenCalled()
    expect(useOverviewStore().invalidate).toHaveBeenCalled()
    expect(document.body.textContent).toContain('2 proventos registrados!')
    expect(dialogText()).toBeUndefined()
    expect(router.currentRoute.value.name).toBe('overview-results')
  })

  it('brings the refusal into view', async () => {
    const scrollIntoView = vi.fn()
    Element.prototype.scrollIntoView = scrollIntoView
    vi.mocked(incomeApi.createMany).mockRejectedValue(new Error('refused'))
    const { wrapper } = await mountView()
    await addPayment(wrapper, 'bbas', '312,00')

    await registerButton(wrapper).trigger('click')
    await flushPromises()

    expect(scrollIntoView).toHaveBeenCalledWith({ block: 'nearest' })
  })

  it('marks each refused line and holds Registrar until they are edited or removed', async () => {
    vi.mocked(incomeApi.createMany).mockRejectedValue(
      refusalOf([
        { index: 0, message: 'A data não pode ser futura' },
        { index: 1, message: 'Este investimento não existe mais' },
      ]),
    )
    const { wrapper, router } = await mountView()
    await addPayment(wrapper, 'bbas', '10,00')
    await addPayment(wrapper, 'vcit', '2,00')

    await register(wrapper)

    expect(router.currentRoute.value.name).toBe('income-entry')
    const vcit = draftRow(wrapper, 'VCIT')
    expect(vcit.classes()).toContain('has-error')
    expect(vcit.text()).toContain('Este investimento não existe mais')
    expect(draftRow(wrapper, 'BBAS3').text()).toContain('A data não pode ser futura')
    const refusal = wrapper.get('[data-testid="income-refusal"]')
    expect(refusal.text()).toContain('Nada foi registrado')
    expect(refusal.text()).toContain('Corrija ou remova os proventos marcados na lista')
    expect(registerButton(wrapper).attributes('disabled')).toBeDefined()

    await vcit.get('[data-testid="draft-remove"]').trigger('click')
    expect(wrapper.get('[data-testid="income-refusal"]').text()).toContain(
      'Corrija ou remova o provento marcado na lista e tente de novo.',
    )

    await draftRow(wrapper, 'BBAS3').get('[data-testid="draft-edit"]').trigger('click')
    await inputOf(wrapper, 'income-gross').setValue('11,00')
    await wrapper.get('[data-testid="income-submit"]').trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-testid="income-refusal"]').exists()).toBe(false)
    expect(draftRow(wrapper, 'BBAS3').classes()).not.toContain('has-error')
    expect(registerButton(wrapper).attributes('disabled')).toBeUndefined()
  })

  it.each([
    ['the server detail', refusalOf(), 'Verifique os proventos.'],
    ['its own message', new Error('offline'), 'Não foi possível registrar os proventos.'],
  ])('shows %s when the refusal names no line', async (_case, error, message) => {
    vi.mocked(incomeApi.createMany).mockRejectedValue(error)
    const { wrapper } = await mountView()
    await addPayment(wrapper, 'bbas', '10,00')

    await register(wrapper)

    expect(wrapper.get('[data-testid="income-refusal"]').text()).toContain(message)
    expect(registerButton(wrapper).attributes('disabled')).toBeUndefined()
  })

  it('asks before leaving with payments in the list, and stays when cancelled', async () => {
    const { wrapper, router } = await mountView()
    await addPayment(wrapper, 'bbas', '10,00')

    await wrapper.get('[data-testid="income-back"]').trigger('click')
    await flushPromises()

    expect(dialogText()).toContain('Sair sem registrar')
    expect(dialogText()).toContain('O 1 provento da lista ainda não foi registrado')
    await clickDialog('Cancelar')
    expect(router.currentRoute.value.name).toBe('income-entry')
    expect(draftRows(wrapper)).toHaveLength(1)
  })

  it('leaves once confirmed', async () => {
    const { wrapper, router } = await mountView()
    await addPayment(wrapper, 'bbas', '10,00')
    await addPayment(wrapper, 'vcit', '2,00')

    router.push({ name: 'overview-results' })
    await flushPromises()

    expect(dialogText()).toContain('Os 2 proventos da lista ainda não foram registrados')
    await clickDialog('Sair')
    expect(router.currentRoute.value.name).toBe('overview-results')
  })

  it('does not ask when the list is empty', async () => {
    const { wrapper, router } = await mountView()

    await wrapper.get('[data-testid="income-back"]').trigger('click')
    await flushPromises()

    expect(dialogText()).toBeUndefined()
    expect(router.currentRoute.value.name).toBe('overview-results')
  })

  it('lets the logout through', async () => {
    const { wrapper, router } = await mountView()
    await addPayment(wrapper, 'bbas', '10,00')
    useAuthStore().endingSession = true

    router.replace({ name: 'login' })
    await flushPromises()

    expect(dialogText()).toBeUndefined()
    expect(router.currentRoute.value.name).toBe('login')
  })
})

describe('IncomeEntryView load failure', () => {
  it('keeps what is typed in the form when a later reload fails', async () => {
    vi.mocked(incomeApi.findHoldings).mockReset()
    vi.mocked(incomeApi.findHoldings)
      .mockResolvedValueOnce(holdings)
      .mockRejectedValueOnce(new Error('500'))
    const { wrapper } = await mountView()
    await inputOf(wrapper, 'income-entry-gross').setValue('42,00')

    invalidatePortfolio()
    await flushPromises()

    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(true)
    expect(valueOf(wrapper, 'income-entry-gross')).toBe('42,00')

    vi.mocked(incomeApi.findHoldings).mockResolvedValue([...holdings])
    await wrapper.get('[data-testid="load-error"] button').trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(false)
    expect(valueOf(wrapper, 'income-entry-gross')).toBe('42,00')
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('shows the error in place of the form and loads the holdings again on retry', async () => {
    vi.mocked(incomeApi.findHoldings).mockReset()
    vi.mocked(incomeApi.findHoldings).mockRejectedValueOnce(new Error('500')).mockResolvedValue([])
    const { wrapper } = await mountView()

    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(true)
    expect(wrapper.text()).not.toContain('Novo provento')
    await wrapper.get('[data-testid="load-error"] button').trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(false)
    expect(wrapper.text()).toContain('Novo provento')
  })
})
