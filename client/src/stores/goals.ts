import { defineStore } from 'pinia'
import { ref } from 'vue'
import { goalsApi } from '@/api/goals'
import type { GoalListEntry, GoalPayload, StrategyGoal } from '@/types'

export const useGoalsStore = defineStore('goals', () => {
  const strategyId = ref<string | null>(null)
  const current = ref<StrategyGoal | null>(null)
  const list = ref<GoalListEntry[]>([])
  let latestRequest = 0
  let latestListRequest = 0

  async function loadList() {
    const request = ++latestListRequest
    const loaded = await goalsApi.findAll()
    if (request === latestListRequest) list.value = loaded
  }

  async function load(id: string) {
    const request = ++latestRequest
    if (strategyId.value !== id) current.value = null
    strategyId.value = id
    const loaded = await goalsApi.findByStrategy(id)
    if (request === latestRequest) current.value = loaded
  }

  async function reloadGoals(id: string) {
    await Promise.all([
      strategyId.value === id ? load(id).catch(() => undefined) : undefined,
      loadList().catch(() => undefined),
    ])
  }

  async function save(id: string, goal: GoalPayload) {
    await goalsApi.save(id, goal)
    await reloadGoals(id)
  }

  async function remove(id: string) {
    await goalsApi.remove(id)
    if (strategyId.value === id) current.value = { goal: null }
    await reloadGoals(id)
  }

  function reset() {
    latestRequest++
    latestListRequest++
    list.value = []
    strategyId.value = null
    current.value = null
  }

  return { strategyId, current, list, load, loadList, save, remove, reset }
})
