import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useIncomeStore } from './income'
import { incomeApi } from '@/api/income'
import type { IncomeRow, PagedResponse } from '@/types'
import { pagedResponse } from '@/test/pagedResponseFixture'

vi.mock('@/api/income', () => ({ incomeApi: { findAll: vi.fn() } }))

function pageOf(count: number, number: number, totalElements: number): PagedResponse<IncomeRow> {
  return pagedResponse(
    Array.from({ length: count }, (_, index) => ({ id: `income-${index}` }) as IncomeRow),
    { size: 10, number, totalElements, totalPages: Math.ceil(totalElements / 10) },
  )
}

describe('useIncomeStore', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  it('loads a page of ten payments', async () => {
    vi.mocked(incomeApi.findAll).mockResolvedValue(pageOf(10, 1, 25))
    const store = useIncomeStore()

    await store.load(1)

    expect(incomeApi.findAll).toHaveBeenCalledWith({ page: 1, size: 10 })
    expect(store.rows).toHaveLength(10)
    expect(store.page).toBe(1)
    expect(store.totalElements).toBe(25)
    expect(store.loading).toBe(false)
    expect(store.loaded).toBe(true)
  })

  it('reloads the current page', async () => {
    vi.mocked(incomeApi.findAll).mockResolvedValue(pageOf(2, 1, 12))
    const store = useIncomeStore()
    await store.load(1)

    await store.refresh()

    expect(incomeApi.findAll).toHaveBeenCalledTimes(2)
    expect(incomeApi.findAll).toHaveBeenLastCalledWith({ page: 1, size: 10 })
  })

  it('steps back a page when the last payment of the current one is gone', async () => {
    vi.mocked(incomeApi.findAll)
      .mockResolvedValueOnce(pageOf(1, 1, 11))
      .mockResolvedValueOnce(pageOf(0, 1, 10))
      .mockResolvedValueOnce(pageOf(10, 0, 10))
    const store = useIncomeStore()
    await store.load(1)

    await store.refresh()

    expect(store.page).toBe(0)
    expect(store.rows).toHaveLength(10)
  })

  it('forgets everything on reset', async () => {
    vi.mocked(incomeApi.findAll).mockResolvedValue(pageOf(1, 0, 1))
    const store = useIncomeStore()
    await store.load(0, 5)

    store.reset()

    expect(store.rows).toEqual([])
    expect(store.pageSize).toBe(10)
    expect(store.totalElements).toBe(0)
    expect(store.loaded).toBe(false)
  })
})
