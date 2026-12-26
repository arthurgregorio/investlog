import { beforeEach, describe, expect, it, vi } from 'vitest'
import { effectScope } from 'vue'
import { createTestingPinia } from '@pinia/testing'
import {
  invalidateConvertedAmounts,
  invalidatePortfolio,
  reloadWhenPortfolioChanges,
} from './invalidatePortfolio'
import { useHoldingsListStore } from './holdingsList'
import { useIncomeStore } from './income'
import { useOverviewStore } from './overview'
import { useReinvestmentsStore } from './reinvestments'
import { useResultsStore } from './results'
import { useStrategiesStore } from './strategies'
import { useTypeLabelsStore } from './typeLabels'
import { useTypesListStore } from './typesList'
import { useWalletDetailStore } from './walletDetail'
import { useWalletLedgerStore } from './walletLedger'
import { useWalletsStore } from './wallets'

const derivedStores = [
  useOverviewStore,
  useWalletsStore,
  useHoldingsListStore,
  useWalletDetailStore,
  useWalletLedgerStore,
  useResultsStore,
  useIncomeStore,
  useReinvestmentsStore,
  useStrategiesStore,
  useTypesListStore,
  useTypeLabelsStore,
]

describe('invalidatePortfolio', () => {
  beforeEach(() => {
    createTestingPinia()
  })

  it('marks every store derived from holdings as not loaded', () => {
    invalidatePortfolio()

    for (const useStore of derivedStores) {
      expect(useStore().invalidate).toHaveBeenCalledOnce()
    }
  })

  it('drops only the amounts the server converted on a currency change', () => {
    invalidateConvertedAmounts()

    expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
    expect(useResultsStore().invalidate).toHaveBeenCalledOnce()
    expect(useStrategiesStore().invalidate).not.toHaveBeenCalled()
  })

  it('reloads the screens on show, until their scope is disposed', () => {
    const reload = vi.fn()
    const screen = effectScope()
    screen.run(() => reloadWhenPortfolioChanges(reload))

    invalidatePortfolio()
    invalidateConvertedAmounts()
    screen.stop()
    invalidatePortfolio()

    expect(reload).toHaveBeenCalledTimes(2)
  })
})
