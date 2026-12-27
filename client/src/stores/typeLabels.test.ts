import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useTypeLabelsStore } from './typeLabels'
import { holdingsApi } from '@/api/holdings'
import { holdingRow } from '@/test/holdingRowFixture'

vi.mock('@/api/holdings', () => ({ holdingsApi: { findAllForReport: vi.fn() } }))

function rowsTyped(...typeLabels: (string | null)[]) {
  return typeLabels.map((typeLabel) => holdingRow({ typeLabel }))
}

describe('useTypeLabelsStore', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
    vi.mocked(holdingsApi.findAllForReport).mockResolvedValue(rowsTyped('FII', 'Ação', null, 'FII'))
  })

  it('offers each held type once, A→Z, and asks only once per filter', async () => {
    const store = useTypeLabelsStore()

    await store.load('STOCKS', false)
    await store.load('STOCKS', false)

    expect(store.labelsOf('STOCKS', false)).toEqual(['Ação', 'FII'])
    expect(holdingsApi.findAllForReport).toHaveBeenCalledOnce()
    expect(holdingsApi.findAllForReport).toHaveBeenCalledWith({
      kind: 'STOCKS',
      hideFrozen: undefined,
    })
  })

  it('keeps one list per class and frozen filter', async () => {
    const store = useTypeLabelsStore()

    await store.load('STOCKS', false)
    await store.load('STOCKS', true)

    expect(holdingsApi.findAllForReport).toHaveBeenLastCalledWith({
      kind: 'STOCKS',
      hideFrozen: true,
    })
    expect(store.labelsOf('FUNDS', false)).toEqual([])
  })

  it('asks again after invalidate(), keeping the old list meanwhile', async () => {
    const store = useTypeLabelsStore()
    await store.load('STOCKS', false)

    store.invalidate()
    expect(store.labelsOf('STOCKS', false)).toEqual(['Ação', 'FII'])
    vi.mocked(holdingsApi.findAllForReport).mockResolvedValue(rowsTyped('BDR'))
    await store.load('STOCKS', false)

    expect(store.labelsOf('STOCKS', false)).toEqual(['BDR'])
  })

  it('forgets every list on reset()', async () => {
    const store = useTypeLabelsStore()
    await store.load('STOCKS', false)

    store.reset()

    expect(store.labelsOf('STOCKS', false)).toEqual([])
  })
})
