import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import ClassAllocationDetail from './ClassAllocationDetail.vue'
import AllocationLegend from '@/components/charts/AllocationLegend.vue'
import DonutChart from '@/components/charts/DonutChart.vue'
import { classAllocation } from '@/test/strategyFixtures'
import { setPhoneViewport } from '@/test/viewport'

const DonutChartStub = {
  props: ['segments', 'size', 'thickness', 'spacing'],
  template: '<div class="donut-chart-stub"><slot /></div>',
}

function mountDetail(strategyClass = classAllocation()) {
  return mount(ClassAllocationDetail, {
    props: { strategyClass, currency: 'BRL' },
    global: { stubs: { DonutChart: DonutChartStub } },
  })
}

function holdingRowOf(wrapper: ReturnType<typeof mountDetail>, ticker: string) {
  return wrapper
    .findAll('[data-testid="allocation-holding-row"]')
    .find((row) => row.text().includes(ticker))!
}

describe('ClassAllocationDetail', () => {
  it('lists each holding against its target in the class', () => {
    const wrapper = mountDetail()

    expect(wrapper.find('[data-testid="chart-title"]').text()).toBe('Ações Brasil')
    expect(wrapper.find('[data-testid="sub-caption"]').text()).toContain('meta da classe 60%')
    const petrobras = holdingRowOf(wrapper, 'PETR4')
    const vale = holdingRowOf(wrapper, 'VALE3')
    expect(petrobras.text()).toContain('30,00%')
    expect(petrobras.text()).not.toContain('do restante')
    expect(petrobras.find('[data-testid="drift-tag"]').text()).toBe('+30,0 pp')
    expect(petrobras.text()).toContain('R$ 150,00 acima')
    expect(vale.text()).toContain('do restante')
    expect(vale.find('[data-testid="type-tag"]').text()).toBe('Ações')
    expect(holdingRowOf(wrapper, 'ITUB4').classes()).toContain('is-frozen')
  })

  it('switches to the read-only segment donut', async () => {
    const wrapper = mountDetail()

    await wrapper.find('[data-testid="class-lens-segment"]').trigger('click')

    expect(wrapper.find('[data-testid="sub-caption"]').text()).toContain('segmentos não têm meta')
    const segments = wrapper.findComponent(DonutChart).props('segments')
    expect(segments.map((segment: { color: string }) => segment.color)).toEqual([
      'var(--chart-1)',
      'var(--chart-2)',
      'var(--border-strong)',
    ])
    const legend = wrapper
      .findAll('[data-testid="allocation-legend-entry"]')
      .map((row) => row.text())
    expect(legend[0]).toContain('Energia')
    expect(legend[0]).toContain('1 investimento')
    expect(legend[0]).toContain('60,00%')
    expect(wrapper.text()).toContain('3 ativos')
  })

  it('groups the segments beyond the palette into Outros', async () => {
    const segments = Array.from({ length: 12 }, (_, index) => ({
      label: `Segmento ${index}`,
      value: 120 - index * 10,
      classPercentage: 8,
      strategyPercentage: 4,
    }))
    const wrapper = mountDetail(classAllocation({ segments }))

    await wrapper.find('[data-testid="class-lens-segment"]').trigger('click')

    const drawn = wrapper.findComponent(DonutChart).props('segments')
    expect(drawn).toHaveLength(11)
    expect(new Set(drawn.map((segment: { color: string }) => segment.color)).size).toBe(11)
    expect(drawn[10]).toEqual({ label: 'Outros', value: 30, color: 'var(--text-muted)' })
  })

  it('keeps a segment really named Outros apart from the grouped entry', async () => {
    const segments = Array.from({ length: 12 }, (_, index) => ({
      label: index === 0 ? 'Outros' : `Segmento ${index}`,
      value: 120 - index * 10,
      classPercentage: 8,
      strategyPercentage: 4,
    }))
    const wrapper = mountDetail(classAllocation({ segments }))

    await wrapper.find('[data-testid="class-lens-segment"]').trigger('click')

    const keys = wrapper
      .findComponent(AllocationLegend)
      .props('entries')
      .map((entry: { key: string }) => entry.key)
    expect(new Set(keys).size).toBe(11)
  })

  it('says so when the class has no holdings, in both lenses', async () => {
    const wrapper = mountDetail(classAllocation({ holdings: [], segments: [] }))

    expect(wrapper.find('[data-testid="class-allocation-empty"]').exists()).toBe(true)
    await wrapper.find('[data-testid="class-lens-segment"]').trigger('click')
    expect(wrapper.find('[data-testid="class-segments"]').text()).toContain(
      'Nenhum investimento nesta classe ainda.',
    )
  })
})

describe('ClassAllocationDetail on a phone', () => {
  it('stacks each holding with its wallet, target, current share and value', () => {
    setPhoneViewport(true)
    const wrapper = mountDetail()

    expect(wrapper.find('thead').exists()).toBe(false)
    const typed = holdingRowOf(wrapper, 'PETR4')
    const blank = holdingRowOf(wrapper, 'VALE3')
    expect(typed.findAll('td')).toHaveLength(2)
    expect(typed.text()).toContain('Meta 30,00%')
    expect(typed.text()).not.toContain('do restante')
    expect(typed.text()).toContain('R$ 150,00 acima')
    expect(typed.get('[data-testid="drift-tag"]').text()).toBe('+30,0 pp')
    expect(typed.get('[data-testid="phone-kind"] [data-testid="type-tag"]').text()).toBe('Energia')
    expect(blank.text()).toContain('do restante')
    expect(blank.text()).toContain('Atual 20,00%')
  })
})
