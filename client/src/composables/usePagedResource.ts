import { ref, type Ref } from 'vue'
import { useGuardedRequest } from '@/composables/useGuardedRequest'
import type { PagedResponse } from '@/types'

export interface PagedQuery<Filters> {
  filters: Filters
  page: number
  size: number
}

export function usePagedResource<Row, Filters>(
  fetchPage: (query: PagedQuery<Filters>) => Promise<PagedResponse<Row>>,
  options: { pageSize: number; initialFilters: () => Filters },
) {
  const rows = ref([]) as Ref<Row[]>
  const filters = ref(options.initialFilters()) as Ref<Filters>
  const page = ref(0)
  const pageSize = ref(options.pageSize)
  const totalElements = ref(0)
  const totalPages = ref(0)
  let shownQuery = ''

  function lastQuery(): PagedQuery<Filters> {
    return { filters: filters.value, page: page.value, size: pageSize.value }
  }

  async function fetchLastQuery() {
    const query = lastQuery()
    const result = await fetchPage(query)
    const beyondLastPage =
      query.page > 0 && result.content.length === 0 && result.page.totalElements > 0
    if (!beyondLastPage) return { page: query.page, result }
    const lastPage = Math.ceil(result.page.totalElements / query.size) - 1
    return { page: lastPage, result: await fetchPage({ ...query, page: lastPage }) }
  }

  function commit({ page: servedPage, result }: Awaited<ReturnType<typeof fetchLastQuery>>) {
    page.value = servedPage
    rows.value = result.content
    totalElements.value = result.page.totalElements
    totalPages.value = result.page.totalPages
    shownQuery = JSON.stringify(lastQuery())
  }

  function dropRowsOfAnotherQuery() {
    if (JSON.stringify(lastQuery()) !== shownQuery) rows.value = []
  }

  const request = useGuardedRequest(fetchLastQuery, commit, dropRowsOfAnotherQuery)

  function apply(change: Partial<PagedQuery<Filters>>): boolean {
    const previous = lastQuery()
    const next = { ...previous, ...change }
    filters.value = next.filters
    page.value = next.page
    pageSize.value = next.size
    return JSON.stringify(next) !== JSON.stringify(previous)
  }

  function load(change: Partial<PagedQuery<Filters>> = {}) {
    return apply(change) ? request.refresh() : request.load()
  }

  function revalidate(change: Partial<PagedQuery<Filters>> = {}) {
    return apply(change) ? request.refresh() : request.revalidate()
  }

  function refresh(change: Partial<PagedQuery<Filters>> = {}) {
    apply(change)
    return request.refresh()
  }

  function reset() {
    request.reset()
    rows.value = []
    filters.value = options.initialFilters()
    page.value = 0
    pageSize.value = options.pageSize
    totalElements.value = 0
    totalPages.value = 0
  }

  return {
    rows,
    filters,
    page,
    pageSize,
    totalElements,
    totalPages,
    loaded: request.loaded,
    loading: request.loading,
    error: request.error,
    load,
    revalidate,
    refresh,
    invalidate: request.invalidate,
    reset,
  }
}
