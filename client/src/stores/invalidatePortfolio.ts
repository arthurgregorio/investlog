import { onScopeDispose } from 'vue'
import { useFixedIncomeStore } from '@/stores/fixedIncome'
import { useHoldingsListStore } from '@/stores/holdingsList'
import { useIncomeStore } from '@/stores/income'
import { useOverviewStore } from '@/stores/overview'
import { useReinvestmentsStore } from '@/stores/reinvestments'
import { useResultsStore } from '@/stores/results'
import { useStrategiesStore } from '@/stores/strategies'
import { useTypeLabelsStore } from '@/stores/typeLabels'
import { useTypesListStore } from '@/stores/typesList'
import { useWalletDetailStore } from '@/stores/walletDetail'
import { useWalletLedgerStore } from '@/stores/walletLedger'
import { useWalletsStore } from '@/stores/wallets'

const screenReloads = new Set<() => unknown>()

export function reloadWhenPortfolioChanges(reload: () => unknown) {
  screenReloads.add(reload)
  onScopeDispose(() => screenReloads.delete(reload))
}

function reloadScreen() {
  screenReloads.forEach((reload) => reload())
}

export function invalidatePortfolio() {
  const storesDerivedFromHoldings = [
    useOverviewStore(),
    useWalletsStore(),
    useHoldingsListStore(),
    useWalletDetailStore(),
    useWalletLedgerStore(),
    useResultsStore(),
    useIncomeStore(),
    useReinvestmentsStore(),
    useStrategiesStore(),
    useTypesListStore(),
    useTypeLabelsStore(),
    useFixedIncomeStore(),
  ]
  storesDerivedFromHoldings.forEach((store) => store.invalidate())
  reloadScreen()
}

export function invalidateConvertedAmounts() {
  useOverviewStore().invalidate()
  useResultsStore().invalidate()
  useFixedIncomeStore().invalidate()
  reloadScreen()
}
