import { defineStore } from 'pinia'
import { computed } from 'vue'
import {
  strategiesApi,
  type HoldingReferencePayload,
  type HoldingTargetPayload,
  type StrategyClassPayload,
} from '@/api/strategies'
import { useLazyResource } from '@/composables/useLazyResource'
import { invalidatePortfolio } from '@/stores/invalidatePortfolio'
import type { ClassHolding, Strategy } from '@/types'

export const useStrategiesStore = defineStore('strategies', () => {
  const {
    data: strategies,
    loaded,
    loading,
    error,
    load,
    revalidate,
    refresh,
    invalidate,
    reset,
  } = useLazyResource<Strategy[]>(
    () => strategiesApi.findAll(),
    () => [],
  )

  const defaultStrategy = computed(() => strategies.value.find((strategy) => strategy.default))

  const strategyById = computed(
    () => (id: string) => strategies.value.find((strategy) => strategy.id === id),
  )

  function replace(updated: Strategy) {
    strategies.value = strategies.value.map((strategy) =>
      strategy.id === updated.id ? updated : strategy,
    )
  }

  async function reloadAfterHoldingsMoved() {
    invalidatePortfolio()
    await load()
  }

  async function create(name: string): Promise<Strategy> {
    const created = await strategiesApi.create(name)
    const defaults = strategies.value.filter((strategy) => strategy.default)
    const others = strategies.value.filter((strategy) => !strategy.default)
    strategies.value = [...others, created, ...defaults]
    return created
  }

  async function rename(id: string, name: string) {
    replace(await strategiesApi.rename(id, name))
  }

  async function remove(id: string) {
    await strategiesApi.remove(id)
    await reloadAfterHoldingsMoved()
  }

  async function saveClasses(id: string, classes: StrategyClassPayload[]) {
    replace(await strategiesApi.replaceClasses(id, classes))
    await reloadAfterHoldingsMoved()
  }

  async function assignHoldings(classId: string, holdings: HoldingReferencePayload[]) {
    await strategiesApi.assignHoldings(classId, holdings)
    await reloadAfterHoldingsMoved()
  }

  async function saveTargets(
    classId: string,
    targets: HoldingTargetPayload[],
  ): Promise<ClassHolding[]> {
    const holdings = await strategiesApi.updateTargets(classId, targets)
    await reloadAfterHoldingsMoved()
    return holdings
  }

  return {
    strategies,
    loaded,
    loading,
    error,
    defaultStrategy,
    strategyById,
    load,
    revalidate,
    refresh,
    invalidate,
    create,
    rename,
    remove,
    saveClasses,
    assignHoldings,
    saveTargets,
    reset,
  }
})
