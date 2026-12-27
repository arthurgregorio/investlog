import { apiClient } from './client'
import type { GoalListEntry, GoalPayload, StrategyGoal } from '@/types'

export const goalsApi = {
  findAll(): Promise<GoalListEntry[]> {
    return apiClient.get<GoalListEntry[]>('/goals').then((response) => response.data)
  },

  findByStrategy(strategyId: string): Promise<StrategyGoal> {
    return apiClient
      .get<StrategyGoal>(`/strategies/${strategyId}/goal`)
      .then((response) => response.data)
  },

  save(strategyId: string, goal: GoalPayload): Promise<void> {
    return apiClient.put(`/strategies/${strategyId}/goal`, goal).then(() => undefined)
  },

  remove(strategyId: string): Promise<void> {
    return apiClient.delete(`/strategies/${strategyId}/goal`).then(() => undefined)
  },
}
