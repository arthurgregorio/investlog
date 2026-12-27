<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useToast } from 'buefy'
import CurrencyRateRow from '@/components/settings/CurrencyRateRow.vue'
import PriceSyncActions from '@/components/settings/PriceSyncActions.vue'
import SettingsSection from '@/components/settings/SettingsSection.vue'
import SnapshotRetentionField from '@/components/settings/SnapshotRetentionField.vue'
import DemoModeNotice from '@/components/ui/DemoModeNotice.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import { invalidateConvertedAmounts } from '@/stores/invalidatePortfolio'
import { useRatesStore } from '@/stores/rates'
import { useConfigurationsStore } from '@/stores/configurations'
import { useAuthStore } from '@/stores/auth'
import { BASE_CURRENCY } from '@/utils/baseCurrency'
import LoadError from '@/components/ui/LoadError.vue'

const SYNC_TOGGLES = [
  {
    key: 'stock_price_sync_enabled',
    label: 'Atualizar preços das ações brasileiras automaticamente',
  },
  { key: 'crypto_price_sync_enabled', label: 'Atualizar preços das criptomoedas automaticamente' },
  { key: 'usd_price_sync_enabled', label: 'Atualizar cotação do dólar automaticamente' },
  {
    key: 'ipca_sync_enabled',
    label: 'Atualizar o índice de inflação (IPCA) automaticamente',
  },
  { key: 'wallet_snapshot_enabled', label: 'Registrar o valor das carteiras ao fim do dia' },
]

const toast = useToast()
const ratesStore = useRatesStore()
const configurationsStore = useConfigurationsStore()
const auth = useAuthStore()

const demoModeEnabled = computed(() => auth.session?.demoModeEnabled === true)
const switchesRevision = ref(0)

onMounted(() => {
  Promise.all([ratesStore.load(), configurationsStore.load()])
})

async function setSyncEnabled(key: string, enabled: boolean) {
  try {
    await configurationsStore.updateConfiguration(key, enabled ? 'true' : 'false')
  } catch {
    switchesRevision.value += 1
    return
  }
  toast.open({
    message: enabled ? 'Rotina automática ativada.' : 'Rotina automática desativada.',
    type: 'is-success',
  })
}

async function updateRate(currencyCode: string, rate: number) {
  await ratesStore.upsertRate(currencyCode, rate)
  invalidateConvertedAmounts()
  toast.open({ message: 'Taxa de conversão atualizada.', type: 'is-success' })
}
</script>

<template>
  <div class="page page-narrow">
    <PageHeader
      title="Preços e Moedas"
      description="Defina as taxas de conversão e a sincronização automática de preços."
    />

    <DemoModeNotice v-if="demoModeEnabled">
      As rotinas automáticas e as ações administrativas não podem ser usadas.
    </DemoModeNotice>

    <SettingsSection
      title="Moeda base e conversão"
      :description="`A visão consolidada converte cada carteira para ${BASE_CURRENCY} usando estas taxas.`"
      :loading="ratesStore.loading"
    >
      <template #aside>
        <span data-testid="base-currency-chip" class="base-chip">
          <b-icon icon="repeat" size="is-small" />Base <b>{{ BASE_CURRENCY }}</b>
        </span>
      </template>
      <LoadError v-if="ratesStore.error" @retry="ratesStore.load()" />
      <template v-else>
        <CurrencyRateRow
          v-for="rate in ratesStore.rates"
          :key="rate.currencyCode"
          :rate="rate"
          @commit="updateRate(rate.currencyCode, $event)"
        />
      </template>
    </SettingsSection>

    <SettingsSection
      title="Rotinas automáticas"
      description="Ative ou desative funções do sistema."
      :loading="configurationsStore.loading"
    >
      <LoadError v-if="configurationsStore.error" @retry="configurationsStore.load()" />
      <template v-else>
        <b-switch
          v-for="(toggle, index) in SYNC_TOGGLES"
          :key="`${toggle.key}-${switchesRevision}`"
          :class="{ 'pb-3': index < SYNC_TOGGLES.length - 1 }"
          :model-value="configurationsStore.values[toggle.key] === 'true'"
          :disabled="demoModeEnabled"
          @update:model-value="(enabled: boolean) => setSyncEnabled(toggle.key, enabled)"
        >
          {{ toggle.label }}
        </b-switch>
        <SnapshotRetentionField :disabled="demoModeEnabled" />
      </template>
    </SettingsSection>

    <SettingsSection
      title="Ações administrativas"
      description="Execute ações manuais de manutenção quando necessário."
    >
      <PriceSyncActions :disabled="demoModeEnabled" />
    </SettingsSection>
  </div>
</template>
