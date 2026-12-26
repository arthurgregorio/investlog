import { defineStore } from 'pinia'
import { ref } from 'vue'
import { goalsApi } from '@/api/goals'
import type { GoalPayload, StrategyGoal } from '@/types'

export const useGoalsStore = defineStore('goals', () => {
  const strategyId = ref<string | null>(null)
  const current = ref<StrategyGoal | null>(null)
  let latestRequest = 0

  async function load(id: string) {
    const request = ++latestRequest
    if (strategyId.value !== id) current.value = null
    strategyId.value = id
    const loaded = await goalsApi.findByStrategy(id)
    if (request === latestRequest) current.value = loaded
  }

  async function save(id: string, goal: GoalPayload) {
    await goalsApi.save(id, goal)
    await load(id)
  }

  async function remove(id: string) {
    await goalsApi.remove(id)
    await load(id)
  }

  function reset() {
    latestRequest++
    strategyId.value = null
    current.value = null
  }

  return { strategyId, current, load, save, remove, reset }
})
