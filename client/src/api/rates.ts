import { apiClient } from './client'
import type { CurrencyRate, PagedResponse } from '@/types'

export const ratesApi = {
  findAll(): Promise<CurrencyRate[]> {
    return apiClient
      .get<PagedResponse<CurrencyRate>>('/currency-rates', { params: { size: 100 } })
      .then((response) => response.data.content)
  },

  upsert(currencyCode: string, rate: number): Promise<CurrencyRate> {
    return apiClient
      .put<CurrencyRate>(`/currency-rates/${currencyCode}`, { rate })
      .then((response) => response.data)
  },
}
