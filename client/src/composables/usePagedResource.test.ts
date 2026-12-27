import { describe, expect, it, vi } from 'vitest'
import { usePagedResource, type PagedQuery } from './usePagedResource'
import type { PagedResponse } from '@/types'
import { pagedResponse } from '@/test/pagedResponseFixture'

function pageOf(content: string[], totalElements = content.length): PagedResponse<string> {
  return pagedResponse(content, { size: 2, totalElements })
}

function setUp(
  fetchPage = vi.fn(async (query: PagedQuery<string>) =>
    pageOf([`${query.filters}-${query.page}`]),
  ),
) {
  const resource = usePagedResource<string, string>(fetchPage, {
    pageSize: 2,
    initialFilters: () => 'all',
  })
  return { fetchPage, resource }
}

describe('usePagedResource', () => {
  it('keeps the page, size, totals and the last query', async () => {
    const { fetchPage, resource } = setUp()

    await resource.load({ filters: 'funds', page: 1, size: 5 })
    await resource.refresh()

    expect(fetchPage).toHaveBeenLastCalledWith({ filters: 'funds', page: 1, size: 5 })
    expect(resource.rows.value).toEqual(['funds-1'])
    expect(resource.totalElements.value).toBe(1)
    expect(resource.totalPages.value).toBe(1)
  })

  it('sends one request for two identical simultaneous queries', async () => {
    const { fetchPage, resource } = setUp()

    await Promise.all([resource.revalidate({ page: 1 }), resource.revalidate({ page: 1 })])

    expect(fetchPage).toHaveBeenCalledOnce()
  })

  it('does nothing on load() of a loaded query and fetches a different one', async () => {
    const { fetchPage, resource } = setUp()

    await resource.load()
    await resource.load()
    expect(fetchPage).toHaveBeenCalledOnce()

    await resource.load({ page: 1 })
    expect(fetchPage).toHaveBeenCalledTimes(2)
  })

  it('keeps the rows when the same query fails and drops those of another query', async () => {
    const { fetchPage, resource } = setUp()
    await resource.load()

    fetchPage.mockRejectedValueOnce(new Error('500'))
    await resource.refresh()
    expect(resource.rows.value).toEqual(['all-0'])

    fetchPage.mockRejectedValueOnce(new Error('500'))
    await resource.load({ filters: 'funds' })
    expect(resource.rows.value).toEqual([])
  })

  it('always fetches on revalidate()', async () => {
    const { fetchPage, resource } = setUp()

    await resource.revalidate()
    await resource.revalidate()

    expect(fetchPage).toHaveBeenCalledTimes(2)
  })

  it('sends its own request on refresh() during a load()', async () => {
    const { fetchPage, resource } = setUp()

    await Promise.all([resource.load(), resource.refresh()])

    expect(fetchPage).toHaveBeenCalledTimes(2)
  })

  it('ignores the response of an older query', async () => {
    const answers: ((response: PagedResponse<string>) => void)[] = []
    const { resource } = setUp(
      vi.fn(() => new Promise<PagedResponse<string>>((resolve) => answers.push(resolve))),
    )

    const older = resource.load({ page: 1 })
    const newer = resource.load({ page: 2 })
    answers[1](pageOf(['newer']))
    answers[0](pageOf(['older']))
    await Promise.all([older, newer])

    expect(resource.rows.value).toEqual(['newer'])
    expect(resource.page.value).toBe(2)
  })

  it('discards a pending response on reset()', async () => {
    const { resource } = setUp()

    const pending = resource.load({ filters: 'funds', page: 3 })
    resource.reset()
    await pending

    expect(resource.rows.value).toEqual([])
    expect(resource.filters.value).toBe('all')
    expect(resource.page.value).toBe(0)
    expect(resource.loaded.value).toBe(false)
  })

  it('records a failure, stays not loaded and allows another load()', async () => {
    const fetchPage = vi
      .fn<(query: PagedQuery<string>) => Promise<PagedResponse<string>>>()
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValue(pageOf(['row']))
    const { resource } = setUp(fetchPage)

    await resource.load()
    expect(resource.error.value).toEqual(new Error('offline'))
    expect(resource.loaded.value).toBe(false)

    await resource.load()
    expect(resource.error.value).toBeNull()
    expect(resource.rows.value).toEqual(['row'])
  })

  it('serves the last page when the asked one no longer exists', async () => {
    const fetchPage = vi.fn(async (query: PagedQuery<string>) =>
      pageOf(query.page === 1 ? ['b'] : [], 4),
    )
    const { resource } = setUp(fetchPage)

    await resource.load({ page: 2 })

    expect(fetchPage).toHaveBeenLastCalledWith({ filters: 'all', page: 1, size: 2 })
    expect(resource.page.value).toBe(1)
    expect(resource.rows.value).toEqual(['b'])
  })
})
