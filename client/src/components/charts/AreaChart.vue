<script setup lang="ts">
/* Smooth area + line chart, rendered via Chart.js. Canvas sizes to real backing-store
   pixels (no SVG viewBox stretch), so axis-label glyphs are never non-uniformly scaled —
   that distortion is what made "US$" render as "JS$" in the previous SVG implementation. */
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { ChartOptions, Plugin, ScriptableContext } from 'chart.js'
import {
  Chart,
  Filler,
  LinearScale,
  LineController,
  LineElement,
  PointElement,
  Tooltip,
} from 'chart.js'
import { hexToRgba, resolveColor, useChartThemeSync } from '@/composables/useChartTheme'
import { fmt } from '@/composables/useFormat'
import { fromDayNumber, toDayNumber } from '@/utils/isoDate'

Chart.register(LineController, LineElement, PointElement, LinearScale, Filler, Tooltip)

const MAX_X_LABELS = 6
const Y_TICK_COUNT = 5
const SMALLEST_SPREAD = 0.04
const FLAT_PADDING_SHARE = 0.05

const props = withDefaults(
  defineProps<{
    data: number[]
    dates: string[]
    stackedData?: number[]
    color?: string
    stackedColor?: string
    height?: number
    showGrid?: boolean
    fmtY?: (v: number) => string
    formatFullValue?: (value: number) => string
  }>(),
  {
    stackedData: undefined,
    color: 'var(--primary)',
    stackedColor: 'var(--chart-6)',
    height: 240,
    showGrid: true,
    fmtY: (v: number) => String(v),
    formatFullValue: undefined,
  },
)

const canvasElement = ref<HTMLCanvasElement | null>(null)
let chart: Chart<'line'> | null = null

let lineColor = resolveColor(props.color)
let stackedLineColor = resolveColor(props.stackedColor)
let gridColor = resolveColor('var(--chart-grid)')
let textMutedColor = resolveColor('var(--text-muted)')
let surfaceColor = resolveColor('var(--surface)')

function refreshResolvedColors() {
  lineColor = resolveColor(props.color)
  stackedLineColor = resolveColor(props.stackedColor)
  gridColor = resolveColor('var(--chart-grid)')
  textMutedColor = resolveColor('var(--text-muted)')
  surfaceColor = resolveColor('var(--surface)')
}

function computeYRange(data: number[]) {
  const min = Math.min(...data)
  const max = Math.max(...data)
  const spread = max - min
  const pad =
    spread < SMALLEST_SPREAD ? Math.max(Math.abs(max) * FLAT_PADDING_SHARE, 1) : spread * 0.15
  const lo = min >= 0 ? Math.max(0, min - pad) : min - pad
  const hi = max + pad
  return { lo, hi }
}

function chooseValueFormat(lo: number, hi: number) {
  const step = (hi - lo) / (Y_TICK_COUNT - 1)
  const labels = Array.from({ length: Y_TICK_COUNT }, (_, index) => props.fmtY(lo + step * index))
  const repeats = new Set(labels).size < labels.length
  return repeats && props.formatFullValue ? props.formatFullValue : props.fmtY
}

function formatDay(dayNumber: number) {
  return fmt.date(fromDayNumber(dayNumber))
}

function labelledDays(days: number[]) {
  if (!days.length) return []
  const first = days[0]
  const span = days[days.length - 1] - first
  const step = Math.max(1, Math.ceil(span / (MAX_X_LABELS - 1)))
  return Array.from({ length: Math.floor(span / step) + 1 }, (_, index) => first + index * step)
}

// Chart.js v4 dropped the ability to dash the gridlines crossing the chart area
// (GridLineOptions has no dash option; BorderOptions.dash only dashes the single
// axis-edge border line) — draw the dashed Y-gridlines ourselves instead.
const dashedYGridPlugin: Plugin<'line'> = {
  id: 'dashedYGrid',
  beforeDraw(chartInstance) {
    if (!props.showGrid) return
    const yScale = chartInstance.scales.y
    if (!yScale) return
    const { ctx, chartArea } = chartInstance
    ctx.save()
    ctx.strokeStyle = gridColor
    ctx.lineWidth = 1
    ctx.setLineDash([2, 4])
    for (const tick of yScale.ticks) {
      const y = yScale.getPixelForValue(tick.value)
      ctx.beginPath()
      ctx.moveTo(chartArea.left, y)
      ctx.lineTo(chartArea.right, y)
      ctx.stroke()
    }
    ctx.restore()
  },
}

function buildOptions(
  days: number[],
  lo: number,
  hi: number,
  stacked: boolean,
): ChartOptions<'line'> {
  const formatValue = chooseValueFormat(lo, hi)
  return {
    responsive: true,
    maintainAspectRatio: false,
    animation: false,
    interaction: { mode: 'index', intersect: false },
    plugins: {
      legend: { display: false },
      tooltip: {
        callbacks: {
          title: (items) => formatDay(Number(items[0].parsed.x)),
          label: (context) => formatValue(Number(context.parsed.y)),
        },
      },
    },
    scales: {
      y: {
        type: 'linear',
        stacked,
        display: props.showGrid,
        min: lo,
        max: hi,
        grid: { display: false },
        border: { display: false },
        ticks: {
          count: Y_TICK_COUNT,
          callback: (value) => formatValue(Number(value)),
          color: textMutedColor,
          font: { size: 12 },
        },
      },
      x: {
        type: 'linear',
        bounds: 'data',
        grid: { display: false },
        border: { display: false },
        afterBuildTicks: (scale) => {
          scale.ticks = labelledDays(days).map((value) => ({ value }))
        },
        ticks: {
          callback: (value) => formatDay(Number(value)),
          maxRotation: 0,
          autoSkip: true,
          autoSkipPadding: 24,
          color: textMutedColor,
          font: { size: 11.5 },
        },
      },
    },
  }
}

function datasetOf(data: number[], color: () => string, fill: boolean | string) {
  return {
    data,
    borderColor: color(),
    borderWidth: 2.5,
    borderCapStyle: 'round' as const,
    borderJoinStyle: 'round' as const,
    fill,
    cubicInterpolationMode: 'monotone' as const,
    backgroundColor: (context: ScriptableContext<'line'>) => {
      const { ctx, chartArea } = context.chart
      if (!chartArea) return undefined
      const gradient = ctx.createLinearGradient(0, chartArea.top, 0, chartArea.bottom)
      gradient.addColorStop(0, hexToRgba(color(), 0.22))
      gradient.addColorStop(1, hexToRgba(color(), 0))
      return gradient
    },
    pointRadius: (context: ScriptableContext<'line'>) =>
      context.dataIndex === data.length - 1 ? 4.5 : 0,
    pointBackgroundColor: () => color(),
    pointBorderColor: () => surfaceColor,
    pointBorderWidth: 2.5,
  }
}

function createChart() {
  if (!canvasElement.value) return
  const stackedData = props.stackedData
  const totals = stackedData
    ? props.data.map((value, index) => value + (stackedData[index] ?? 0))
    : props.data
  const { lo, hi } = computeYRange(stackedData ? [...props.data, ...totals] : props.data)
  const datasets = stackedData
    ? [
        datasetOf(props.data, () => lineColor, 'origin'),
        datasetOf(stackedData, () => stackedLineColor, '-1'),
      ]
    : [datasetOf(props.data, () => lineColor, true)]

  const days = props.dates.map(toDayNumber)

  chart = new Chart(canvasElement.value, {
    type: 'line',
    data: { labels: days, datasets },
    options: buildOptions(days, lo, hi, !!stackedData),
    plugins: [dashedYGridPlugin],
  })
}

onMounted(createChart)

watch(
  [
    () => props.data,
    () => props.stackedData,
    () => props.dates,
    () => props.color,
    () => props.stackedColor,
    () => props.fmtY,
    () => props.formatFullValue,
    () => props.showGrid,
  ],
  () => {
    refreshResolvedColors()
    chart?.destroy()
    createChart()
  },
  { deep: true },
)

useChartThemeSync(() => {
  refreshResolvedColors()
  chart?.destroy()
  createChart()
})

onBeforeUnmount(() => chart?.destroy())
</script>

<template>
  <div class="is-relative" :style="{ height: `${height}px` }">
    <canvas ref="canvasElement"></canvas>
  </div>
</template>
