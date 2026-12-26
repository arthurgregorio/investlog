import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import GoalChart from './GoalChart.vue'
import { goalChartData } from '@/utils/goalSeries'
import { goalDetail } from '@/test/goalFixtures'
import { toDayNumber } from '@/utils/isoDate'

type ChartDataset = {
  label: string
  data: unknown[]
  pointRadius: number | ((context: { dataIndex: number }) => number)
  clip?: number
  backgroundColor: (context: { chart: object }) => unknown
}

type Tick = (value: number) => string

type ChartScale = { ticks: unknown[] }

type ChartConfig = {
  data: { datasets: ChartDataset[] }
  options: {
    scales: {
      x: { min: number; afterBuildTicks: (scale: ChartScale) => void; ticks: { callback: Tick } }
      y: { max: number; ticks: { callback: Tick } }
    }
    plugins: {
      tooltip: {
        filter: (item: { dataset: { label: string } }) => boolean
        callbacks: {
          title: (items: { parsed: { x: number } }[]) => string
          label: (item: { dataset: { label: string }; parsed: { y: number } }) => string
        }
      }
    }
  }
  plugins: {
    beforeDatasetsDraw: (chart: object) => void
    afterDatasetsDraw: (chart: object) => void
  }[]
}

const { instances, FakeChart } = vi.hoisted(() => {
  const instances: { config: ChartConfig; destroy: () => void }[] = []

  class FakeChart {
    static register = vi.fn()
    destroy = vi.fn()

    constructor(
      public canvas: HTMLCanvasElement,
      public config: ChartConfig,
    ) {
      instances.push(this)
    }
  }

  return { instances, FakeChart }
})

vi.mock('chart.js', () => ({
  Chart: FakeChart,
  Filler: {},
  LinearScale: {},
  LineController: {},
  LineElement: {},
  PointElement: {},
  Tooltip: {},
}))

beforeEach(() => {
  instances.length = 0
})

function mountChart(series = goalChartData(goalDetail(), 'real', 'recent')) {
  return mount(GoalChart, {
    props: { series, formatValue: (value: number) => `v${Math.round(value)}` },
    global: { plugins: [createTestingPinia()] },
  })
}

function context() {
  return {
    save: vi.fn(),
    restore: vi.fn(),
    beginPath: vi.fn(),
    moveTo: vi.fn(),
    lineTo: vi.fn(),
    stroke: vi.fn(),
    setLineDash: vi.fn(),
    fillText: vi.fn(),
    measureText: () => ({ width: 100 }),
    createLinearGradient: () => ({ addColorStop: vi.fn() }),
  }
}

describe('GoalChart', () => {
  it('draws the four lines over the asked range', () => {
    mountChart()
    const { data, options } = instances[0].config

    expect(data.datasets.map((dataset: ChartDataset) => dataset.label)).toEqual([
      'Realizado',
      'Planejado',
      'Projeção',
      'Objetivo',
    ])
    expect(options.scales.x.min).toBe(toDayNumber('2025-12-26'))
    expect(options.scales.y.max).toBeGreaterThan(500000)
    const projection = data.datasets[2]
    const radius = projection.pointRadius as (context: { dataIndex: number }) => number
    expect(radius({ dataIndex: projection.data.length - 1 })).toBe(4.5)
    expect(radius({ dataIndex: 0 })).toBe(0)
  })

  it('formats ticks and tooltips and leaves the target out of the tooltip', () => {
    mountChart()
    const { options } = instances[0].config
    const scale = { ticks: [] as unknown[] }
    options.scales.x.afterBuildTicks(scale)

    expect(scale.ticks).toHaveLength(6)
    expect(options.scales.x.ticks.callback(toDayNumber('2026-12-26'))).toBe('dez/26')
    expect(options.scales.y.ticks.callback(10)).toBe('v10')
    const { title, label } = options.plugins.tooltip.callbacks
    expect(title([{ parsed: { x: toDayNumber('2026-12-26') } }])).toBe('26/12/2026')
    expect(title([])).toBe('')
    expect(label({ dataset: { label: 'Realizado' }, parsed: { y: 5 } })).toBe('Realizado: v5')
    expect(options.plugins.tooltip.filter({ dataset: { label: 'Objetivo' } })).toBe(false)
  })

  it('fills under the realised line once the area is known', () => {
    mountChart()
    const actual = instances[0].config.data.datasets[0]

    expect(actual.backgroundColor({ chart: {} })).toBeUndefined()
    expect(
      actual.backgroundColor({ chart: { ctx: context(), chartArea: { top: 0, bottom: 1 } } }),
    ).toBeDefined()
  })

  it.each([
    [900, 'left'],
    [50, 'right'],
  ])('writes the target and the marker %i px from the edge', (distance, alignment) => {
    const startingToday = goalDetail({
      goal: { ...goalDetail().goal, startDate: '2026-12-26' },
      firstRecordDate: null,
    })
    mountChart(goalChartData(startingToday, 'real', 'recent'))
    const plugin = instances[0].config.plugins[0]
    const ctx = { ...context(), textAlign: '' }
    const chart = {
      ctx,
      chartArea: { left: 0, right: 1000, top: 0, bottom: 280 },
      scales: {
        x: { getPixelForValue: () => 1000 - distance },
        y: { ticks: [{ value: 0 }], getPixelForValue: () => 10 },
      },
    }

    plugin.beforeDatasetsDraw(chart)
    plugin.afterDatasetsDraw(chart)

    expect(ctx.fillText.mock.calls.map((call: unknown[]) => call[0])).toEqual([
      'objetivo',
      'objetivo criado hoje',
    ])
    expect(ctx.textAlign).toBe(alignment)
  })

  it.each([-1, 1])('leaves out a marker outside the range (%i day)', (side) => {
    const series = goalChartData(goalDetail(), 'real', 'recent')
    const x = side < 0 ? series.from - 1 : series.to + 1
    mountChart({ ...series, marker: { x, label: 'registros desde ontem' } })
    const ctx = context()

    instances[0].config.plugins[0].afterDatasetsDraw({
      ctx,
      chartArea: { left: 0, right: 1000, top: 0, bottom: 280 },
      scales: {
        x: { getPixelForValue: () => 0 },
        y: { ticks: [], getPixelForValue: () => 10 },
      },
    })

    expect(ctx.fillText.mock.calls.map((call: unknown[]) => call[0])).toEqual(['objetivo'])
  })

  it('labels each month once over a short range and keeps a lone point whole', () => {
    const series = goalChartData(goalDetail(), 'real', 'recent')
    mountChart({
      ...series,
      from: toDayNumber('2026-09-26'),
      to: toDayNumber('2026-12-26'),
      actual: [{ x: toDayNumber('2026-12-26'), y: 10 }],
    })
    const { data, options } = instances[0].config
    const scale = { ticks: [] as { value: number }[] }
    options.scales.x.afterBuildTicks(scale)

    expect(scale.ticks.map((tick) => options.scales.x.ticks.callback(tick.value))).toEqual([
      'set/26',
      'out/26',
      'nov/26',
      'dez/26',
    ])
    expect(data.datasets[0].clip).toBe(6)
  })

  it('redraws when the series changes and cleans up', async () => {
    const chart = mountChart()

    await chart.setProps({ series: goalChartData(goalDetail(), 'nominal', 'target') })
    expect(instances).toHaveLength(2)
    expect(instances[0].destroy).toHaveBeenCalled()

    chart.unmount()
    expect(instances[1].destroy).toHaveBeenCalled()
  })

  it('keeps a scale for a single record and for nothing to compare with', () => {
    const series = goalChartData(goalDetail(), 'real', 'recent')
    mountChart({ ...series, actual: [series.actual[0]], planned: [], projection: [] })
    mountChart({
      ...series,
      actual: [],
      planned: [],
      projection: [],
      target: { value: 0, label: 'objetivo' },
    })

    expect(instances[0].config.data.datasets[0].pointRadius).toBe(4)
    expect(instances[1].config.options.scales.y).toMatchObject({ min: 0, max: 0.1 })
  })
})
