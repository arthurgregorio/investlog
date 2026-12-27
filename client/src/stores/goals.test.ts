import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useGoalsStore } from './goals'
import { goalsApi } from '@/api/goals'
import { goalDetail, goalListEntry } from '@/test/goalFixtures'
import type { GoalListEntry, StrategyGoal } from '@/types'

vi.mock('@/api/goals', () => ({
  goalsApi: { findAll: vi.fn(), findByStrategy: vi.fn(), save: vi.fn(), remove: vi.fn() },
}))

beforeEach(() => {
  setActivePinia(createPinia())
  vi.resetAllMocks()
  vi.mocked(goalsApi.findByStrategy).mockResolvedValue(goalDetail())
  vi.mocked(goalsApi.findAll).mockResolvedValue([goalListEntry()])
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
    await store.load('strategy-long')

    await store.save('strategy-long', payload)
    await store.remove('strategy-long')

    expect(goalsApi.save).toHaveBeenCalledWith('strategy-long', payload)
    expect(goalsApi.remove).toHaveBeenCalledWith('strategy-long')
    expect(goalsApi.findByStrategy).toHaveBeenCalledTimes(3)
    expect(goalsApi.findAll).toHaveBeenCalledTimes(2)
  })

  it('stays on the strategy opened while a save or a removal was answering', async () => {
    let answer: () => void = () => {}
    const pending = () => new Promise<void>((resolve) => (answer = resolve))
    vi.mocked(goalsApi.save).mockImplementationOnce(pending)
    vi.mocked(goalsApi.remove).mockImplementationOnce(pending)
    const store = useGoalsStore()

    for (const write of [
      () => store.save('strategy-long', { type: 'NET_WORTH', targetAmount: 1000 }),
      () => store.remove('strategy-long'),
    ]) {
      await store.load('strategy-long')
      const writing = write()
      await store.load('strategy-short')
      answer()
      await writing

      expect(store.strategyId).toBe('strategy-short')
      expect(store.current).toEqual(goalDetail())
    }
    expect(goalsApi.findAll).toHaveBeenCalledTimes(2)
  })

  it('does not fail a save or a removal when the reload fails', async () => {
    const store = useGoalsStore()
    await store.load('strategy-long')
    vi.mocked(goalsApi.findByStrategy).mockRejectedValue(new Error('offline'))
    vi.mocked(goalsApi.findAll).mockRejectedValue(new Error('offline'))

    await expect(
      store.save('strategy-long', { type: 'NET_WORTH', targetAmount: 1000 }),
    ).resolves.toBeUndefined()
    await expect(store.remove('strategy-long')).resolves.toBeUndefined()

    expect(store.current).toEqual({ goal: null })
  })

  it('keeps the latest list of goals', async () => {
    let answerFirst: (goals: GoalListEntry[]) => void = () => {}
    vi.mocked(goalsApi.findAll)
      .mockImplementationOnce(() => new Promise((resolve) => (answerFirst = resolve)))
      .mockResolvedValueOnce([])
    const store = useGoalsStore()

    const first = store.loadList()
    await store.loadList()
    answerFirst([goalListEntry()])
    await first

    expect(store.list).toEqual([])
  })

  it('forgets everything on reset', async () => {
    const store = useGoalsStore()
    await store.load('strategy-long')
    await store.loadList()

    store.reset()

    expect(store.current).toBeNull()
    expect(store.strategyId).toBeNull()
    expect(store.list).toEqual([])
  })
})
