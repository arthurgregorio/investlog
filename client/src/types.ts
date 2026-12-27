/* InvestLog domain types — API response shapes and shared presentation types. */

import type { MdiIconName } from '@/components/ui/mdiIcons'

/** The three wallet/holding categories. */
export type WalletKind = 'STOCKS' | 'CRYPTO' | 'FUNDS'

export interface WalletTypeMeta {
  label: string
  accent: string
  icon: MdiIconName
}

/** Accent keys map to the [data-accent] CSS variants. */
export type AccentKey = 'blue' | 'indigo' | 'teal' | 'yellow'

// --- API response types (match backend response payloads exactly) ---

export interface WalletResponse {
  id: string
  name: string
  kind: WalletKind
  currency: string
  holdingCount: number
  totalInvested: number
  currentValue: number | null
  gain: number | null
  gainPct: number | null
  cash: number
  cashReconciled: boolean
  createdAt: string
}

export type FundLiquidity = 'DAILY' | 'AT_MATURITY'

export type FgcCoverage = 'COVERED' | 'NOT_COVERED' | 'TREASURY'

export interface FundAttributes {
  issuer?: string | null
  liquidity?: FundLiquidity | null
  fgcCoverage?: FgcCoverage | null
  valueUpdatedOn?: string | null
  daysSinceValueUpdate?: number | null
}

export interface HoldingRow extends FundAttributes {
  id: string
  maturityDate: string | null
  daysToMaturity: number | null
  kind: WalletKind
  name: string
  ticker: string | null
  typeLabel: string | null
  segmentLabel: string | null
  walletId: string
  walletName: string
  walletCurrency: string
  quantity: number | null
  costBasis: number
  currentPrice: number | null
  currentValue: number | null
  gain: number | null
  gainPct: number | null
  frozen: boolean
  strategyId?: string | null
  strategyName?: string | null
  strategyClassId?: string | null
  strategyClassName?: string | null
}

export interface KindSummary {
  kind: string
  holdingCount: number
  walletCount: number
  totalCostBasis: number
  totalCurrentValue: number
  totalGain: number
  totalGainPct: number | null
}

export interface PortfolioSummary {
  displayCurrency: string
  totalCostBasis: number
  totalCurrentValue: number
  totalCash: number
  totalGain: number
  totalGainPct: number | null
  positionsValue: number
  ownMoney: number
  realizedProfit: number
  lifetimeResult: number
  lifetimeResultPct: number | null
  unpricedHoldingCount: number
  cashWalletCount: number
  kindSummaries: KindSummary[]
}

export interface SeriesPoint {
  month: string // "YYYY-MM"
  ownMoney: number
  reinvestedProfit: number
  totalInvested: number
  result: number
  marketValued: boolean
}

export interface MonthMover {
  kind: WalletKind
  ticker: string | null
  name: string | null
  changePct: number
}

export interface MonthSummary {
  month: string // "YYYY-MM"
  contributions: number
  realizedProfit: number
  income: number
  currentResultChange: number | null
  bestMover: MonthMover | null
  worstMover: MonthMover | null
}

export interface AssetType {
  id: string
  name: string
  usageCount: number
}

export type HoldingType = AssetType & { kinds: WalletKind[] }

export interface CurrencyRate {
  currencyCode: string
  rate: number
}

export interface LotDetail {
  id: string
  lotDate: string // ISO yyyy-mm-dd
  quantity: number
  price: number
}

export interface ContributionDetail {
  id: string
  contributionDate: string // ISO yyyy-mm-dd
  amount: number
}

/** One recorded exit from a holding. */
export type ResultType = 'WITHDRAWAL' | 'REINVESTMENT'

export type IncomeType = 'DIVIDEND' | 'INTEREST_ON_EQUITY' | 'DISTRIBUTION'

export type LedgerEntryType = 'PURCHASE' | ResultType | 'INCOME'

export interface HoldingLedgerEntry {
  id: string
  type: LedgerEntryType
  date: string
  quantity: number | null
  unitPrice: number | null
  grossAmount: number | null
  fees: number | null
  taxes: number | null
  netAmount: number
  profit: number | null
  incomeType: IncomeType | null
}

export interface Slice<T> {
  content: T[]
  number: number
  last: boolean
}

export interface HoldingHistorySummary {
  movementCount: number
  firstPurchaseDate: string | null
  realizedProfit: number | null
}

export interface StockHoldingDetail extends Partial<HoldingStrategyTags>, HoldingHistorySummary {
  id: string
  walletId: string
  typeId: string
  typeName: string
  segmentId: string | null
  segmentName: string | null
  ticker: string
  name: string
  currentPrice: number | null
  frozen: boolean
  incomeTotal: number | null
  lastIncomeType: IncomeType | null
}

export interface CryptoHoldingDetail extends Partial<HoldingStrategyTags>, HoldingHistorySummary {
  id: string
  walletId: string
  typeId: string | null
  typeName: string | null
  segmentId: string | null
  segmentName: string | null
  ticker: string
  name: string
  currentPrice: number | null
  frozen: boolean
}

export interface FundHoldingDetail
  extends Partial<HoldingStrategyTags>, HoldingHistorySummary, FundAttributes {
  id: string
  walletId: string
  typeId: string
  typeName: string
  segmentId: string | null
  segmentName: string | null
  name: string
  currentValue: number | null
  administrationFeeRate: number | null
  performanceFeeRate: number | null
  maturityDate: string | null
  daysToMaturity: number | null
  frozen: boolean
}

export type HoldingDetail = StockHoldingDetail | CryptoHoldingDetail | FundHoldingDetail

/** One recorded exit from a position — a row of `GET /results`. */
export interface ResultRow {
  id: string
  kind: WalletKind
  resultType: ResultType
  holdingName: string
  ticker: string | null
  walletId: string
  walletName: string
  walletCurrency: string
  resultDate: string
  quantity: number | null
  grossAmount: number
  fees: number
  taxes: number
  costBasis: number
  netAmount: number
  profit: number
}

/** Realised totals over every recorded result, in the user's display currency — `GET /results/summary`. */
export interface ResultSummary {
  displayCurrency: string
  totalWithdrawn: number
  totalNetReceived: number
  totalProfit: number
  totalFees: number
  totalTaxes: number
  totalIncome: number
  exitCount: number
}

/** One end of a reinvestment: the holding it left or the holding it landed in. */
export interface ReinvestmentSide {
  holdingId: string
  kind: WalletKind
  name: string
  ticker: string | null
  walletId: string
  walletName: string
}

/** One recorded reinvestment — a row of `GET /reinvestments`. */
export interface ReinvestmentRow {
  id: string
  reinvestmentDate: string
  currency: string
  source: ReinvestmentSide
  destination: ReinvestmentSide
  quantity: number | null
  grossAmount: number
  fees: number
  taxes: number
  amount: number
  profit: number
}

/** One end-of-day point of a wallet's value history. */
export interface WalletSnapshotPoint {
  snapshotDate: string
  currentValue: number
  totalInvested: number
  gain: number
  gainPct: number
}

/** The best or worst performing holding in a wallet. */
export interface WalletPerformer {
  id: string
  name: string
  ticker: string | null
  kind: WalletKind
  gain: number
  gainPct: number
}

export interface WalletActivity {
  lastTransactionDate: string | null
  lastTransactionName: string | null
  lastTransactionAmount: number | null
  transactionCount: number
  walletAgeInDays: number | null
  investmentCount: number
}

/** Everything the wallet detail page shows, from `GET /wallets/{id}/detail`. */
export interface WalletDetail {
  id: string
  name: string
  kind: WalletKind
  currency: string
  currentValue: number
  cash: number
  totalInvested: number
  gain: number
  gainPct: number | null
  series: WalletSnapshotPoint[]
  dayChange: number | null
  weekChange: number | null
  monthChange: number | null
  bestPerformer: WalletPerformer | null
  worstPerformer: WalletPerformer | null
  largestHoldingName: string | null
  largestHoldingShare: number | null
  activity: WalletActivity
}

export interface PagedResponse<T> {
  content: T[]
  page: {
    size: number
    number: number
    totalElements: number
    totalPages: number
  }
}

export type UserRole = 'ADMIN' | 'USER'

export type UserStatus = 'PENDING' | 'APPROVED' | 'BLOCKED'

export interface SessionResponse {
  name: string
  email: string
  role: UserRole
  status: UserStatus
  authProvider: 'LOCAL' | 'GOOGLE'
  demoModeEnabled: boolean
}

export type MailSecurity = 'NONE' | 'STARTTLS' | 'SSL_TLS'

export interface MailSettingsResponse {
  enabled: boolean
  configured: boolean
  host: string | null
  port: number | null
  security: MailSecurity
  username: string | null
  passwordSet: boolean
  fromAddress: string | null
  fromName: string | null
  publicUrl: string | null
  updatedAt: string
}

export interface MailSettingsRequest {
  host: string
  port: number | null
  security: MailSecurity
  username: string | null
  password: string | null
  fromAddress: string
  fromName: string
  publicUrl: string
}

export interface AuthConfigResponse {
  googleAuthEnabled: boolean
  demoModeEnabled: boolean
  passwordRecoveryEnabled: boolean
}

export interface UserAdminResponse {
  id: string
  name: string
  email: string
  role: UserRole
  status: UserStatus
  authProvider: 'LOCAL' | 'GOOGLE'
  totpEnabled: boolean
}

export interface TotpEnrollResponse {
  secretKey: string
  qrCodeDataUri: string
}

export interface TrustedDeviceResponse {
  id: string
  label: string
  lastUsedAt: string
  expiresAt: string
}

export type LoginOutcome =
  | { status: 'authenticated'; session: SessionResponse }
  | { status: 'needs_enrollment' }
  | { status: 'totp_required' }
  | { status: 'invalid_totp_code' }

export interface ProfileResponse {
  name: string
  email: string
  avatarUrl: string | null
  accentColor: string
  preferredCurrency: string
}

export interface ProfileUpdateRequest {
  accentColor?: string
  preferredCurrency?: string
}

export type PeriodicReportFrequency = 'DAILY' | 'WEEKLY' | 'BIWEEKLY' | 'DISABLED'

export interface IssuerExposure {
  issuer: string
  fundCount: number
  coveredAmount: number
  notCoveredAmount: number
  totalAmount: number
  netWorthPercentage: number | null
  treasury: boolean
  fgcExcessAmount: number
  fgcRemainingAmount: number | null
  concentrationPercentage: number | null
  overConcentration: boolean
}

export interface FixedIncomeFund {
  holdingId: string
  walletId: string
  name: string
  issuer: string | null
  maturityDate: string | null
  daysToMaturity: number | null
  currentValue: number
}

export interface FixedIncomeSummary {
  currency: string
  netWorth: number
  fgcLimit: number
  concentration: { enabled: boolean; limitPercentage: number }
  withIssuer: { amount: number; issuerCount: number; fundCount: number }
  covered: { guaranteedAmount: number; excessAmount: number }
  maturingIn12Months: { amount: number; fundCount: number; nextMaturityDate: string | null }
  withoutIssuer: { amount: number; fundCount: number }
  issuers: IssuerExposure[]
  funds: FixedIncomeFund[]
}

export interface NotificationPreferencesResponse {
  periodicReportFrequency: PeriodicReportFrequency
  monthEndReportEnabled: boolean
  frozenAlertEnabled: boolean
  frozenAlertMinimumGainPercentage: number
  maturityAlertEnabled: boolean
  maturityAlertDaysBefore: number
  concentrationAlertEnabled: boolean
  concentrationAlertLimitPercentage: number
  emailConfigured: boolean
}

export type NotificationPreferencesRequest = Omit<
  NotificationPreferencesResponse,
  'emailConfigured'
>

export interface ConfigurationResponse {
  key: string
  value: string
  updatedAt: string
}

export type WalletLedgerEventType =
  | 'PURCHASE'
  | 'CONTRIBUTION'
  | 'WITHDRAWAL'
  | 'REINVESTMENT'
  | 'MOVE_IN'
  | 'MOVE_OUT'
  | 'TRANSFER_IN'
  | 'TRANSFER_OUT'
  | 'CASH_WITHDRAWAL'
  | 'INCOME'

/** One event that touched a wallet — a row of `GET /wallets/{id}/ledger`. */
export interface WalletLedgerEntry {
  id: string
  date: string
  type: WalletLedgerEventType
  kind: WalletKind
  holdingId: string | null
  holdingName: string | null
  ticker: string | null
  quantity: number | null
  amount: number | null
  profit: number | null
  counterpartName: string | null
  originalAmount: number | null
  originalCurrency: string | null
  rate: number | null
  cashUsed: number | null
  newMoney: number | null
  cashBalance: number
  incomeType: IncomeType | null
  tax: number | null
}

export interface CashSource {
  resultId: string
  date: string
  holdingName: string
  ticker: string | null
  amount: number
  type: 'WITHDRAWAL' | 'INCOME'
  incomeType: IncomeType | null
}

export interface CashSuggestion {
  walletId: string
  walletName: string
  walletCurrency: string
  holdingName: string
  ticker: string | null
  purchaseDate: string
  newMoney: number
  rate: number
}

export interface CashReconciliation {
  walletId: string
  walletName: string
  kind: WalletKind
  currency: string
  cash: number
  sources: CashSource[]
  suggestion: CashSuggestion | null
}

export interface HoldingStrategyTags {
  strategyId: string
  strategyName: string
  strategyClassId: string
  strategyClassName: string
}

export interface StrategyClass {
  id: string
  name: string
  targetPercentage: number | null
  position: number
  default: boolean
  holdingCount: number
  typedCount: number
  typedPercentageSum: number
  blankSharePercentage: number | null
}

export interface Strategy {
  id: string
  name: string
  default: boolean
  holdingCount: number
  classes: StrategyClass[]
}

export interface ClassHolding {
  kind: WalletKind
  id: string
  walletId: string
  walletName: string
  ticker: string | null
  name: string
  typeLabel: string | null
  segmentLabel: string | null
  frozen: boolean
  maturityDate: string | null
  daysToMaturity: number | null
  targetPercentage: number | null
  effectiveTargetPercentage: number
}

export interface HoldingAllocation {
  kind: WalletKind
  id: string
  walletId: string
  walletName: string
  ticker: string | null
  name: string
  typeLabel: string | null
  segmentLabel: string | null
  frozen: boolean
  maturityDate: string | null
  daysToMaturity: number | null
  targetPercentage: number
  typed: boolean
  actualPercentage: number
  driftPercentagePoints: number
  driftValue: number
  value: number
}

export interface SegmentAllocation {
  label: string
  value: number
  classPercentage: number
  strategyPercentage: number
}

export interface ClassAllocation {
  id: string
  name: string
  targetPercentage: number
  actualPercentage: number
  driftPercentagePoints: number
  driftValue: number
  value: number
  holdings: HoldingAllocation[]
  segments: SegmentAllocation[]
}

export interface StrategyAllocation {
  strategyId: string
  strategyName: string
  displayCurrency: string
  totalValue: number
  classes: ClassAllocation[]
  unassignedHoldingCount: number
  unassignedValue: number
}

export type LeftOutReason = 'FROZEN' | 'ABOVE_TARGET_IN_CLASS' | 'CLASS_ABOVE_TARGET'

export interface HoldingContribution {
  kind: WalletKind
  id: string
  walletId: string
  walletName: string
  ticker: string | null
  name: string
  maturityDate: string | null
  daysToMaturity: number | null
  amount: number
}

export interface ClassContribution {
  id: string
  name: string
  targetPercentage: number
  percentageBefore: number
  percentageAfter: number
  amount: number
  holdings: HoldingContribution[]
}

export interface LeftOutHolding {
  kind: WalletKind
  id: string
  walletId: string
  walletName: string
  ticker: string | null
  name: string
  maturityDate: string | null
  daysToMaturity: number | null
  className: string
  reason: LeftOutReason
}

export interface ContributionPlan {
  strategyId: string
  displayCurrency: string
  amount: number
  totalValueBefore: number
  totalValueAfter: number
  classes: ClassContribution[]
  leftOut: LeftOutHolding[]
}

// --- Stock income: dividends, JCP and FII distributions ---

export type IncomeHoldingStatus = 'ACTIVE' | 'COMPLETED'

export interface IncomeValues {
  incomeDate: string
  type: IncomeType
  grossAmount: number
  tax: number
}

export interface IncomePayment extends IncomeValues {
  holdingId: string
}

export interface IncomeRow extends IncomeValues {
  id: string
  holdingId: string
  ticker: string
  holdingName: string
  holdingStatus: IncomeHoldingStatus
  walletId: string
  walletName: string
  walletCurrency: string
  netAmount: number
}

export interface IncomeHolding {
  id: string
  walletId: string
  walletName: string
  walletCurrency: string
  ticker: string
  name: string
  status: IncomeHoldingStatus
}

export interface IncomeLineError {
  index: number
  message: string
}

export type GoalType = 'NET_WORTH' | 'MONTHLY_INCOME' | 'EMERGENCY_RESERVE'

export type GoalStatus =
  'REACHED' | 'MISSING' | 'UNREACHABLE' | 'NONE' | 'ON_TRACK' | 'AHEAD' | 'BEHIND'

export interface Goal {
  type: GoalType
  targetAmount: number | null
  monthlyIncome: number | null
  incomeYield: number | null
  monthlyCost: number | null
  coverageMonths: number | null
  monthlyContribution: number | null
  realReturn: number | null
  startDate: string | null
  anchorDate: string | null
  startValue: number | null
}

export interface GoalPayload {
  type: GoalType
  targetAmount?: number
  monthlyIncome?: number
  incomeYield?: number
  monthlyCost?: number
  coverageMonths?: number
  monthlyContribution?: number
  realReturn?: number
  startDate?: string
}

export interface GoalPoint {
  date: string
  real: number | null
  nominal: number | null
}

export interface GoalProgress {
  currentValue: number
  percentage: number
  status: GoalStatus
  requiredAmount: number | null
  averageMonthlyIncome: number | null
  coveredMonths: number | null
  missingMonths: number | null
  missingAmount: number | null
  forecastMonth: string | null
  plannedMonth: string | null
  plannedToday: number | null
  nominalReturn: number | null
  inflation: number | null
  realReturn: number | null
  returnSince: string | null
  recording: boolean
  firstRecordDate: string | null
  ipca: { syncEnabled: boolean; lastMonth: string | null }
  actual: GoalPoint[]
  planned: GoalPoint[]
  projection: GoalPoint[]
}

export type GoalDetail = GoalProgress & { goal: Goal }

export type StrategyGoal = GoalDetail | { goal: null }

export interface GoalListEntry {
  strategyId: string
  type: GoalType
  percentage: number
  status: GoalStatus
  currentValue: number
  targetAmount: number | null
  requiredAmount: number | null
  monthlyIncome: number | null
  coveredMonths: number | null
  coverageMonths: number | null
  missingMonths: number | null
  forecastMonth: string | null
}
