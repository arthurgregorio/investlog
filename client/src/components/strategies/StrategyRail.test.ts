import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import StrategyRail from './StrategyRail.vue'
import { goalListEntry } from '@/test/goalFixtures'
import { defaultStrategy, strategy } from '@/test/strategyFixtures'
import { setPhoneViewport } from '@/test/viewport'

describe('StrategyRail', () => {
  it('lists every strategy with its holding count and marks the selected one', async () => {
    const wrapper = mount(StrategyRail, {
      props: { strategies: [strategy(), defaultStrategy()], selectedId: 'strategy-long' },
    })

    const options = wrapper.findAll('[data-testid="rail-option"]')
    expect(options.map((option) => option.find('[data-testid="rail-name"]').text())).toEqual([
      'Longo prazo',
      'Sem estratégia',
    ])
    expect(options.map((option) => option.find('[data-testid="rail-holdings"]').text())).toEqual([
      '4 investimentos',
      '2 investimentos',
    ])
    expect(wrapper.find('progress').exists()).toBe(false)
    const railOption = (name: string) =>
      options.find((option) => option.get('[data-testid="rail-name"]').text() === name)!
    expect(railOption('Longo prazo').classes()).toContain('is-selected')
    expect(
      railOption('Sem estratégia').find('[data-testid="rail-dot"]').attributes('style'),
    ).toContain('var(--text-muted)')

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

describe('StrategyRail on a phone', () => {
  it('is a selector showing the current strategy and offering all of them', async () => {
    setPhoneViewport(true)
    const wrapper = mount(StrategyRail, {
      props: { strategies: [strategy(), defaultStrategy()], selectedId: 'strategy-long' },
    })

    const trigger = wrapper.get('[data-testid="strategy-select"]')
    expect(trigger.text()).toBe('Longo prazo')
    expect(trigger.attributes('aria-label')).toBe('Estratégia: Longo prazo')
    expect(wrapper.find('input[type="radio"]').exists()).toBe(false)
    const selected = wrapper.get('[data-testid="strategy-option-strategy-long"]')
    expect(selected.text()).toContain('4')
    expect(selected.classes()).toContain('has-text-weight-bold')
    const other = wrapper.get('[data-testid="strategy-option-strategy-default"]')
    expect(other.find('[data-testid="rail-dot"]').attributes('style')).toContain(
      'var(--text-muted)',
    )

    await other.trigger('click')

    expect(wrapper.emitted('select')).toEqual([['strategy-default']])
  })

  it('keeps the goal under the button and on its option', () => {
    setPhoneViewport(true)
    const wrapper = mount(StrategyRail, {
      props: {
        strategies: [strategy(), defaultStrategy()],
        selectedId: 'strategy-long',
        goals: [goalListEntry({ status: 'BEHIND', percentage: 40 })],
      },
    })

    const selected = wrapper.get('[data-testid="selected-goal"]')
    expect(selected.text()).toBe('Patrimônio40%')
    expect(selected.get('progress').classes()).toContain('is-warning')
    const option = wrapper.get('[data-testid="strategy-option-strategy-long"]')
    expect(option.get('[data-testid="rail-goal"]').text()).toBe('Patrimônio40%')
    const other = wrapper.get('[data-testid="strategy-option-strategy-default"]')
    expect(other.find('[data-testid="rail-goal"]').exists()).toBe(false)
  })

  it('has an empty button until a strategy is selected', () => {
    setPhoneViewport(true)
    const wrapper = mount(StrategyRail, { props: { strategies: [], selectedId: null } })

    expect(wrapper.get('[data-testid="strategy-select"]').text()).toBe('')
  })
})
