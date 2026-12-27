import { useConfigurationsStore } from '@/stores/configurations'
import { useCurrencyStore } from '@/stores/currency'
import { useFixedIncomeStore } from '@/stores/fixedIncome'
import { useGoalsStore } from '@/stores/goals'
import { useHoldingsListStore } from '@/stores/holdingsList'
import { useIncomeStore } from '@/stores/income'
import { useMailSettingsStore } from '@/stores/mailSettings'
import { useNotificationPreferencesStore } from '@/stores/notificationPreferences'
import { useOverviewStore } from '@/stores/overview'
import { useRatesStore } from '@/stores/rates'
import { useReinvestmentsStore } from '@/stores/reinvestments'
import { useResultsStore } from '@/stores/results'
import { useStrategiesStore } from '@/stores/strategies'
import { useTrustedDevicesStore } from '@/stores/trustedDevices'
import { useProfileStore } from '@/stores/profile'
import { useTypeLabelsStore } from '@/stores/typeLabels'
import { useTypesListStore } from '@/stores/typesList'
import { useUsersAdminStore } from '@/stores/usersAdmin'
import { useWalletDetailStore } from '@/stores/walletDetail'
import { useWalletLedgerStore } from '@/stores/walletLedger'
import { useWalletsStore } from '@/stores/wallets'

export function resetUserStores() {
  useWalletsStore().reset()
  useFixedIncomeStore().reset()
  useHoldingsListStore().reset()
  useOverviewStore().reset()
  useWalletDetailStore().reset()
  useWalletLedgerStore().reset()
  useResultsStore().reset()
  useIncomeStore().reset()
  useStrategiesStore().reset()
  useGoalsStore().reset()
  useReinvestmentsStore().reset()
  useTypesListStore().reset()
  useRatesStore().reset()
  useCurrencyStore().reset()
  useUsersAdminStore().reset()
  useConfigurationsStore().reset()
  useMailSettingsStore().reset()
  useTrustedDevicesStore().reset()
  useNotificationPreferencesStore().reset()
  useProfileStore().reset()
  useTypeLabelsStore().reset()
}
