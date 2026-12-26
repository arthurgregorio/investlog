import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import GoalTab from './GoalTab.vue'
import GoalModal from './GoalModal.vue'
import GoalChart from '@/components/charts/GoalChart.vue'
import { useGoalsStore } from '@/stores/goals'
import { useRatesStore } from '@/stores/rates'
import { goalDetail, reserveGoal } from '@/test/goalFixtures'
import { strategy, strategyAllocation } from '@/test/strategyFixtures'
import type { StrategyGoal } from '@/types'

const confirm = vi.fn()
vi.mock('@/composables/useConfirmDialog', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/composables/useConfirmDialog')>()),
  useConfirmDialog: () => ({ confirm }),
}))

let wrapper: VueWrapper | undefined

afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  confirm.mockClear()
})

function mountTab(current: StrategyGoal | null, strategyId = 'strategy-long') {
  const pinia = createTestingPinia({
    initialState: {
      goals: { current, strategyId },
      rates: {
        rates: [
          { currencyCode: 'BRL', rate: 1, isBase: true },
          { currencyCode: 'USD', rate: 5, isBase: false },
        ],
      },
    },
  })
  wrapper = mount(GoalTab, {
    props: {
      strategy: strategy(),
      allocation: strategyAllocation({ displayCurrency: 'USD', totalValue: 1000 }),
    },
    global: { plugins: [pinia], stubs: { GoalChart: true } },
    attachTo: document.body,
  })
  return wrapper
}

describe('GoalTab', () => {
  it("loads the strategy's goal and again when its holdings change", async () => {
    const tab = mountTab(null)

    expect(useGoalsStore().load).toHaveBeenCalledWith('strategy-long')
    expect(useRatesStore().load).toHaveBeenCalled()
    expect(tab.find('[data-testid="goal-define"]').exists()).toBe(false)

    await tab.setProps({ strategy: strategy({ holdingCount: 9 }) })

    expect(useGoalsStore().load).toHaveBeenCalledTimes(2)
  })

  it('does not show the goal of another strategy', () => {
    const tab = mountTab(goalDetail(), 'strategy-short')

    expect(tab.find('[data-testid="goal-title"]').exists()).toBe(false)
  })

  it('offers to define a goal, passing the value in reais', async () => {
    const tab = mountTab({ goal: null })

    expect(tab.text()).toContain('Nenhum objetivo definido')
    await tab.find('[data-testid="goal-define"]').trigger('click')
    await flushPromises()

    const modal = tab.findComponent(GoalModal)
    expect(modal.props('goal')).toBeNull()
    expect(modal.props('strategyValue')).toBe(5000)

    modal.vm.$emit('close')
    await flushPromises()
    expect(tab.findComponent(GoalModal).exists()).toBe(false)
  })

  it('titles the goal and edits it', async () => {
    const tab = mountTab(goalDetail())

    expect(tab.find('[data-testid="goal-title"]').text()).toContain('Patrimônio de R$')
    await tab.find('[data-testid="goal-edit"]').trigger('click')
    await flushPromises()

    expect(tab.findComponent(GoalModal).props('strategyValue')).toBe(341044.15)
    expect(tab.findComponent(GoalModal).props('goal')?.type).toBe('NET_WORTH')
  })

  it('switches the range and the values of the chart', async () => {
    const tab = mountTab(goalDetail())
    const chart = () => tab.findComponent(GoalChart)
    const option = (label: string) => tab.findAll('button').find((b) => b.text() === label)!
    const initialFrom = chart().props('series').from

    expect(tab.find('[data-testid="goal-tag"]').text()).toContain('acima do planejado')
    expect(chart().props('formatValue')(1500)).toContain('1,5k')
    await option('Até o objetivo').trigger('click')
    expect(chart().props('series').from).toBeLessThan(initialFrom)

    await option('Nominal').trigger('click')
    expect(chart().props('series').projection).toEqual([])
    expect(tab.find('[data-testid="goal-note"]').text()).toContain('não há projeção')
  })

  it('shows neither switch nor legend for a reserve', () => {
    const tab = mountTab(
      goalDetail({ goal: reserveGoal(), status: 'NONE', planned: [], projection: [] }),
    )

    expect(tab.text()).not.toContain('Nominal')
    expect(tab.text()).not.toContain('Recente')
    expect(tab.find('[data-testid="allocation-legend"]').exists()).toBe(false)
    expect(tab.find('[data-testid="goal-tag"]').exists()).toBe(false)
    expect(tab.findComponent(GoalChart).props('formatValue')(8.14)).toBe('8,1 meses')
  })

  it('removes the goal after confirmation', async () => {
    const tab = mountTab(goalDetail())

    await tab.find('[data-testid="goal-remove"]').trigger('click')

    expect(confirm.mock.calls[0][0].title).toBe('Remover objetivo')
    expect(confirm.mock.calls[0][0].message).toContain('<b>Longo prazo</b> será removido')
    await confirm.mock.calls[0][0].onConfirm()
    expect(useGoalsStore().remove).toHaveBeenCalledWith('strategy-long')
  })
})
