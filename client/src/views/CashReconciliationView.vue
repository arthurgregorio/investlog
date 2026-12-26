<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Card from '@/components/ui/Card.vue'
import CardBody from '@/components/ui/CardBody.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import CashReconciliationCard from '@/components/wallets/CashReconciliationCard.vue'
import { cashApi } from '@/api/cash'
import { useRatesStore } from '@/stores/rates'
import { useWalletsStore } from '@/stores/wallets'
import type { CashReconciliation } from '@/types'

const router = useRouter()
const walletsStore = useWalletsStore()
const ratesStore = useRatesStore()

const reconciliations = ref<CashReconciliation[]>([])
const initialCount = ref(0)
const loading = ref(false)
const loaded = ref(false)
const registered = ref<string[]>([])
const walletsAwaitingReload = ref(new Set<string>())

const reconciledCount = computed(() => initialCount.value - reconciliations.value.length)

async function loadReconciliations() {
  loading.value = true
  try {
    reconciliations.value = await cashApi.findReconciliation()
    loaded.value = true
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await Promise.all([loadReconciliations(), walletsStore.load(), ratesStore.load()])
  initialCount.value = reconciliations.value.length
})

async function onRegistered(walletId: string, descriptions: string[]) {
  registered.value.push(...descriptions)
  reconciliations.value = reconciliations.value.filter((current) => current.walletId !== walletId)
  await Promise.allSettled([loadReconciliations(), walletsStore.refresh()])
}

function deductRegistered(walletId: string, registeredAmount: number) {
  if (registeredAmount === 0) return
  reconciliations.value = reconciliations.value.map((current) => {
    if (current.walletId !== walletId) return current
    const cash = Number((current.cash - registeredAmount).toFixed(2))
    return { ...current, cash, suggestion: null }
  })
}

async function reloadWallet(walletId: string) {
  const [latest] = await Promise.allSettled([cashApi.findReconciliation(), walletsStore.refresh()])
  if (latest.status === 'rejected') return
  walletsAwaitingReload.value.delete(walletId)
  const reloaded = latest.value.find((reconciliation) => reconciliation.walletId === walletId)
  reconciliations.value = reconciliations.value.map((current) => {
    if (current.walletId !== walletId) return current
    return reloaded ?? { ...current, cash: 0, sources: [], suggestion: null }
  })
}

async function onInterrupted(
  walletId: string,
  descriptions: string[],
  registeredAmount: number,
  unconfirmed: boolean,
) {
  registered.value.push(...descriptions)
  deductRegistered(walletId, registeredAmount)
  if (unconfirmed) walletsAwaitingReload.value.add(walletId)
  await reloadWallet(walletId)
}
</script>

<template>
  <div class="page">
    <b-loading :is-full-page="false" :model-value="loading" />

    <div>
      <b-button
        type="is-ghost"
        icon-left="arrow-left"
        size="is-small"
        @click="router.push({ name: 'wallets' })"
      >
        Carteiras
      </b-button>
    </div>

    <PageHeader
      title="Conciliar caixa"
      description="Informe para onde foi o dinheiro dos resgates e proventos"
    />

    <template v-if="loaded">
      <Card v-if="initialCount > 0" class="mb-0" data-testid="reconciliation-progress">
        <CardBody>
          <div class="is-flex is-justify-content-space-between is-size-7 mb-2">
            <strong>{{ reconciledCount }} de {{ initialCount }} carteiras conciliadas</strong>
          </div>
          <progress
            class="progress is-success is-small mb-0"
            :value="reconciledCount"
            :max="initialCount"
          />
        </CardBody>
      </Card>

      <CashReconciliationCard
        v-for="reconciliation in reconciliations"
        :key="reconciliation.walletId"
        :reconciliation="reconciliation"
        :awaiting-reload="walletsAwaitingReload.has(reconciliation.walletId)"
        @reload="reloadWallet(reconciliation.walletId)"
        @registered="(descriptions) => onRegistered(reconciliation.walletId, descriptions)"
        @interrupted="
          (descriptions, registeredAmount, unconfirmed) =>
            onInterrupted(reconciliation.walletId, descriptions, registeredAmount, unconfirmed)
        "
      />

      <b-message
        v-if="reconciliations.length === 0"
        type="is-success"
        has-icon
        class="mb-0"
        data-testid="reconciliation-done"
      >
        <strong>Todo o caixa está conciliado.</strong>
        <ul v-if="registered.length > 0" class="mt-2" data-testid="reconciliation-registered">
          <li v-for="description in registered" :key="description">{{ description }}</li>
        </ul>
        <p class="mt-2">
          <RouterLink :to="{ name: 'overview' }">Ver a visão geral</RouterLink>
        </p>
      </b-message>
    </template>
  </div>
</template>
