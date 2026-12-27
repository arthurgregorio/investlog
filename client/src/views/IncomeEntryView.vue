<script setup lang="ts">
import { computed, onMounted, ref, nextTick } from 'vue'
import { onBeforeRouteLeave, useRouter } from 'vue-router'
import { useToast } from 'buefy'
import Card from '@/components/ui/Card.vue'
import CardBody from '@/components/ui/CardBody.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import IncomeDraftList from '@/components/investments/IncomeDraftList.vue'
import IncomeEntryForm from '@/components/investments/IncomeEntryForm.vue'
import IncomeEntrySummary, {
  type WalletCashTotal,
} from '@/components/investments/IncomeEntrySummary.vue'
import IncomeModal from '@/components/investments/IncomeModal.vue'
import { incomeApi } from '@/api/income'
import { safeHtml, useConfirmDialog } from '@/composables/useConfirmDialog'
import { useAuthStore } from '@/stores/auth'
import { invalidatePortfolio, reloadWhenPortfolioChanges } from '@/stores/invalidatePortfolio'
import { refusalMessage } from '@/utils/apiErrors'
import type { IncomeDraft } from '@/utils/incomeDrafts'
import type { IncomeHolding, IncomeLineError, IncomeValues } from '@/types'
import LoadError from '@/components/ui/LoadError.vue'
import { useLazyResource } from '@/composables/useLazyResource'

const router = useRouter()
const toast = useToast()
const auth = useAuthStore()
const { confirm } = useConfirmDialog()

const {
  data: holdings,
  loading,
  error: loadFailure,
  refresh: loadHoldings,
} = useLazyResource<IncomeHolding[]>(
  () => incomeApi.findHoldings(),
  () => [],
)
const drafts = ref<IncomeDraft[]>([])
const editing = ref<IncomeDraft | null>(null)
const saving = ref(false)
const failure = ref('')
let nextKey = 0

const listed = computed(() => [...drafts.value].reverse())
const markedCount = computed(() => drafts.value.filter((draft) => draft.error).length)

const refusal = computed(() => {
  if (markedCount.value === 0) return failure.value
  return markedCount.value === 1
    ? 'Corrija ou remova o provento marcado na lista e tente de novo.'
    : 'Corrija ou remova os proventos marcados na lista e tente de novo.'
})

const totals = computed(() => {
  const byWallet = new Map<string, WalletCashTotal>()
  for (const { holding, values } of drafts.value) {
    const total = byWallet.get(holding.walletId) ?? {
      walletId: holding.walletId,
      walletName: holding.walletName,
      currency: holding.walletCurrency,
      amount: 0,
    }
    total.amount += values.grossAmount - values.tax
    byWallet.set(holding.walletId, total)
  }
  return [...byWallet.values()].sort((first, second) =>
    first.walletName.localeCompare(second.walletName, 'pt-BR'),
  )
})

reloadWhenPortfolioChanges(loadHoldings)

onMounted(loadHoldings)

function add(holding: IncomeHolding, values: IncomeValues) {
  failure.value = ''
  drafts.value.push({ key: nextKey++, holding, values })
}

function remove(draft: IncomeDraft) {
  failure.value = ''
  drafts.value = drafts.value.filter((other) => other.key !== draft.key)
}

function applyEdit(values: IncomeValues) {
  failure.value = ''
  editing.value!.values = values
  editing.value!.error = undefined
}

function lineErrorsOf(error: unknown): IncomeLineError[] {
  return (
    (error as { response?: { data?: { lineErrors?: IncomeLineError[] } } }).response?.data
      ?.lineErrors ?? []
  )
}

const refusalBox = ref<HTMLElement | null>(null)

async function register() {
  const sent = [...drafts.value]
  failure.value = ''
  saving.value = true
  try {
    await incomeApi.createMany(
      sent.map((draft) => ({ holdingId: draft.holding.id, ...draft.values })),
    )
  } catch (error) {
    for (const lineError of lineErrorsOf(error)) {
      sent[lineError.index]!.error = lineError.message
    }
    failure.value = refusalMessage(error) ?? 'Não foi possível registrar os proventos.'
    await nextTick()
    refusalBox.value?.scrollIntoView({ block: 'nearest' })
    return
  } finally {
    saving.value = false
  }
  drafts.value = []
  toast.open({
    message: sent.length === 1 ? 'Provento registrado!' : `${sent.length} proventos registrados!`,
    type: 'is-success',
  })
  await router.push({ name: 'overview-results' })
  invalidatePortfolio()
}

function unsavedMessage(count: number) {
  return count === 1
    ? safeHtml`O <strong>${count} provento</strong> da lista ainda não foi registrado e será perdido.`
    : safeHtml`Os <strong>${count} proventos</strong> da lista ainda não foram registrados e serão perdidos.`
}

onBeforeRouteLeave(() => {
  if (auth.endingSession || drafts.value.length === 0) return true
  return new Promise<boolean>((resolve) => {
    confirm({
      title: 'Sair sem registrar',
      message: unsavedMessage(drafts.value.length),
      confirmText: 'Sair',
      onConfirm: () => resolve(true),
      onCancel: () => resolve(false),
    })
  })
})
</script>

<template>
  <div class="page">
    <div>
      <b-button
        type="is-ghost"
        icon-left="arrow-left"
        size="is-small"
        data-testid="income-back"
        @click="router.push({ name: 'overview-results' })"
      >
        Resultados
      </b-button>
    </div>
    <PageHeader
      title="Registrar proventos"
      description="Dividendos, JCP e rendimentos já recebidos, inclusive de ações vendidas"
    />

    <div class="investments-body income-entry">
      <IncomeEntrySummary
        :count="drafts.length"
        :totals="totals"
        :blocked="markedCount > 0"
        :saving="saving"
        @submit="register"
      />

      <div class="investments-main is-flex is-flex-direction-column is-gap-2.5">
        <div v-if="refusal" ref="refusalBox">
          <b-message
            type="is-danger"
            has-icon
            :closable="false"
            class="mb-0"
            data-testid="income-refusal"
          >
            <strong>Nada foi registrado</strong><br />{{ refusal }}
          </b-message>
        </div>

        <Card class="mb-0 is-relative">
          <b-loading :is-full-page="false" :model-value="loading" />
          <LoadError v-if="loadFailure" @retry="loadHoldings" />
          <CardBody v-if="!loadFailure || holdings.length > 0">
            <div class="chart-title">Novo provento</div>
            <div class="sub-caption mb-4">
              Investimento, data e tipo continuam preenchidos para o próximo
            </div>
            <IncomeEntryForm :holdings="holdings" @add="add" />
          </CardBody>
        </Card>

        <IncomeDraftList :drafts="listed" @edit="editing = $event" @remove="remove" />
      </div>
    </div>

    <IncomeModal
      v-if="editing"
      :wallet-id="editing.holding.walletId"
      :holding-id="editing.holding.id"
      :wallet-name="editing.holding.walletName"
      :currency="editing.holding.walletCurrency"
      :holding-label="editing.holding.ticker"
      :entry="editing.values"
      draft
      @saved="applyEdit"
      @close="editing = null"
    />
  </div>
</template>
