import { chartColor } from '@/utils/allocation'
import type { Strategy } from '@/types'

export function strategyColor(strategy: Strategy, index: number): string {
  return strategy.default ? 'var(--text-muted)' : chartColor(index)
}
