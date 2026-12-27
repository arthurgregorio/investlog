import type { PagedResponse } from '@/types'

export function pagedResponse<T>(
  content: T[],
  pageOverrides: Partial<PagedResponse<T>['page']> = {},
): PagedResponse<T> {
  return {
    content,
    page: { size: 20, number: 0, totalElements: content.length, totalPages: 1, ...pageOverrides },
  }
}
