import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import GoalsCard from './GoalsCard.vue'
import { goalListEntry } from '@/test/goalFixtures'
import { buttonByText } from '@/test/queries'

describe('GoalsCard', () => {
  it('shows a row per goal and opens its tab', async () => {
    const wrapper = mount(GoalsCard, {
      props: {
        rows: [
          { goal: goalListEntry(), name: 'Longo prazo', color: 'var(--chart-1)' },
          {
            goal: goalListEntry({
              strategyId: 'strategy-short',
              type: 'EMERGENCY_RESERVE',
              status: 'MISSING',
              coveredMonths: 8.1,
              coverageMonths: 12,
              missingMonths: 3.9,
              percentage: 67,
            }),
            name: 'Reserva de emergência',
            color: 'var(--chart-2)',
          },
        ],
      },
    })

    const rows = wrapper.findAll('[data-testid="goal-row"]')
    expect(rows).toHaveLength(2)
    const goalRow = (name: string) =>
      rows.find((row) => row.get('[data-testid="type-name"]').text() === name)!
    const longTerm = goalRow('Longo prazo')
    const reserve = goalRow('Reserva de emergência')
    expect(longTerm.text()).toContain('Longo prazo')
    expect(longTerm.text()).toContain('68%')
    expect(longTerm.find('[data-testid="type-icon"]').attributes('style')).toContain(
      'var(--chart-1)',
    )
    expect(longTerm.find('[data-testid="outlook-tag"]').text()).toBe('No ritmo')
    expect(reserve.find('[data-testid="goal-outlook"]').text()).toContain('3,9 meses')
    expect(reserve.find('[data-testid="outlook-tag"]').exists()).toBe(false)
    expect(reserve.find('progress').classes()).toContain('is-warning')

    await buttonByText(reserve, 'Ver').trigger('click')
    expect(wrapper.emitted('view')).toEqual([['strategy-short']])
  })

  it('drops the bottom margin reset on the last row only', () => {
    const wrapper = mount(GoalsCard, {
      props: {
        rows: ['first', 'middle', 'last'].map((strategyId) => ({
          goal: goalListEntry({ strategyId }),
          name: strategyId,
          color: 'var(--chart-1)',
        })),
      },
    })

    const marginReset = wrapper
      .findAll('[data-testid="goal-row"] > .columns')
      .map((columns) => columns.classes().includes('mb-0'))

    expect(marginReset).toEqual([true, true, false])
  })

  it('leaves the outlook label out of a complete reserve', () => {
    const wrapper = mount(GoalsCard, {
      props: {
        rows: [
          {
            goal: goalListEntry({ type: 'EMERGENCY_RESERVE', status: 'REACHED' }),
            name: 'Reserva',
            color: 'var(--chart-1)',
          },
        ],
      },
    })

    expect(wrapper.find('[data-testid="result-label"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="goal-outlook"]').text()).toBe('Completa')
  })
})
