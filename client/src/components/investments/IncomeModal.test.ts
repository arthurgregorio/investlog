import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import IncomeModal from './IncomeModal.vue'
import DateInput from '@/components/ui/DateInput.vue'
import { incomeApi } from '@/api/income'

vi.mock('@/api/income', () => ({ incomeApi: { create: vi.fn(), update: vi.fn() } }))

const entry = {
  id: 'income-1',
  incomeDate: '2026-12-11',
  type: 'INTEREST_ON_EQUITY' as const,
  grossAmount: 312,
  tax: 54.6,
}

let activeWrapper: VueWrapper | undefined

function mountModal(props: Record<string, unknown> = {}) {
  activeWrapper = mount(IncomeModal, {
    props: {
      walletId: 'wallet-1',
      holdingId: 'holding-1',
      walletName: 'Ações e FIIs',
      currency: 'BRL',
      holdingLabel: 'BBAS3',
      ...props,
    },
    attachTo: document.body,
  })
  return activeWrapper
}

function inputOf(wrapper: VueWrapper, testId: string) {
  const element = wrapper.get(`[data-testid="${testId}"]`)
  return ['INPUT', 'SELECT'].includes(element.element.tagName)
    ? element
    : element.get('input, select')
}

function submitButton(wrapper: VueWrapper) {
  return wrapper.get('[data-testid="income-submit"]')
}

describe('IncomeModal', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date('2026-12-21T12:00:00'))
  })

  afterEach(() => {
    vi.useRealTimers()
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('starts a new payment today as a dividend, with the money entering the wallet cash', async () => {
    const wrapper = mountModal()

    expect(document.body.textContent).toContain('Registrar provento')
    expect(document.body.textContent).toContain('Registre um provento recebido deste ativo.')
    expect((inputOf(wrapper, 'income-type').element as HTMLSelectElement).value).toBe('DIVIDEND')
    expect(submitButton(wrapper).attributes('disabled')).toBeDefined()

    await inputOf(wrapper, 'income-gross').setValue('185,00')
    await inputOf(wrapper, 'income-tax').setValue('32,38')

    const summary = wrapper.get('[data-testid="income-summary"]').text()
    expect(summary).toContain('R$ 185,00')
    expect(summary).toContain('Entra no caixa de Ações e FIIs')
    expect(summary).toContain('R$ 152,62')
    expect(submitButton(wrapper).attributes('disabled')).toBeUndefined()
  })

  it('records a payment of the initial type, then emits it and closes', async () => {
    vi.mocked(incomeApi.create).mockResolvedValue()
    const wrapper = mountModal({ initialType: 'DISTRIBUTION' })

    await inputOf(wrapper, 'income-gross').setValue('33,00')
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    const values = { incomeDate: '2026-12-21', type: 'DISTRIBUTION', grossAmount: 33, tax: 0 }
    expect(incomeApi.create).toHaveBeenCalledWith('wallet-1', 'holding-1', values)
    expect(wrapper.emitted('saved')).toEqual([[values]])
    expect(wrapper.emitted('close')).toHaveLength(1)
  })

  it('refuses a future date and a tax that is not below the gross amount', async () => {
    const wrapper = mountModal()
    await inputOf(wrapper, 'income-gross').setValue('10,00')

    await inputOf(wrapper, 'income-tax').setValue('10,00')
    expect(document.body.textContent).toContain('Maior que o bruto')
    expect(wrapper.get('[data-testid="income-summary"]').text()).toContain('—')
    expect(submitButton(wrapper).attributes('disabled')).toBeDefined()

    await inputOf(wrapper, 'income-tax').setValue('1,00')
    wrapper.findComponent(DateInput).vm.$emit('update:modelValue', new Date('2026-12-28T00:00:00'))
    await flushPromises()

    expect(document.body.textContent).toContain('Não pode ser futura')
    expect(submitButton(wrapper).attributes('disabled')).toBeDefined()
    await submitButton(wrapper).trigger('click')
    expect(incomeApi.create).not.toHaveBeenCalled()
  })

  it('edits a payment only after a change, showing what the net amount was', async () => {
    vi.mocked(incomeApi.update).mockResolvedValue()
    const wrapper = mountModal({ entry })

    expect(document.body.textContent).toContain('Editar provento')
    expect(document.body.textContent).toContain('BBAS3 · Ações e FIIs · registrado em 11/12/2026')
    expect(wrapper.get('[data-testid="income-total"]').text()).toContain('R$ 257,40')
    expect(wrapper.find('[data-testid="income-impact"]').exists()).toBe(false)
    expect(submitButton(wrapper).attributes('disabled')).toBeDefined()

    await inputOf(wrapper, 'income-gross').setValue('298,00')

    expect(wrapper.get('[data-testid="income-impact"]').text()).toBe(
      'Antes: R$ 257,40. Caixa e lucro realizado serão recalculados.',
    )
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    expect(incomeApi.update).toHaveBeenCalledWith('wallet-1', 'holding-1', 'income-1', {
      incomeDate: '2026-12-11',
      type: 'INTEREST_ON_EQUITY',
      grossAmount: 298,
      tax: 54.6,
    })
    expect(wrapper.emitted('saved')).toHaveLength(1)
  })

  it('keeps the typed values and shows the message when the server refuses', async () => {
    vi.mocked(incomeApi.update).mockRejectedValue({
      isAxiosError: true,
      response: { status: 409, data: { detail: 'O caixa deste provento já saiu da carteira.' } },
    })
    const wrapper = mountModal({ entry })

    await inputOf(wrapper, 'income-gross').setValue('31,20')
    await inputOf(wrapper, 'income-tax').setValue('5,46')
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="income-error"]').text()).toContain(
      'O caixa deste provento já saiu da carteira.',
    )
    expect((inputOf(wrapper, 'income-gross').element as HTMLInputElement).value).toBe('31,20')
    expect(wrapper.emitted('saved')).toBeUndefined()
    expect(wrapper.emitted('close')).toBeUndefined()
  })

  it('falls back to its own message when the server gives none', async () => {
    vi.mocked(incomeApi.create).mockRejectedValue(new Error('offline'))
    const wrapper = mountModal()

    await inputOf(wrapper, 'income-gross').setValue('1,00')
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="income-error"]').text()).toContain(
      'Não foi possível salvar o provento.',
    )
  })

  it('edits a line that is not on the server yet without calling it', async () => {
    const wrapper = mountModal({ entry: { ...entry, id: undefined }, draft: true })

    expect(document.body.textContent).toContain('BBAS3 · Ações e FIIs')
    expect(document.body.textContent).not.toContain('registrado em')

    await inputOf(wrapper, 'income-type').setValue('DIVIDEND')
    expect(wrapper.get('[data-testid="income-impact"]').text()).toBe('Antes: R$ 257,40.')
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    expect(incomeApi.update).not.toHaveBeenCalled()
    expect(incomeApi.create).not.toHaveBeenCalled()
    expect(wrapper.emitted('saved')).toEqual([
      [{ incomeDate: '2026-12-11', type: 'DIVIDEND', grossAmount: 312, tax: 54.6 }],
    ])
    expect(wrapper.emitted('close')).toHaveLength(1)
  })

  it('closes from the cancel button and from the header', async () => {
    const wrapper = mountModal()

    await wrapper
      .findAll('button')
      .find((button) => button.text() === 'Cancelar')!
      .trigger('click')
    await wrapper.get('[aria-label="Fechar"]').trigger('click')

    expect(wrapper.emitted('close')).toHaveLength(2)
  })
})
