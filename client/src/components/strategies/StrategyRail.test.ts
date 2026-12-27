import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import StrategyRail from './StrategyRail.vue'
import { goalListEntry } from '@/test/goalFixtures'
import { defaultStrategy, strategy } from '@/test/strategyFixtures'

describe('StrategyRail', () => {
  it('lists every strategy with its holding count and marks the selected one', async () => {
    const wrapper = mount(StrategyRail, {
      props: { strategies: [strategy(), defaultStrategy()], selectedId: 'strategy-long' },
    })

    const options = wrapper.findAll('.rail-option')
    expect(options.map((option) => option.find('.rail-label > .is-block').text())).toEqual([
      'Longo prazo',
      'Sem estratégia',
    ])
    expect(options.map((option) => option.find('[data-testid="rail-holdings"]').text())).toEqual([
      '4 investimentos',
      '2 investimentos',
    ])
    expect(wrapper.find('progress').exists()).toBe(false)
    expect(options[0].classes()).toContain('is-selected')
    expect(options[1].find('.rail-dot').attributes('style')).toContain('var(--text-muted)')

    await wrapper.find('[data-testid="strategy-strategy-default"]').trigger('change')
    expect(wrapper.emitted('select')).toEqual([['strategy-default']])
  })

  it.each([
    ['AHEAD', 'is-primary'],
    ['ON_TRACK', 'is-primary'],
    ['REACHED', 'is-primary'],
    ['NONE', 'is-primary'],
    ['BEHIND', 'is-warning'],
    ['UNREACHABLE', 'is-warning'],
    ['MISSING', 'is-warning'],
  ] as const)('draws the bar of a %s goal as %s', (status, color) => {
    const wrapper = mount(StrategyRail, {
      props: {
        strategies: [strategy()],
        selectedId: null,
        goals: [goalListEntry({ status, percentage: 130 })],
      },
    })

    expect(wrapper.find('[data-testid="rail-goal"]').text()).toBe('Patrimônio130%')
    expect(wrapper.find('progress').classes()).toContain(color)
    expect(wrapper.find('progress').attributes('value')).toBe('100')
  })
})
