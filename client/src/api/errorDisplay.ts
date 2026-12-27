import type { AxiosRequestConfig } from 'axios'

export type ErrorDisplay = Pick<AxiosRequestConfig, 'inlineErrorStatuses'>

export const FAILURE_SHOWN_ON_SCREEN: ErrorDisplay = { inlineErrorStatuses: 'any' }
