<script setup lang="ts">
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
    color?: string
    height?: number
    formatAxisValue?: (value: number) => string
    formatFullValue?: (value: number) => string
  }>(),
  {
    color: 'var(--primary)',
    height: 240,
    formatAxisValue: (value: number) => String(value),
    formatFullValue: undefined,
  },
)

const canvasElement = ref<HTMLCanvasElement | null>(null)
let chart: Chart<'line'> | null = null

let lineColor = resolveColor(props.color)
let gridColor = resolveColor('var(--chart-grid)')
let textMutedColor = resolveColor('var(--text-muted)')
let surfaceColor = resolveColor('var(--surface)')

function refreshResolvedColors() {
  lineColor = resolveColor(props.color)
  gridColor = resolveColor('var(--chart-grid)')
  textMutedColor = resolveColor('var(--text-muted)')
  surfaceColor = resolveColor('var(--surface)')
}

function computeYRange(data: number[]) {
  const min = Math.min(...data)
  const max = Math.max(...data)
  const spread = max - min
  const padding =
    spread < SMALLEST_SPREAD ? Math.max(Math.abs(max) * FLAT_PADDING_SHARE, 1) : spread * 0.15
  const low = min >= 0 ? Math.max(0, min - padding) : min - padding
  const high = max + padding
  return { low, high }
}

function chooseValueFormat(low: number, high: number) {
  const step = (high - low) / (Y_TICK_COUNT - 1)
  const labels = Array.from({ length: Y_TICK_COUNT }, (_, index) =>
    props.formatAxisValue(low + step * index),
  )
  const repeats = new Set(labels).size < labels.length
  return repeats && props.formatFullValue ? props.formatFullValue : props.formatAxisValue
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
    const yScale = chartInstance.scales.y
    if (!yScale) return
    const { ctx: canvasContext, chartArea } = chartInstance
    canvasContext.save()
    canvasContext.strokeStyle = gridColor
    canvasContext.lineWidth = 1
    canvasContext.setLineDash([2, 4])
    for (const tick of yScale.ticks) {
      const y = yScale.getPixelForValue(tick.value)
      canvasContext.beginPath()
      canvasContext.moveTo(chartArea.left, y)
      canvasContext.lineTo(chartArea.right, y)
      canvasContext.stroke()
    }
    canvasContext.restore()
  },
}

function buildOptions(days: number[], low: number, high: number): ChartOptions<'line'> {
  const formatValue = chooseValueFormat(low, high)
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
        min: low,
        max: high,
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

function datasetOf(data: number[], color: () => string, fill: boolean) {
  return {
    data,
    borderColor: color(),
    borderWidth: 2.5,
    borderCapStyle: 'round' as const,
    borderJoinStyle: 'round' as const,
    fill,
    cubicInterpolationMode: 'monotone' as const,
    backgroundColor: (context: ScriptableContext<'line'>) => {
      const { ctx: canvasContext, chartArea } = context.chart
      if (!chartArea) return undefined
      const gradient = canvasContext.createLinearGradient(0, chartArea.top, 0, chartArea.bottom)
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
  const { low, high } = computeYRange(props.data)
  const datasets = [datasetOf(props.data, () => lineColor, true)]

  const days = props.dates.map(toDayNumber)

  chart = new Chart(canvasElement.value, {
    type: 'line',
    data: { labels: days, datasets },
    options: buildOptions(days, low, high),
    plugins: [dashedYGridPlugin],
  })
}

onMounted(createChart)

watch(
  [
    () => props.data,
    () => props.dates,
    () => props.color,
    () => props.formatAxisValue,
    () => props.formatFullValue,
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
