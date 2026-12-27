import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import GoalModal from './GoalModal.vue'
import AppModal from '@/components/ui/AppModal.vue'
import DateInput from '@/components/ui/DateInput.vue'
import { useGoalsStore } from '@/stores/goals'
import { goal, incomeGoal, reserveGoal } from '@/test/goalFixtures'
import { strategy } from '@/test/strategyFixtures'
import type { Goal } from '@/types'

let wrapper: VueWrapper | undefined

afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  vi.useRealTimers()
})

function mountModal(current: Goal | null = null, strategyValue: number | null = 64550) {
  wrapper = mount(GoalModal, {
    props: { strategy: strategy(), goal: current, strategyValue },
    global: { plugins: [createTestingPinia()] },
    attachTo: document.body,
  })
  return wrapper
}

function body() {
  return document.body.textContent!.replace(/\s+/g, ' ')
}

function input(testId: string) {
  return document.body.querySelector<HTMLInputElement>(`input[data-testid="${testId}"]`)!
}

async function type(testId: string, digits: string) {
  const field = input(testId)
  field.value = digits
  field.dispatchEvent(new Event('input', { bubbles: true }))
  await flushPromises()
}

async function chooseType(label: string) {
  const option = [...document.body.querySelectorAll<HTMLButtonElement>('button')].find(
    (button) => button.textContent?.trim() === label,
  )!
  option.click()
  await flushPromises()
}

async function save() {
  document.body.querySelector<HTMLButtonElement>('[data-testid="modal-submit"]')!.click()
  await flushPromises()
}

describe('GoalModal', () => {
  it('starts as a net worth goal dated today and refuses empty values', async () => {
    mountModal()

    expect(body()).toContain('Definir objetivo')
    expect(body()).toContain('Longo prazo · quanto você quer juntar, em dinheiro de hoje.')
    await save()

    expect(body()).toContain('Informe um valor maior que zero')
    expect(useGoalsStore().save).not.toHaveBeenCalled()
  })

  it('cannot be dismissed while saving', async () => {
    const modal = mountModal(goal())
    let answer: () => void = () => {}
    vi.mocked(useGoalsStore().save).mockImplementationOnce(
      () => new Promise<void>((resolve) => (answer = resolve)),
    )
    const close = () => document.body.querySelector<HTMLButtonElement>('[aria-label="Fechar"]')!

    expect(close().disabled).toBe(false)
    await save()
    expect(close().disabled).toBe(true)
    expect(modal.findComponent(AppModal).props('dismissible')).toBe(false)

    answer()
    await flushPromises()
    expect(modal.emitted('close')).toHaveLength(1)
  })

  it('saves a net worth goal', async () => {
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date(2026, 11, 26, 12))
    const modal = mountModal()

    await type('goal-target', '50000000')
    await type('goal-contribution', '200000')
    await type('goal-return', '400')
    await save()

    expect(useGoalsStore().save).toHaveBeenCalledWith('strategy-long', {
      type: 'NET_WORTH',
      targetAmount: 500000,
      monthlyContribution: 2000,
      realReturn: 4,
      startDate: '2026-12-26',
    })
    expect(modal.emitted('close')).toBeTruthy()
  })

  it('computes the net worth an income goal needs and saves it', async () => {
    mountModal(incomeGoal())

    expect(body()).toContain('Editar objetivo')
    expect(body()).toContain('quanto você quer receber por mês')
    expect(input('goal-required').value).toBe('300.000,00')
    expect(input('goal-required').disabled).toBe(true)

    await type('goal-yield', '0')
    expect(input('goal-required').value).toBe('')

    await type('goal-yield', '600')
    await save()

    expect(useGoalsStore().save).toHaveBeenCalledWith('strategy-long', {
      type: 'MONTHLY_INCOME',
      monthlyIncome: 1500,
      incomeYield: 6,
      monthlyContribution: 1000,
      realReturn: 5,
      startDate: '2025-01-01',
    })
  })

  it('summarises a reserve against the current value and saves it', async () => {
    mountModal(reserveGoal())

    expect(body()).toContain('Reserva necessáriaR$ 96.000,00')
    expect(body()).toContain('R$ 64.550,00 · 8,1 meses')
    await save()

    expect(useGoalsStore().save).toHaveBeenCalledWith('strategy-long', {
      type: 'EMERGENCY_RESERVE',
      monthlyCost: 8000,
      coverageMonths: 12,
    })
  })

  it('shows dashes for a new reserve without values', async () => {
    mountModal(null, null)

    await chooseType('Reserva')

    expect(body()).toContain('Reserva necessária—')
    expect(body()).toContain('Valor atual da estratégia—')
  })

  it('refuses a rate over 30% and a fraction of a month', async () => {
    mountModal(goal({ realReturn: 31 }))
    await save()
    expect(body()).toContain('Informe no máximo 30% ao ano')

    await chooseType('Reserva')
    await type('goal-cost', '800000')
    await type('goal-months', '12,5')
    await save()

    expect(body()).toContain('Informe de 1 a 120 meses, sem decimais')
    expect(useGoalsStore().save).not.toHaveBeenCalled()
  })

  it.each([
    ['Patrimônio', 4],
    ['Renda mensal', 6],
    ['Reserva', 2],
  ])('links every field of a %s goal to its label', async (label, fieldCount) => {
    mountModal()

    await chooseType(label)
    const labels = [...document.body.querySelectorAll<HTMLLabelElement>('.modal-card label')]
    const linked = labels.filter((field) => field.htmlFor !== '')

    expect(linked).toHaveLength(fieldCount)
    expect(labels.filter((field) => field.htmlFor === '')).toHaveLength(1)
    for (const field of linked) {
      expect(document.getElementById(field.htmlFor)).toBeInstanceOf(HTMLInputElement)
    }
    expect(new Set(linked.map((field) => field.htmlFor)).size).toBe(fieldCount)
  })

  it('refuses a missing or future start date', async () => {
    const modal = mountModal(goal())

    modal.findComponent(DateInput).vm.$emit('update:modelValue', null)
    await save()
    expect(body()).toContain('Informe a data de início')

    modal.findComponent(DateInput).vm.$emit('update:modelValue', new Date(2999, 0, 1))
    await flushPromises()
    expect(body()).toContain('A data de início não pode ser depois de hoje')
    expect(useGoalsStore().save).not.toHaveBeenCalled()
  })
})
