import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import GoalsCard from './GoalsCard.vue'
import { goalListEntry } from '@/test/goalFixtures'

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
    expect(rows[0].text()).toContain('Longo prazo')
    expect(rows[0].text()).toContain('68%')
    expect(rows[0].find('.type-ic').attributes('style')).toContain('var(--chart-1)')
    expect(rows[0].find('.tag').text()).toBe('No ritmo')
    expect(rows[1].find('[data-testid="goal-outlook"]').text()).toContain('3,9 meses')
    expect(rows[1].find('.tag').exists()).toBe(false)
    expect(rows[1].find('progress').classes()).toContain('is-warning')

    await rows[1].find('button').trigger('click')
    expect(wrapper.emitted('view')).toEqual([['strategy-short']])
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

    expect(wrapper.find('.result-label').exists()).toBe(false)
    expect(wrapper.find('[data-testid="goal-outlook"]').text()).toBe('Completa')
  })
})
