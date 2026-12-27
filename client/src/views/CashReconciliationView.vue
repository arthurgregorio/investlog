<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Card from '@/components/ui/Card.vue'
import CardBody from '@/components/ui/CardBody.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import CashReconciliationCard from '@/components/wallets/CashReconciliationCard.vue'
import { cashApi } from '@/api/cash'
import { invalidatePortfolio, reloadWhenPortfolioChanges } from '@/stores/invalidatePortfolio'
import { useRatesStore } from '@/stores/rates'
import { useWalletsStore } from '@/stores/wallets'
import type { CashReconciliation } from '@/types'
import LoadError from '@/components/ui/LoadError.vue'
import { useLazyResource } from '@/composables/useLazyResource'

const router = useRouter()
const walletsStore = useWalletsStore()
const ratesStore = useRatesStore()

const registered = ref<string[]>([])
const interruptedWallets = new Set<string>()
const walletsAwaitingReload = ref(new Set<string>())

const {
  data: reconciliations,
  loading,
  error,
  refresh: loadReconciliations,
} = useLazyResource<CashReconciliation[]>(
  () => cashApi.findReconciliation().then(keepingInterrupted),
  () => [],
)
const initialCount = ref(0)
const ready = ref(false)

const reconciledCount = computed(() => initialCount.value - reconciliations.value.length)

const loadFailure = computed(() => error.value ?? walletsStore.error ?? ratesStore.error)

function keepingInterrupted(latest: CashReconciliation[]): CashReconciliation[] {
  const emptied = reconciliations.value
    .filter(
      (current) =>
        interruptedWallets.has(current.walletId) &&
        latest.every((reconciliation) => reconciliation.walletId !== current.walletId),
    )
    .map((current) => ({ ...current, cash: 0, sources: [], suggestion: null }))
  return [...latest, ...emptied]
}

async function loadScreen() {
  await Promise.all([loadReconciliations(), walletsStore.load(), ratesStore.load()])
  if (!error.value) walletsAwaitingReload.value.clear()
  initialCount.value ||= reconciliations.value.length
  ready.value ||= !loadFailure.value
}

reloadWhenPortfolioChanges(loadScreen)

onMounted(loadScreen)

function onRegistered(walletId: string, descriptions: string[]) {
  interruptedWallets.delete(walletId)
  reconciliations.value = reconciliations.value.filter(
    (reconciliation) => reconciliation.walletId !== walletId,
  )
  registered.value.push(...descriptions)
  invalidatePortfolio()
}

function deductRegistered(walletId: string, registeredAmount: number) {
  if (registeredAmount === 0) return
  reconciliations.value = reconciliations.value.map((current) => {
    if (current.walletId !== walletId) return current
    const cash = Number((current.cash - registeredAmount).toFixed(2))
    return { ...current, cash, suggestion: null }
  })
}

function onInterrupted(
  walletId: string,
  descriptions: string[],
  registeredAmount: number,
  unconfirmed: boolean,
) {
  interruptedWallets.add(walletId)
  registered.value.push(...descriptions)
  deductRegistered(walletId, registeredAmount)
  if (unconfirmed) walletsAwaitingReload.value.add(walletId)
  if (unconfirmed || registeredAmount > 0) invalidatePortfolio()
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

    <LoadError v-if="loadFailure" @retry="loadScreen" />

    <template v-if="ready">
      <Card v-if="initialCount > 0" data-testid="reconciliation-progress">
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
        @registered="onRegistered(reconciliation.walletId, $event)"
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
