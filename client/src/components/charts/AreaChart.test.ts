import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import { nextTick } from 'vue'
import { useAppearanceStore } from '@/stores/appearance'
import { fmt } from '@/composables/useFormat'
import { toDayNumber } from '@/utils/isoDate'
import AreaChart from './AreaChart.vue'

interface FakeChartInstance {
  canvas: HTMLCanvasElement
  config: AreaChartConfig
  update: ReturnType<typeof vi.fn>
  destroy: ReturnType<typeof vi.fn>
}

interface TickOptions {
  count: number
  color: string
  callback: (value: number | string) => string
}

interface AreaChartConfig {
  type: string
  data: { labels: number[]; datasets: DatasetConfig[] }
  options: {
    plugins: {
      legend: { display: boolean }
      tooltip: {
        callbacks: {
          title: (items: { parsed: { x: number } }[]) => string
          label: (context: { parsed: { y: number } }) => string
        }
      }
    }
    scales: {
      y: { display: boolean; stacked: boolean; min: number; max: number; ticks: TickOptions }
      x: XScaleConfig
    }
  }
  plugins: GridPlugin[]
}

interface XScaleConfig {
  type: string
  bounds: string
  min?: number
  max?: number
  ticks: { color: string; callback: (value: number) => string }
  afterBuildTicks: (scale: { ticks: { value: number }[] }) => void
}

interface DatasetConfig {
  cubicInterpolationMode: string
  tension?: number
  data: number[]
  borderColor: string
  fill: boolean | string
  backgroundColor: (context: ChartContext) => CanvasGradient | undefined
  pointRadius: (context: { dataIndex: number }) => number
  pointBackgroundColor: () => string
  pointBorderColor: () => string
}

interface ChartContext {
  chart: { ctx: FakeGradientContext; chartArea?: { top: number; bottom: number } }
}

interface FakeGradientContext {
  createLinearGradient: (x0: number, y0: number, x1: number, y1: number) => FakeGradient
}

interface FakeGradient {
  addColorStop: ReturnType<typeof vi.fn>
}

interface GridPlugin {
  id: string
  beforeDraw: (chartInstance: unknown) => void
}

const fakeCharts = vi.hoisted(() => [] as FakeChartInstance[])

vi.mock('chart.js', () => {
  class FakeChart {
    static register = vi.fn()
    update = vi.fn()
    destroy = vi.fn()
    constructor(
      public canvas: HTMLCanvasElement,
      public config: AreaChartConfig,
    ) {
      fakeCharts.push(this)
    }
  }
  return {
    Chart: FakeChart,
    Filler: {},
    LinearScale: {},
    LineController: {},
    LineElement: {},
    PointElement: {},
    Tooltip: {},
  }
})

const LIGHT_THEME = {
  '--chart-grid': '#e6e7e9',
  '--text-muted': '#667382',
  '--surface': '#ffffff',
}

const DARK_THEME = {
  '--chart-grid': '#2c3a4d',
  '--text-muted': '#9aa5b4',
  '--surface': '#182433',
}

function applyTheme(name: 'light' | 'dark') {
  document.documentElement.dataset.theme = name
  const variables = name === 'light' ? LIGHT_THEME : DARK_THEME
  for (const [variable, value] of Object.entries(variables)) {
    document.documentElement.style.setProperty(variable, value)
  }
}

const THREE_DAYS = ['2026-09-18', '2026-09-19', '2026-09-20']

function mountChart(props: Record<string, unknown> = {}) {
  const wrapper = mount(AreaChart, {
    props: { data: [10, 20, 30], dates: THREE_DAYS, ...props },
    global: { plugins: [createTestingPinia({ stubActions: false })] },
  })
  return wrapper
}

function latestChart() {
  return fakeCharts[fakeCharts.length - 1]
}

function yRange() {
  const { min, max } = latestChart().config.options.scales.y
  return { lo: min, hi: max }
}

const compactMoney = (value: number) => fmt.money(value, 'BRL', { compact: true })
const fullMoney = (value: number) => fmt.money(value, 'BRL')

function mountMoneyChart(data: number[]) {
  return mountChart({
    data,
    dates: data.map((_, index) => `2026-09-${String(index + 1).padStart(2, '0')}`),
    fmtY: compactMoney,
    formatFullValue: fullMoney,
  })
}

function yTickValues() {
  const { min, max, ticks } = latestChart().config.options.scales.y
  return Array.from(
    { length: ticks.count },
    (_, index) => min + ((max - min) * index) / (ticks.count - 1),
  )
}

function yLabels() {
  return yTickValues().map((value) => latestChart().config.options.scales.y.ticks.callback(value))
}

function tooltipLabel(value: number) {
  return latestChart().config.options.plugins.tooltip.callbacks.label({ parsed: { y: value } })
}

function xTicks() {
  const { afterBuildTicks, ticks } = latestChart().config.options.scales.x
  const scale = { ticks: [] as { value: number }[] }
  afterBuildTicks(scale)
  return {
    days: scale.ticks.map((tick) => tick.value),
    labels: scale.ticks.map((tick) => ticks.callback(tick.value)),
  }
}

function fakeDrawingContext() {
  return {
    save: vi.fn(),
    restore: vi.fn(),
    beginPath: vi.fn(),
    moveTo: vi.fn(),
    lineTo: vi.fn(),
    stroke: vi.fn(),
    setLineDash: vi.fn(),
    strokeStyle: '',
    lineWidth: 0,
  }
}

function fakeChartInstance(ticks: number[], withYScale = true) {
  const context = fakeDrawingContext()
  const chartInstance = {
    ctx: context,
    chartArea: { left: 12, right: 480, top: 8, bottom: 220 },
    scales: withYScale
      ? {
          y: {
            ticks: ticks.map((value) => ({ value })),
            getPixelForValue: (value: number) => 200 - value,
          },
        }
      : {},
  }
  return { chartInstance, context }
}

describe('AreaChart', () => {
  beforeEach(() => {
    fakeCharts.length = 0
    applyTheme('light')
  })

  afterEach(() => {
    document.documentElement.removeAttribute('style')
    document.documentElement.removeAttribute('data-theme')
  })

  describe('chart creation', () => {
    it('builds one line chart on mount with the data, days and line color', () => {
      const dates = ['2026-09-01', '2026-09-08', '2026-09-09']
      mountChart({ data: [5, 10, 15], dates, color: '#2fb344' })

      expect(fakeCharts).toHaveLength(1)
      const { config, canvas } = latestChart()
      expect(canvas).toBeInstanceOf(HTMLCanvasElement)
      expect(config.type).toBe('line')
      expect(config.data.labels).toEqual(dates.map(toDayNumber))
      expect(config.data.datasets[0].data).toEqual([5, 10, 15])
      expect(config.data.datasets[0].borderColor).toBe('#2fb344')
    })

    it('sizes the wrapper to the height prop', () => {
      const wrapper = mountChart({ height: 320 })

      expect(wrapper.attributes('style')).toContain('height: 320px')
    })

    it('hides the legend and registers the dashed grid plugin', () => {
      mountChart()

      const { config } = latestChart()
      expect(config.options.plugins.legend.display).toBe(false)
      expect(config.plugins.map((plugin) => plugin.id)).toEqual(['dashedYGrid'])
    })

    it('resolves a CSS variable line color through the active theme', () => {
      document.documentElement.style.setProperty('--line-color', '#abcdef')

      mountChart({ color: 'var(--line-color)' })

      expect(latestChart().config.data.datasets[0].borderColor).toBe('#abcdef')
    })
  })

  describe('y range', () => {
    it('pads an ordinary series above and below its extremes', () => {
      mountChart({ data: [10, 20] })

      const { lo, hi } = yRange()
      expect(lo).toBeCloseTo(8.5)
      expect(hi).toBeCloseTo(21.5)
    })

    it('never pads a non-negative series below zero', () => {
      mountChart({ data: [1, 100] })

      const { lo, hi } = yRange()
      expect(lo).toBe(0)
      expect(hi).toBeGreaterThan(100)
    })

    it('opens a non-zero range around a flat series', () => {
      mountChart({ data: [100, 100, 100] })

      const { lo, hi } = yRange()
      expect(lo).toBeLessThan(100)
      expect(hi).toBeGreaterThan(100)
      expect(hi - lo).toBeGreaterThan(0)
    })

    it('opens a non-zero range around a single point', () => {
      mountChart({ data: [50] })

      const { lo, hi } = yRange()
      expect(lo).toBeLessThan(50)
      expect(hi).toBeGreaterThan(50)
    })

    it('extends below the minimum when the series spans zero', () => {
      mountChart({ data: [-10, 10] })

      const { lo, hi } = yRange()
      expect(lo).toBeCloseTo(-13)
      expect(hi).toBeCloseTo(13)
    })

    it('extends below zero for an all-negative series', () => {
      mountChart({ data: [-50, -20] })

      const { lo, hi } = yRange()
      expect(lo).toBeLessThan(-50)
      expect(hi).toBeGreaterThan(-20)
    })

    it('still builds a chart for an empty series', () => {
      mountChart({ data: [] })

      expect(fakeCharts).toHaveLength(1)
      expect(latestChart().config.data.datasets[0].data).toEqual([])
    })
  })

  describe('flat series', () => {
    it.each([
      { history: 'a single day', data: [4012.5], lo: 3811.875, hi: 4213.125 },
      { history: 'a flat history', data: [4012.5, 4012.5], lo: 3811.875, hi: 4213.125 },
      { history: 'a one cent move', data: [4012.5, 4012.51], lo: 3811.8745, hi: 4213.1355 },
      { history: 'an empty wallet', data: [0, 0], lo: 0, hi: 1 },
      { history: 'a few flat cents', data: [0.5, 0.5], lo: 0, hi: 1.5 },
      { history: 'a flat negative history', data: [-100, -100], lo: -105, hi: -95 },
    ])('gives $history an axis proportional to its value', ({ data, lo, hi }) => {
      mountMoneyChart(data)

      expect(yRange().lo).toBeCloseTo(lo)
      expect(yRange().hi).toBeCloseTo(hi)
      expect(new Set(yLabels()).size).toBe(5)
    })

    it('keeps the padding of a history that moved by a few cents or more', () => {
      mountMoneyChart([100, 100.04])

      expect(yRange().lo).toBeCloseTo(99.994)
      expect(yRange().hi).toBeCloseTo(100.046)
    })
  })

  describe('value axis labels', () => {
    it.each([
      { history: 'a nearly flat one in the thousands', data: [4012.5, 4013.1] },
      { history: 'a nearly flat one in the millions', data: [1234567.89, 1234601.2] },
      { history: 'a flat one in the millions', data: [1234567.89] },
    ])('writes the values in full for $history', ({ data }) => {
      mountMoneyChart(data)

      expect(yLabels()).toEqual(yTickValues().map(fullMoney))
      expect(new Set(yLabels()).size).toBe(5)
      expect(tooltipLabel(data[0])).toBe(fullMoney(data[0]))
    })

    it('keeps the compact labels when all of them differ', () => {
      mountMoneyChart([3000, 6000])

      expect(yLabels()).toEqual(['R$ 2,5k', 'R$ 3,5k', 'R$ 4,5k', 'R$ 5,5k', 'R$ 6,5k'])
      expect(tooltipLabel(4012.5)).toBe('R$ 4,0k')
    })

    it('chooses the labels again when the data changes', async () => {
      const wrapper = mountMoneyChart([4012.5, 4013.1])

      await wrapper.setProps({ data: [3000, 6000] })

      expect(tooltipLabel(4012.5)).toBe('R$ 4,0k')
    })

    it('keeps the only formatter it has when the labels repeat', () => {
      mountChart({ data: [4012.5, 4013.1], fmtY: compactMoney })

      expect(tooltipLabel(4012.5)).toBe('R$ 4,0k')
    })
  })

  describe('axis wiring', () => {
    it('shows the y axis only when the grid is enabled', () => {
      mountChart({ showGrid: false })

      expect(latestChart().config.options.scales.y.display).toBe(false)
    })

    it('formats y ticks and tooltip values through the fmtY prop', () => {
      const fmtY = vi.fn((value: number) => `R$ ${value}`)
      mountChart({ fmtY })

      const { options } = latestChart().config
      expect(options.scales.y.ticks.callback(1500)).toBe('R$ 1500')
      expect(options.scales.y.ticks.callback('0')).toBe('R$ 0')
      expect(options.scales.y.ticks.callback(-250)).toBe('R$ -250')
      expect(options.plugins.tooltip.callbacks.label({ parsed: { y: 42 } })).toBe('R$ 42')
      expect(fmtY).toHaveBeenCalledWith(1500)
      expect(fmtY).toHaveBeenCalledWith(0)
      expect(fmtY).toHaveBeenCalledWith(-250)
    })

    it('stringifies tick values when no formatter is given', () => {
      mountChart()

      expect(latestChart().config.options.scales.y.ticks.callback(1200)).toBe('1200')
    })

    it('asks for five y ticks', () => {
      mountChart()

      expect(latestChart().config.options.scales.y.ticks.count).toBe(5)
    })
  })

  describe('date axis', () => {
    it('is linear over the recorded days, leaving its ends for Chart.js to draw unclipped', () => {
      mountChart()

      const { x } = latestChart().config.options.scales
      expect(x.type).toBe('linear')
      expect(x.bounds).toBe('data')
      expect(x.min).toBeUndefined()
      expect(x.max).toBeUndefined()
    })

    it('labels a long history with at most six evenly spaced dates', () => {
      mountChart({ data: [1, 2, 3], dates: ['2024-01-01', '2025-09-30', '2025-10-31'] })

      const { days, labels } = xTicks()
      expect(labels).toEqual(['01/01/2024', '14/05/2024', '25/09/2024', '06/02/2025', '20/06/2025'])
      expect(new Set(days.slice(1).map((day, index) => day - days[index])).size).toBe(1)
    })

    it.each([
      { dates: ['2026-09-18'], labels: ['18/09/2026'] },
      { dates: ['2026-09-18', '2026-09-19'], labels: ['18/09/2026', '19/09/2026'] },
      {
        dates: ['2026-09-18', '2026-09-24'],
        labels: ['18/09/2026', '20/09/2026', '22/09/2026', '24/09/2026'],
      },
      { dates: [], labels: [] },
    ])('labels whole days only, never twice, for $dates', ({ dates, labels }) => {
      mountChart({ data: dates.map(() => 10), dates })

      expect(xTicks().labels).toEqual(labels)
    })

    it('titles the tooltip with the date of the hovered day', () => {
      mountChart()

      const { title } = latestChart().config.options.plugins.tooltip.callbacks
      expect(title([{ parsed: { x: toDayNumber('2026-09-19') } }])).toBe('19/09/2026')
    })

    it('keeps the line within the recorded values between unevenly spaced days', () => {
      mountChart({ stackedData: [1, 2, 3] })

      for (const dataset of latestChart().config.data.datasets) {
        expect(dataset.cubicInterpolationMode).toBe('monotone')
        expect(dataset.tension).toBeUndefined()
      }
    })
  })

  describe('dataset callbacks', () => {
    it('marks only the last point with a visible dot', () => {
      mountChart({ data: [1, 2, 3] })

      const { pointRadius } = latestChart().config.data.datasets[0]
      expect(pointRadius({ dataIndex: 0 })).toBe(0)
      expect(pointRadius({ dataIndex: 1 })).toBe(0)
      expect(pointRadius({ dataIndex: 2 })).toBe(4.5)
    })

    it('outlines the dot with the surface color and fills it with the line color', () => {
      mountChart({ color: '#2fb344' })

      const dataset = latestChart().config.data.datasets[0]
      expect(dataset.pointBackgroundColor()).toBe('#2fb344')
      expect(dataset.pointBorderColor()).toBe(LIGHT_THEME['--surface'])
    })

    it('fades the area from the line color to transparent once the chart area exists', () => {
      mountChart({ color: '#2fb344' })

      const { backgroundColor } = latestChart().config.data.datasets[0]
      const gradient = { addColorStop: vi.fn() }
      const createLinearGradient = vi.fn(() => gradient)

      const result = backgroundColor({
        chart: { ctx: { createLinearGradient }, chartArea: { top: 8, bottom: 220 } },
      })

      expect(createLinearGradient).toHaveBeenCalledWith(0, 8, 0, 220)
      expect(gradient.addColorStop).toHaveBeenNthCalledWith(1, 0, 'rgba(47, 179, 68, 0.22)')
      expect(gradient.addColorStop).toHaveBeenNthCalledWith(2, 1, 'rgba(47, 179, 68, 0)')
      expect(result).toBe(gradient)
    })

    it('returns no fill before the chart area is laid out', () => {
      mountChart()

      const { backgroundColor } = latestChart().config.data.datasets[0]
      const createLinearGradient = vi.fn()

      const result = backgroundColor({ chart: { ctx: { createLinearGradient } } })

      expect(result).toBeUndefined()
      expect(createLinearGradient).not.toHaveBeenCalled()
    })
  })

  describe('dashed grid plugin', () => {
    it('strokes one dashed horizontal line per y tick across the chart area', () => {
      mountChart()
      const [plugin] = latestChart().config.plugins
      const { chartInstance, context } = fakeChartInstance([0, 50, 100])

      plugin.beforeDraw(chartInstance)

      expect(context.save).toHaveBeenCalledTimes(1)
      expect(context.setLineDash).toHaveBeenCalledWith([2, 4])
      expect(context.strokeStyle).toBe(LIGHT_THEME['--chart-grid'])
      expect(context.lineWidth).toBe(1)
      expect(context.moveTo.mock.calls).toEqual([
        [12, 200],
        [12, 150],
        [12, 100],
      ])
      expect(context.lineTo.mock.calls).toEqual([
        [480, 200],
        [480, 150],
        [480, 100],
      ])
      expect(context.stroke).toHaveBeenCalledTimes(3)
      expect(context.restore).toHaveBeenCalledTimes(1)
    })

    it('draws nothing when the grid is disabled', () => {
      mountChart({ showGrid: false })
      const [plugin] = latestChart().config.plugins
      const { chartInstance, context } = fakeChartInstance([0, 50, 100])

      plugin.beforeDraw(chartInstance)

      expect(context.save).not.toHaveBeenCalled()
      expect(context.stroke).not.toHaveBeenCalled()
    })

    it('draws nothing when the chart has no y scale yet', () => {
      mountChart()
      const [plugin] = latestChart().config.plugins
      const { chartInstance, context } = fakeChartInstance([], false)

      plugin.beforeDraw(chartInstance)

      expect(context.save).not.toHaveBeenCalled()
      expect(context.stroke).not.toHaveBeenCalled()
    })
  })

  describe('theming', () => {
    it('resolves different colors under the light and the dark theme', () => {
      mountChart()
      const lightChart = latestChart()
      const [lightPlugin] = lightChart.config.plugins
      const light = fakeChartInstance([0])
      lightPlugin.beforeDraw(light.chartInstance)

      applyTheme('dark')
      mountChart()
      const darkChart = latestChart()
      const [darkPlugin] = darkChart.config.plugins
      const dark = fakeChartInstance([0])
      darkPlugin.beforeDraw(dark.chartInstance)

      expect(lightChart.config.options.scales.y.ticks.color).toBe(LIGHT_THEME['--text-muted'])
      expect(darkChart.config.options.scales.y.ticks.color).toBe(DARK_THEME['--text-muted'])
      expect(light.context.strokeStyle).toBe(LIGHT_THEME['--chart-grid'])
      expect(dark.context.strokeStyle).toBe(DARK_THEME['--chart-grid'])
      expect(lightChart.config.data.datasets[0].pointBorderColor()).not.toBe(
        darkChart.config.data.datasets[0].pointBorderColor(),
      )
    })

    it('rebuilds the chart with the new theme colors when the appearance changes', async () => {
      mountChart()
      const firstChart = latestChart()
      expect(firstChart.config.options.scales.x.ticks.color).toBe(LIGHT_THEME['--text-muted'])

      applyTheme('dark')
      useAppearanceStore().dark = true
      await nextTick()

      expect(firstChart.destroy).toHaveBeenCalledTimes(1)
      expect(fakeCharts).toHaveLength(2)
      expect(latestChart().config.options.scales.x.ticks.color).toBe(DARK_THEME['--text-muted'])
      expect(latestChart().config.options.scales.y.ticks.color).toBe(DARK_THEME['--text-muted'])
    })

    it('rebuilds the chart when the accent changes', async () => {
      mountChart()

      useAppearanceStore().accent = 'indigo'
      await nextTick()

      expect(fakeCharts).toHaveLength(2)
    })
  })

  describe('lifecycle', () => {
    it('replaces the chart instead of stacking a second one when the data changes', async () => {
      const wrapper = mountChart({ data: [10, 20, 30] })
      const firstChart = latestChart()

      await wrapper.setProps({ data: [40, 50, 60] })

      expect(firstChart.destroy).toHaveBeenCalledTimes(1)
      expect(fakeCharts).toHaveLength(2)
      expect(latestChart().config.data.datasets[0].data).toEqual([40, 50, 60])
      expect(latestChart().destroy).not.toHaveBeenCalled()
    })

    it('picks up a new range and a new line color on prop changes', async () => {
      const wrapper = mountChart({ data: [10, 20], color: '#2fb344' })

      await wrapper.setProps({ data: [100, 200], color: '#d63939' })

      expect(yRange().hi).toBeGreaterThan(200)
      expect(latestChart().config.data.datasets[0].borderColor).toBe('#d63939')
    })

    it('rebuilds when the grid visibility or the dates change', async () => {
      const wrapper = mountChart()

      await wrapper.setProps({ showGrid: false })
      const laterDays = ['2026-10-01', '2026-10-02', '2026-10-03']
      await wrapper.setProps({ dates: laterDays })

      expect(fakeCharts).toHaveLength(3)
      expect(latestChart().config.options.scales.y.display).toBe(false)
      expect(latestChart().config.data.labels).toEqual(laterDays.map(toDayNumber))
    })

    it('rebuilds when the stacked series or its color change', async () => {
      const wrapper = mountChart({ stackedData: [1, 1, 1] })

      await wrapper.setProps({ stackedData: [2, 2, 2] })
      await wrapper.setProps({ stackedColor: '#d63939' })

      expect(fakeCharts).toHaveLength(3)
      expect(latestChart().config.data.datasets[1].data).toEqual([2, 2, 2])
      expect(latestChart().config.data.datasets[1].borderColor).toBe('#d63939')
    })

    it('destroys the chart on unmount', () => {
      const wrapper = mountChart()
      const chart = latestChart()

      wrapper.unmount()

      expect(chart.destroy).toHaveBeenCalledTimes(1)
      expect(fakeCharts).toHaveLength(1)
    })
  })

  describe('stacked series', () => {
    it('draws one unstacked area filled to the origin when no stacked series is given', () => {
      mountChart({ data: [1, 2, 3] })

      const { datasets } = latestChart().config.data
      expect(datasets).toHaveLength(1)
      expect(datasets[0].fill).toBe(true)
      expect(latestChart().config.options.scales.y.stacked).toBe(false)
    })

    it('stacks the second series on the first with its own color and fill', () => {
      mountChart({ data: [10, 20, 30], stackedData: [0, 5, 10], stackedColor: '#d63939' })

      const { datasets } = latestChart().config.data
      expect(datasets.map((dataset) => dataset.data)).toEqual([
        [10, 20, 30],
        [0, 5, 10],
      ])
      expect(datasets.map((dataset) => dataset.fill)).toEqual(['origin', '-1'])
      expect(datasets[1].borderColor).toBe('#d63939')
      expect(datasets[1].pointBackgroundColor()).toBe('#d63939')
      expect(datasets[1].pointRadius({ dataIndex: 2 })).toBe(4.5)
      expect(latestChart().config.options.scales.y.stacked).toBe(true)
    })

    it('ranges the y axis over the stacked totals', () => {
      mountChart({ data: [10, 20, 30], stackedData: [0, 5, 10] })

      expect(yRange()).toEqual({ lo: 5.5, hi: 44.5 })
    })

    it('treats a missing stacked point as zero', () => {
      mountChart({ data: [10, 20, 30], stackedData: [0, 5] })

      expect(yRange().hi).toBe(33)
    })
  })
})
