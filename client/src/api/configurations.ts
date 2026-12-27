import { apiClient } from './client'
import type { ConfigurationResponse, PagedResponse } from '@/types'
import { FAILURE_SHOWN_ON_SCREEN } from './errorDisplay'

export const configurationsApi = {
  findAll(): Promise<ConfigurationResponse[]> {
    return apiClient
      .get<PagedResponse<ConfigurationResponse>>('/configurations', {
        params: { size: 100 },
        ...FAILURE_SHOWN_ON_SCREEN,
      })
      .then((response) => response.data.content)
  },

  update(key: string, value: string): Promise<ConfigurationResponse> {
    return apiClient
      .patch<ConfigurationResponse>(`/configurations/${key}`, { value })
      .then((response) => response.data)
  },
}
