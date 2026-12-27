import { apiClient } from './client'
import type { GoalPayload, StrategyGoal } from '@/types'

export const goalsApi = {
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
