import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useGoalsStore } from './goals'
import { goalsApi } from '@/api/goals'
import { goalDetail } from '@/test/goalFixtures'
import type { StrategyGoal } from '@/types'

vi.mock('@/api/goals', () => ({
  goalsApi: { findByStrategy: vi.fn(), save: vi.fn(), remove: vi.fn() },
}))

beforeEach(() => {
  setActivePinia(createPinia())
  vi.resetAllMocks()
  vi.mocked(goalsApi.findByStrategy).mockResolvedValue(goalDetail())
})

describe('goals store', () => {
  it("loads a strategy's goal", async () => {
    const store = useGoalsStore()

    await store.load('strategy-long')

    expect(store.strategyId).toBe('strategy-long')
    expect(store.current?.goal?.type).toBe('NET_WORTH')
  })

  it('ignores the answer of a strategy that is no longer selected', async () => {
    let answerFirst: (goal: StrategyGoal) => void = () => {}
    vi.mocked(goalsApi.findByStrategy)
      .mockImplementationOnce(() => new Promise((resolve) => (answerFirst = resolve)))
      .mockResolvedValueOnce({ goal: null })
    const store = useGoalsStore()

    const first = store.load('strategy-long')
    await store.load('strategy-short')
    answerFirst(goalDetail())
    await first

    expect(store.strategyId).toBe('strategy-short')
    expect(store.current).toEqual({ goal: null })
  })

  it('reloads after saving and after removing', async () => {
    const store = useGoalsStore()
    const payload = { type: 'NET_WORTH' as const, targetAmount: 1000 }

    await store.save('strategy-long', payload)
    await store.remove('strategy-long')

    expect(goalsApi.save).toHaveBeenCalledWith('strategy-long', payload)
    expect(goalsApi.remove).toHaveBeenCalledWith('strategy-long')
    expect(goalsApi.findByStrategy).toHaveBeenCalledTimes(2)
  })

  it('forgets everything on reset', async () => {
    const store = useGoalsStore()
    await store.load('strategy-long')

    store.reset()

    expect(store.current).toBeNull()
    expect(store.strategyId).toBeNull()
  })
})
