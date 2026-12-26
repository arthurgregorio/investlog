<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { ChartDataset, ChartOptions, Plugin, ScriptableContext } from 'chart.js'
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
import { fromDayNumber } from '@/utils/isoDate'
import type { ChartPoint, GoalChartData } from '@/utils/goalSeries'

Chart.register(LineController, LineElement, PointElement, LinearScale, Filler, Tooltip)

const MAX_X_LABELS = 6
const Y_TICK_COUNT = 5
const DAYS_PER_X_LABEL = 30
const LONE_POINT_OVERFLOW = 6
const PADDING_SHARE = 0.1

const props = defineProps<{ series: GoalChartData; formatValue: (value: number) => string }>()

const canvasElement = ref<HTMLCanvasElement | null>(null)
let chart: Chart<'line', ChartPoint[]> | null = null

function colors() {
  return {
    primary: resolveColor('var(--primary)'),
    muted: resolveColor('var(--text-muted)'),
    target: resolveColor('var(--up)'),
    grid: resolveColor('var(--chart-grid)'),
    surface: resolveColor('var(--surface)'),
  }
}

function yRange() {
  const { from, to, target } = props.series
  const visible = [props.series.actual, props.series.planned, props.series.projection]
    .flat()
    .filter((point) => point.x >= from && point.x <= to)
    .map((point) => point.y)
  const values = [...visible, target.value]
  const min = Math.min(...values)
  const max = Math.max(...values)
  const padding = (max - min || max || 1) * PADDING_SHARE
  return { min: Math.max(0, min - padding), max: max + padding }
}

function datasets(palette: ReturnType<typeof colors>): ChartDataset<'line', ChartPoint[]>[] {
  const { actual, planned, projection, target, from, to } = props.series
  const line = (label: string, data: ChartPoint[], color: string) => ({
    label,
    data,
    borderColor: color,
    borderWidth: 2,
    pointRadius: 0,
    pointHoverRadius: 3,
    pointBackgroundColor: color,
  })

  return [
    {
      ...line('Realizado', actual, palette.primary),
      borderWidth: 2.5,
      fill: 'origin',
      pointRadius: actual.length === 1 ? 4 : 0,
      clip: actual.length === 1 ? LONE_POINT_OVERFLOW : undefined,
      backgroundColor: (context: ScriptableContext<'line'>) => {
        const { ctx, chartArea } = context.chart
        if (!chartArea) return undefined
        const gradient = ctx.createLinearGradient(0, chartArea.top, 0, chartArea.bottom)
        gradient.addColorStop(0, hexToRgba(palette.primary, 0.22))
        gradient.addColorStop(1, hexToRgba(palette.primary, 0))
        return gradient
      },
    },
    { ...line('Planejado', planned, palette.muted), borderDash: [6, 5] },
    {
      ...line('Projeção', projection, palette.primary),
      borderDash: [2, 4],
      pointRadius: (context: ScriptableContext<'line'>) =>
        context.dataIndex === projection.length - 1 ? 4.5 : 0,
    },
    {
      ...line(
        'Objetivo',
        [
          { x: from, y: target.value },
          { x: to, y: target.value },
        ],
        palette.target,
      ),
      borderDash: [8, 4],
      pointHoverRadius: 0,
    },
  ]
}

function annotations(palette: ReturnType<typeof colors>): Plugin<'line'> {
  return {
    id: 'goalAnnotations',
    beforeDatasetsDraw({ ctx, chartArea, scales }) {
      ctx.save()
      ctx.strokeStyle = palette.grid
      ctx.lineWidth = 1
      ctx.setLineDash([2, 4])
      for (const tick of scales.y.ticks) {
        const y = scales.y.getPixelForValue(tick.value)
        ctx.beginPath()
        ctx.moveTo(chartArea.left, y)
        ctx.lineTo(chartArea.right, y)
        ctx.stroke()
      }
      ctx.restore()
    },
    afterDatasetsDraw({ ctx, chartArea, scales }) {
      const { target, marker, from, to } = props.series
      ctx.save()
      ctx.font = '600 11.5px Inter, sans-serif'
      ctx.fillStyle = palette.target
      ctx.textBaseline = 'bottom'
      ctx.fillText(target.label, chartArea.left + 4, scales.y.getPixelForValue(target.value) - 3)

      if (marker && marker.x >= from && marker.x <= to) {
        const x = scales.x.getPixelForValue(marker.x)
        const nearRightEdge = x > chartArea.right - ctx.measureText(marker.label).width - 8
        ctx.strokeStyle = palette.muted
        ctx.fillStyle = palette.muted
        ctx.setLineDash([3, 3])
        ctx.beginPath()
        ctx.moveTo(x, chartArea.top)
        ctx.lineTo(x, chartArea.bottom)
        ctx.stroke()
        ctx.textBaseline = 'top'
        ctx.textAlign = nearRightEdge ? 'right' : 'left'
        ctx.fillText(marker.label, x + (nearRightEdge ? -4 : 4), chartArea.top + 2)
      }
      ctx.restore()
    },
  }
}

function options(palette: ReturnType<typeof colors>): ChartOptions<'line'> {
  const { from, to } = props.series
  const { min, max } = yRange()
  const monthOf = (day: number) => fmt.dateShort(fromDayNumber(Math.round(day)))

  return {
    responsive: true,
    maintainAspectRatio: false,
    animation: false,
    parsing: false,
    interaction: { mode: 'nearest', axis: 'x', intersect: false },
    plugins: {
      legend: { display: false },
      tooltip: {
        filter: (item) => item.dataset.label !== 'Objetivo',
        callbacks: {
          title: (items) =>
            items.length ? fmt.date(fromDayNumber(Number(items[0].parsed.x))) : '',
          label: (context) =>
            `${context.dataset.label}: ${props.formatValue(Number(context.parsed.y))}`,
        },
      },
    },
    scales: {
      y: {
        type: 'linear',
        min,
        max,
        grid: { display: false },
        border: { display: false },
        ticks: {
          count: Y_TICK_COUNT,
          callback: (value) => props.formatValue(Number(value)),
          color: palette.muted,
          font: { size: 12 },
        },
      },
      x: {
        type: 'linear',
        min: from,
        max: to,
        grid: { display: false },
        border: { display: false },
        afterBuildTicks: (scale) => {
          const count = Math.min(MAX_X_LABELS, Math.floor((to - from) / DAYS_PER_X_LABEL) + 1)
          const step = (to - from) / (count - 1)
          scale.ticks = Array.from({ length: count }, (_, index) => ({
            value: from + step * index,
          }))
        },
        ticks: {
          callback: (value) => monthOf(Number(value)),
          maxRotation: 0,
          autoSkip: true,
          autoSkipPadding: 24,
          color: palette.muted,
          font: { size: 11.5 },
        },
      },
    },
  }
}

function redraw() {
  chart?.destroy()
  if (!canvasElement.value) return
  const palette = colors()
  chart = new Chart(canvasElement.value, {
    type: 'line',
    data: { datasets: datasets(palette) },
    options: options(palette),
    plugins: [annotations(palette)],
  })
}

onMounted(redraw)
watch(() => props.series, redraw)
useChartThemeSync(redraw)
onBeforeUnmount(() => chart?.destroy())
</script>

<template>
  <div class="is-relative goal-chart">
    <canvas ref="canvasElement" role="img" aria-label="Gráfico do objetivo"></canvas>
  </div>
</template>

<style scoped>
.goal-chart {
  height: 280px;
}
</style>
