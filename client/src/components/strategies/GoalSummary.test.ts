import { afterEach, describe, expect, it, vi } from 'vitest'
import { mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import GoalSummary from './GoalSummary.vue'
import { goalDetail, incomeGoal, reserveGoal } from '@/test/goalFixtures'
import { strategy } from '@/test/strategyFixtures'
import { buttonByText } from '@/test/queries'
import type { GoalDetail } from '@/types'

const push = vi.fn()
vi.mock('vue-router', async (importOriginal) => ({
  ...(await importOriginal<typeof import('vue-router')>()),
  useRouter: () => ({ push }),
}))

let wrapper: VueWrapper | undefined

afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  push.mockClear()
})

function mountSummary(detail: GoalDetail, role = 'ADMIN', strategyId = 'strategy-long') {
  const pinia = createTestingPinia({
    initialState: { goals: { current: detail, strategyId }, auth: { session: { role } } },
  })
  wrapper = mount(GoalSummary, { props: { strategy: strategy() }, global: { plugins: [pinia] } })
  return wrapper
}

function messageKeys(summary: VueWrapper) {
  return summary
    .findAll('[data-testid^="goal-message-"]')
    .map((message) => message.attributes('data-testid')!.replace('goal-message-', ''))
}

function card(summary: VueWrapper, key: string) {
  return summary.find(`[data-testid="goal-card-${key}"]`)
}

const noInflation = (syncEnabled: boolean) =>
  goalDetail({ realReturn: null, ipca: { syncEnabled, lastMonth: null } })

describe('GoalSummary', () => {
  it('shows three cards and no message for a net worth goal on track', () => {
    const summary = mountSummary(goalDetail())

    expect(messageKeys(summary)).toEqual([])
    expect(card(summary, 'progress').text()).toBe('68%')
    expect(card(summary, 'forecast').text()).toBe('dez/30')
    expect(card(summary, 'return').classes()).toContain('gl-up')
    expect(summary.find('[data-testid="goal-cards"]').classes()).toContain('has-3-cols')
  })

  it('shows four cards for an income goal', () => {
    const summary = mountSummary(
      goalDetail({ goal: incomeGoal(), requiredAmount: 300000, averageMonthlyIncome: 100.67 }),
    )

    expect(card(summary, 'income').text()).toContain('100,67')
    expect(summary.find('[data-testid="goal-cards"]').classes()).toContain('has-4-cols-desktop')
  })

  it('shows the reserve cards', () => {
    const summary = mountSummary(
      goalDetail({ goal: reserveGoal(), coveredMonths: 8.1, missingAmount: 31450 }),
    )

    expect(card(summary, 'months').text()).toBe('8,1 de 12')
    expect(card(summary, 'missing').exists()).toBe(true)
    expect(card(summary, 'forecast').exists()).toBe(false)
  })

  it('tells an administrator the IPCA sync is off and links to the setting', async () => {
    const summary = mountSummary(noInflation(false))

    expect(messageKeys(summary)).toEqual(['ipca-off'])
    expect(summary.text()).toContain('Ative-a em Preços e Moedas.')
    await buttonByText(summary, 'Preços e Moedas').trigger('click')
    expect(push).toHaveBeenCalledWith({ name: 'settings-price-currencies' })
  })

  it('tells everyone else to ask an administrator', () => {
    const summary = mountSummary({ ...noInflation(false), recording: false }, 'USER')

    expect(messageKeys(summary)).toEqual(['ipca-off', 'recording-off'])
    expect(summary.text()).toContain('Peça a um administrador para ativá-la.')
    expect(summary.text()).toContain('Peça a um administrador para ativá-lo.')
    expect(summary.find('button').exists()).toBe(false)
  })

  it('waits for the series when the sync is on', () => {
    expect(messageKeys(mountSummary(noInflation(true)))).toEqual(['ipca-pending'])
  })

  it('announces the history that starts tomorrow', () => {
    expect(messageKeys(mountSummary(goalDetail({ firstRecordDate: null })))).toEqual(['no-history'])
  })

  it('shows nothing for the goal of another strategy', () => {
    const summary = mountSummary(noInflation(false), 'ADMIN', 'strategy-short')

    expect(summary.find('[data-testid="goal-cards"]').exists()).toBe(false)
    expect(messageKeys(summary)).toEqual([])
  })
})
