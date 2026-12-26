import type { Goal, GoalDetail, GoalListEntry } from '@/types'

export function goal(overrides: Partial<Goal> = {}): Goal {
  return {
    type: 'NET_WORTH',
    targetAmount: 500000,
    monthlyIncome: null,
    incomeYield: null,
    monthlyCost: null,
    coverageMonths: null,
    monthlyContribution: 2000,
    realReturn: 4,
    startDate: '2025-01-01',
    anchorDate: '2025-01-01',
    startValue: 250000,
    ...overrides,
  }
}

export function incomeGoal(overrides: Partial<Goal> = {}): Goal {
  return goal({
    type: 'MONTHLY_INCOME',
    targetAmount: null,
    monthlyIncome: 1500,
    incomeYield: 6,
    monthlyContribution: 1000,
    realReturn: 5,
    ...overrides,
  })
}

export function reserveGoal(overrides: Partial<Goal> = {}): Goal {
  return goal({
    type: 'EMERGENCY_RESERVE',
    targetAmount: null,
    monthlyCost: 8000,
    coverageMonths: 12,
    monthlyContribution: null,
    realReturn: null,
    startDate: null,
    anchorDate: null,
    startValue: null,
    ...overrides,
  })
}

export function goalDetail(overrides: Partial<GoalDetail> = {}): GoalDetail {
  return {
    goal: goal(),
    currentValue: 341044.15,
    percentage: 68,
    status: 'AHEAD',
    requiredAmount: null,
    averageMonthlyIncome: null,
    coveredMonths: null,
    missingMonths: null,
    missingAmount: null,
    forecastMonth: '2030-12',
    plannedMonth: '2031-08',
    plannedToday: 317000,
    nominalReturn: 19.7912,
    inflation: 9.0811,
    realReturn: 9.8192,
    returnSince: '2025-01-01',
    recording: true,
    firstRecordDate: '2025-01-01',
    ipca: { syncEnabled: true, lastMonth: '2026-11' },
    actual: [
      { date: '2025-01-31', real: 272000, nominal: 250000 },
      { date: '2026-12-26', real: 341044.15, nominal: 341044.15 },
    ],
    planned: [
      { date: '2025-01-01', real: 272000, nominal: 250000 },
      { date: '2027-01-01', real: 345000, nominal: 345000 },
    ],
    projection: [
      { date: '2026-12-26', real: 341044.15, nominal: null },
      { date: '2030-12-26', real: 501000, nominal: null },
    ],
    ...overrides,
  }
}

export function goalListEntry(overrides: Partial<GoalListEntry> = {}): GoalListEntry {
  return {
    strategyId: 'strategy-long',
    type: 'NET_WORTH',
    percentage: 68,
    status: 'AHEAD',
    currentValue: 341044.15,
    targetAmount: 500000,
    requiredAmount: null,
    monthlyIncome: null,
    coveredMonths: null,
    coverageMonths: null,
    missingMonths: null,
    forecastMonth: '2030-12',
    ...overrides,
  }
}
