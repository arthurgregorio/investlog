import { apiClient } from './client'
import type {
  ClassHolding,
  ContributionPlan,
  Strategy,
  StrategyAllocation,
  WalletKind,
} from '@/types'
import type { ErrorDisplay } from './errorDisplay'

export interface StrategyClassPayload {
  id?: string
  name: string
  targetPercentage: number
}

export interface HoldingTargetPayload {
  kind: WalletKind
  holdingId: string
  targetPercentage: number | null
}

export interface HoldingReferencePayload {
  kind: WalletKind
  id: string
}

export const strategiesApi = {
  findAll(): Promise<Strategy[]> {
    return apiClient.get<Strategy[]>('/strategies').then((response) => response.data)
  },

  create(name: string): Promise<Strategy> {
    return apiClient.post<Strategy>('/strategies', { name }).then((response) => response.data)
  },

  rename(id: string, name: string): Promise<Strategy> {
    return apiClient
      .patch<Strategy>(`/strategies/${id}`, { name })
      .then((response) => response.data)
  },

  remove(id: string): Promise<void> {
    return apiClient.delete(`/strategies/${id}`).then(() => undefined)
  },

  replaceClasses(id: string, classes: StrategyClassPayload[]): Promise<Strategy> {
    return apiClient
      .put<Strategy>(`/strategies/${id}/classes`, { classes })
      .then((response) => response.data)
  },

  findClassHoldings(classId: string, display?: ErrorDisplay): Promise<ClassHolding[]> {
    return apiClient
      .get<ClassHolding[]>(`/strategy-classes/${classId}/holdings`, display)
      .then((response) => response.data)
  },

  assignHoldings(classId: string, holdings: HoldingReferencePayload[]): Promise<void> {
    return apiClient
      .post(`/strategy-classes/${classId}/holdings`, { holdings })
      .then(() => undefined)
  },

  updateTargets(classId: string, targets: HoldingTargetPayload[]): Promise<ClassHolding[]> {
    return apiClient
      .put<ClassHolding[]>(`/strategy-classes/${classId}/targets`, { targets })
      .then((response) => response.data)
  },

  findAllocation(id: string, display?: ErrorDisplay): Promise<StrategyAllocation> {
    return apiClient
      .get<StrategyAllocation>(`/strategies/${id}/allocation`, display)
      .then((response) => response.data)
  },

  planContribution(id: string, amount: number): Promise<ContributionPlan> {
    return apiClient
      .get<ContributionPlan>(`/strategies/${id}/contribution-plan`, {
        params: { amount },
        inlineErrorStatuses: 'any',
      })
      .then((response) => response.data)
  },
}
