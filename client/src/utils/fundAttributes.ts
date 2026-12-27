import type { FgcCoverage, FundLiquidity } from '@/types'

export const LIQUIDITY_LABELS: Record<FundLiquidity, string> = {
  DAILY: 'Diária',
  AT_MATURITY: 'No vencimento',
}

export const FGC_COVERAGE_OPTION_LABELS: Record<FgcCoverage, string> = {
  COVERED: 'Coberto pelo FGC',
  NOT_COVERED: 'Sem cobertura',
  TREASURY: 'Tesouro Nacional',
}

export const FGC_COVERAGE_LABELS: Record<FgcCoverage, string> = {
  COVERED: 'Coberto',
  NOT_COVERED: 'Sem cobertura',
  TREASURY: 'Tesouro Nacional',
}
