import { apiClient } from './client'
import type {
  ContributionDetail,
  CryptoHoldingDetail,
  FgcCoverage,
  FundHoldingDetail,
  FundLiquidity,
  HoldingDetail,
  HoldingLedgerEntry,
  HoldingRow,
  LotDetail,
  PagedResponse,
  Slice,
  StockHoldingDetail,
  WalletKind,
} from '@/types'
import { FAILURE_SHOWN_ON_SCREEN } from './errorDisplay'
import type { ErrorDisplay } from './errorDisplay'

const HOLDING_PATH: Record<WalletKind, string> = {
  STOCKS: 'stock-holdings',
  CRYPTO: 'crypto-holdings',
  FUNDS: 'fund-holdings',
}

interface LotUpdatePayload {
  lotDate: string
  quantity: number
  price: number
}

interface ContributionUpdatePayload {
  contributionDate: string
  amount: number
}

export interface HoldingDetailsPayload {
  name: string
  typeId: string | null
  segmentId: string | null
  strategyClassId: string | null
  maturityDate?: string | null
  administrationFeeRate?: number | null
  performanceFeeRate?: number | null
  issuer?: string | null
  liquidity?: FundLiquidity | null
  fgcCoverage?: FgcCoverage | null
}

export interface ReportPdf {
  blob: Blob
  fileName: string
}

export interface LedgerPageParams {
  page: number
  size: number
}

export interface HoldingsFilterParams {
  kind?: string
  typeLabel?: string | string[]
  walletId?: string | string[]
  search?: string
  hideFrozen?: boolean
}

// Spring binds a list only from repeated keys (walletId=a&walletId=b), not from axios's default
// walletId[]=a form.
const REPEATED_KEYS = { indexes: null } as const

const FAILURE_SHOWN_IN_FORM = { inlineErrorStatuses: 'any' } as const

function findLedger(
  kind: WalletKind,
  walletId: string,
  holdingId: string,
  params: LedgerPageParams,
  display?: ErrorDisplay,
): Promise<Slice<HoldingLedgerEntry>> {
  return apiClient
    .get<Slice<HoldingLedgerEntry>>(
      `/wallets/${walletId}/${HOLDING_PATH[kind]}/${holdingId}/ledger`,
      { params, inlineErrorStatuses: params.page > 0 ? 'any' : undefined, ...display },
    )
    .then((response) => response.data)
}

const DEFAULT_REPORT_FILE_NAME = 'relatorio-investimentos.pdf'

function reportFileName(contentDisposition: unknown): string {
  if (typeof contentDisposition !== 'string') return DEFAULT_REPORT_FILE_NAME
  return /filename="?([^";]+)"?/i.exec(contentDisposition)?.[1] ?? DEFAULT_REPORT_FILE_NAME
}

export const holdingsApi = {
  getStockLedger(
    walletId: string,
    holdingId: string,
    params: LedgerPageParams,
    display?: ErrorDisplay,
  ) {
    return findLedger('STOCKS', walletId, holdingId, params, display)
  },

  getCryptoLedger(
    walletId: string,
    holdingId: string,
    params: LedgerPageParams,
    display?: ErrorDisplay,
  ) {
    return findLedger('CRYPTO', walletId, holdingId, params, display)
  },

  getFundLedger(
    walletId: string,
    holdingId: string,
    params: LedgerPageParams,
    display?: ErrorDisplay,
  ) {
    return findLedger('FUNDS', walletId, holdingId, params, display)
  },

  findAll(
    params: HoldingsFilterParams & { sort?: string; page?: number; size?: number },
    display?: ErrorDisplay,
  ): Promise<PagedResponse<HoldingRow>> {
    return apiClient
      .get<PagedResponse<HoldingRow>>('/holdings', {
        params,
        paramsSerializer: REPEATED_KEYS,
        ...display,
      })
      .then((response) => response.data)
  },

  getIssuers(): Promise<string[]> {
    return apiClient.get<string[]>('/holdings/issuers').then((response) => response.data)
  },

  findAllForReport(params: HoldingsFilterParams, display?: ErrorDisplay): Promise<HoldingRow[]> {
    return apiClient
      .get<HoldingRow[]>('/holdings/report', {
        params,
        paramsSerializer: REPEATED_KEYS,
        ...display,
      })
      .then((response) => response.data)
  },

  downloadReportPdf(params: HoldingsFilterParams, signal?: AbortSignal): Promise<ReportPdf | null> {
    return apiClient
      .get<Blob>('/holdings/report/pdf', {
        params,
        paramsSerializer: REPEATED_KEYS,
        responseType: 'blob',
        signal,
        ...FAILURE_SHOWN_ON_SCREEN,
      })
      .then((response) =>
        response.status === 204
          ? null
          : {
              blob: response.data,
              fileName: reportFileName(response.headers['content-disposition']),
            },
      )
  },

  // --- Stock holdings ---

  getStockHolding(
    walletId: string,
    holdingId: string,
    display?: ErrorDisplay,
  ): Promise<StockHoldingDetail> {
    return apiClient
      .get<StockHoldingDetail>(`/wallets/${walletId}/stock-holdings/${holdingId}`, display)
      .then((response) => response.data)
  },

  createStockHolding(
    walletId: string,
    payload: {
      typeId: string
      segmentId?: string
      strategyClassId?: string
      ticker: string
      name?: string
      currentPrice?: number
      lot: { lotDate: string; quantity: number; price: number }
    },
  ): Promise<StockHoldingDetail> {
    return apiClient
      .post<StockHoldingDetail>(`/wallets/${walletId}/stock-holdings`, payload)
      .then((response) => response.data)
  },

  updateHoldingDetails(
    kind: WalletKind,
    walletId: string,
    holdingId: string,
    payload: HoldingDetailsPayload,
  ): Promise<HoldingDetail> {
    return apiClient
      .put<HoldingDetail>(
        `/wallets/${walletId}/${HOLDING_PATH[kind]}/${holdingId}/details`,
        payload,
        FAILURE_SHOWN_IN_FORM,
      )
      .then((response) => response.data)
  },

  deleteStockHolding(walletId: string, holdingId: string): Promise<void> {
    return apiClient
      .delete(`/wallets/${walletId}/stock-holdings/${holdingId}`)
      .then(() => undefined)
  },

  updateStockHolding(
    walletId: string,
    holdingId: string,
    payload: { currentPrice?: number; frozen?: boolean },
  ): Promise<StockHoldingDetail> {
    return apiClient
      .patch<StockHoldingDetail>(`/wallets/${walletId}/stock-holdings/${holdingId}`, payload)
      .then((response) => response.data)
  },

  addStockLot(
    walletId: string,
    holdingId: string,
    payload: { lotDate: string; quantity: number; price: number },
  ): Promise<LotDetail> {
    return apiClient
      .post<LotDetail>(
        `/wallets/${walletId}/stock-holdings/${holdingId}/lots`,
        payload,
        FAILURE_SHOWN_IN_FORM,
      )
      .then((response) => response.data)
  },

  // --- Crypto holdings ---

  getCryptoHolding(
    walletId: string,
    holdingId: string,
    display?: ErrorDisplay,
  ): Promise<CryptoHoldingDetail> {
    return apiClient
      .get<CryptoHoldingDetail>(`/wallets/${walletId}/crypto-holdings/${holdingId}`, display)
      .then((response) => response.data)
  },

  createCryptoHolding(
    walletId: string,
    payload: {
      typeId?: string
      segmentId?: string
      strategyClassId?: string
      ticker: string
      name?: string
      currentPrice?: number
      lot: { lotDate: string; quantity: number; price: number }
    },
  ): Promise<CryptoHoldingDetail> {
    return apiClient
      .post<CryptoHoldingDetail>(`/wallets/${walletId}/crypto-holdings`, payload)
      .then((response) => response.data)
  },

  deleteCryptoHolding(walletId: string, holdingId: string): Promise<void> {
    return apiClient
      .delete(`/wallets/${walletId}/crypto-holdings/${holdingId}`)
      .then(() => undefined)
  },

  updateCryptoHolding(
    walletId: string,
    holdingId: string,
    payload: { currentPrice?: number; frozen?: boolean },
  ): Promise<CryptoHoldingDetail> {
    return apiClient
      .patch<CryptoHoldingDetail>(`/wallets/${walletId}/crypto-holdings/${holdingId}`, payload)
      .then((response) => response.data)
  },

  addCryptoLot(
    walletId: string,
    holdingId: string,
    payload: { lotDate: string; quantity: number; price: number },
  ): Promise<LotDetail> {
    return apiClient
      .post<LotDetail>(
        `/wallets/${walletId}/crypto-holdings/${holdingId}/lots`,
        payload,
        FAILURE_SHOWN_IN_FORM,
      )
      .then((response) => response.data)
  },

  // --- Fund holdings ---

  getFundHolding(
    walletId: string,
    holdingId: string,
    display?: ErrorDisplay,
  ): Promise<FundHoldingDetail> {
    return apiClient
      .get<FundHoldingDetail>(`/wallets/${walletId}/fund-holdings/${holdingId}`, display)
      .then((response) => response.data)
  },

  createFundHolding(
    walletId: string,
    payload: {
      typeId: string
      segmentId?: string
      strategyClassId?: string
      name: string
      currentValue?: number
      administrationFeeRate?: number
      performanceFeeRate?: number
      maturityDate?: string
      issuer?: string
      liquidity?: FundLiquidity
      fgcCoverage?: FgcCoverage
      contribution: { contributionDate: string; amount: number }
    },
  ): Promise<FundHoldingDetail> {
    return apiClient
      .post<FundHoldingDetail>(`/wallets/${walletId}/fund-holdings`, payload)
      .then((response) => response.data)
  },

  deleteFundHolding(walletId: string, holdingId: string): Promise<void> {
    return apiClient.delete(`/wallets/${walletId}/fund-holdings/${holdingId}`).then(() => undefined)
  },

  updateFundHolding(
    walletId: string,
    holdingId: string,
    payload: { currentValue?: number; frozen?: boolean },
  ): Promise<FundHoldingDetail> {
    return apiClient
      .patch<FundHoldingDetail>(`/wallets/${walletId}/fund-holdings/${holdingId}`, payload)
      .then((response) => response.data)
  },

  addContribution(
    walletId: string,
    holdingId: string,
    payload: { contributionDate: string; amount: number },
  ): Promise<ContributionDetail> {
    return apiClient
      .post<ContributionDetail>(
        `/wallets/${walletId}/fund-holdings/${holdingId}/contributions`,
        payload,
        FAILURE_SHOWN_IN_FORM,
      )
      .then((response) => response.data)
  },

  deleteStockLot(walletId: string, holdingId: string, lotId: string): Promise<void> {
    return apiClient
      .delete(`/wallets/${walletId}/stock-holdings/${holdingId}/lots/${lotId}`)
      .then(() => undefined)
  },

  deleteCryptoLot(walletId: string, holdingId: string, lotId: string): Promise<void> {
    return apiClient
      .delete(`/wallets/${walletId}/crypto-holdings/${holdingId}/lots/${lotId}`)
      .then(() => undefined)
  },

  deleteFundContribution(
    walletId: string,
    holdingId: string,
    contributionId: string,
  ): Promise<void> {
    return apiClient
      .delete(`/wallets/${walletId}/fund-holdings/${holdingId}/contributions/${contributionId}`)
      .then(() => undefined)
  },

  updateStockLot(
    walletId: string,
    holdingId: string,
    lotId: string,
    payload: LotUpdatePayload,
  ): Promise<LotDetail> {
    return apiClient
      .patch<LotDetail>(
        `/wallets/${walletId}/stock-holdings/${holdingId}/lots/${lotId}`,
        payload,
        FAILURE_SHOWN_IN_FORM,
      )
      .then((response) => response.data)
  },

  updateCryptoLot(
    walletId: string,
    holdingId: string,
    lotId: string,
    payload: LotUpdatePayload,
  ): Promise<LotDetail> {
    return apiClient
      .patch<LotDetail>(
        `/wallets/${walletId}/crypto-holdings/${holdingId}/lots/${lotId}`,
        payload,
        FAILURE_SHOWN_IN_FORM,
      )
      .then((response) => response.data)
  },

  updateFundContribution(
    walletId: string,
    holdingId: string,
    contributionId: string,
    payload: ContributionUpdatePayload,
  ): Promise<ContributionDetail> {
    return apiClient
      .patch<ContributionDetail>(
        `/wallets/${walletId}/fund-holdings/${holdingId}/contributions/${contributionId}`,
        payload,
        FAILURE_SHOWN_IN_FORM,
      )
      .then((response) => response.data)
  },
}
