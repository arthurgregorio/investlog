import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import ClassAllocationTable from './ClassAllocationTable.vue'
import { strategyAllocation } from '@/test/strategyFixtures'
import { setPhoneViewport } from '@/test/viewport'

function mountTable(allocation = strategyAllocation(), expandedClassId: string | null = null) {
  const wrapper = mount(ClassAllocationTable, {
    props: {
      allocation,
      expandedClassId,
      'onUpdate:expandedClassId': (value: string | null) =>
        wrapper.setProps({ expandedClassId: value }),
    },
  })
  return wrapper
}

function classRow(wrapper: ReturnType<typeof mountTable>, name: string) {
  return wrapper
    .findAll('[data-testid="allocation-class-row"]')
    .find((row) => row.get('[data-testid="open-holding"]').text() === name)!
}

describe('ClassAllocationTable', () => {
  it('shows each class against its target, with the drift tag and money to target', () => {
    const wrapper = mountTable()

    const brazil = classRow(wrapper, 'Ações Brasil')
    const abroad = classRow(wrapper, 'Exterior')
    expect(brazil.text()).toContain('3 ativos · 1 congelado')
    expect(brazil.text()).toContain('60%')
    expect(brazil.text()).toContain('50,00%')
    expect(brazil.find('[data-testid="drift-tag"]').text()).toBe('−10,0 pp')
    expect(brazil.find('[data-testid="drift-tag"]').classes()).toContain('is-info')
    expect(brazil.text()).toContain('R$ 100,00 abaixo')
    expect(abroad.text()).toContain('1 ativo')
    expect(abroad.find('[data-testid="drift-tag"]').classes()).toContain('is-warning')
    expect(abroad.text()).toContain('R$ 100,00 acima')
    expect(wrapper.find('[data-testid="allocation-total-row"]').text()).toContain('R$ 1.000,00')
  })

  it('expands and collapses a class from its name or its chevron', async () => {
    const wrapper = mountTable()

    await classRow(wrapper, 'Exterior').get('[data-testid="open-holding"]').trigger('click')
    expect(wrapper.emitted('update:expandedClassId')).toEqual([['class-abroad']])
    expect(classRow(wrapper, 'Exterior').classes()).toContain('is-current')

    await classRow(wrapper, 'Exterior')
      .get('[data-testid="expand-allocation-class"]')
      .trigger('click')
    expect(wrapper.emitted('update:expandedClassId')?.[1]).toEqual([null])
    expect(wrapper.emitted('update:expandedClassId')).toHaveLength(2)
  })

  it('expands a class from anywhere on its row', async () => {
    const wrapper = mountTable()

    await classRow(wrapper, 'Ações Brasil').get('[data-testid="class-drift-cell"]').trigger('click')
    expect(wrapper.emitted('update:expandedClassId')).toEqual([['class-brazil']])

    await wrapper.find('[data-testid="allocation-total-row"]').trigger('click')
    expect(wrapper.emitted('update:expandedClassId')).toHaveLength(1)
  })

  it('points to the classes tab when the strategy has no class', () => {
    const wrapper = mountTable(strategyAllocation({ classes: [] }))

    expect(wrapper.find('[data-testid="allocation-no-classes"]').exists()).toBe(true)
  })

  it('counts several frozen holdings in a class', () => {
    const allocation = strategyAllocation()
    allocation.classes[0].holdings.forEach((holding) => (holding.frozen = true))
    const wrapper = mountTable(allocation)

    expect(classRow(wrapper, 'Ações Brasil').text()).toContain('3 ativos · 3 congelados')
  })
})

describe('ClassAllocationTable on a phone', () => {
  it('stacks each class against its target and totals them without a header', async () => {
    setPhoneViewport(true)
    const wrapper = mountTable()

    expect(wrapper.find('thead').exists()).toBe(false)
    const row = classRow(wrapper, 'Ações Brasil')
    expect(row.findAll('td')).toHaveLength(3)
    expect(row.text()).toContain('3 ativos · 1 congelado')
    expect(row.text()).toContain('Meta 60% · Atual 50,00%')
    expect(row.text()).toContain('Para a meta: R$ 100,00 abaixo')
    expect(row.text()).toContain('R$ 500,00')
    expect(row.get('[data-testid="drift-tag"]').text()).toBe('−10,0 pp')
    const total = wrapper.get('[data-testid="allocation-total-row"]')
    expect(total.text()).toContain('Meta 100% · Atual 100%')
    expect(total.text()).toContain('R$ 1.000,00')
    expect(total.get('[data-testid="total-value-cell"]').attributes('colspan')).toBe('2')

    const chevron = row.get('[data-testid="expand-allocation-class"]')
    expect(chevron.attributes('aria-expanded')).toBe('false')
    await chevron.trigger('click')

    expect(chevron.attributes('aria-expanded')).toBe('true')
    expect(wrapper.emitted('update:expandedClassId')).toEqual([['class-brazil']])
  })
})
