import { apiClient } from './client'
import type { GoalListEntry, GoalPayload, StrategyGoal } from '@/types'

export const goalsApi = {
  findAll(): Promise<GoalListEntry[]> {
    return apiClient.get<GoalListEntry[]>('/goals').then((r) => r.data)
  },

  findByStrategy(strategyId: string): Promise<StrategyGoal> {
    return apiClient.get<StrategyGoal>(`/strategies/${strategyId}/goal`).then((r) => r.data)
  },

  save(strategyId: string, goal: GoalPayload): Promise<void> {
    return apiClient.put(`/strategies/${strategyId}/goal`, goal).then(() => undefined)
  },

  remove(strategyId: string): Promise<void> {
    return apiClient.delete(`/strategies/${strategyId}/goal`).then(() => undefined)
  },
}
