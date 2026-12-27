<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { isAxiosError } from 'axios'
import EntityCard from '@/components/ui/EntityCard.vue'
import DateInput from '@/components/ui/DateInput.vue'
import NumberInput from '@/components/ui/NumberInput.vue'
import SegmentedControl from '@/components/ui/SegmentedControl.vue'
import { cashApi } from '@/api/cash'
import { fmt } from '@/composables/useFormat'
import { useRatesStore } from '@/stores/rates'
import { useWalletsStore } from '@/stores/wallets'
import { problemDetailMessage } from '@/utils/apiErrors'
import { crossRate } from '@/utils/crossRate'
import { toIsoDate } from '@/utils/isoDate'
import { INCOME_TYPE_LABELS } from '@/utils/incomeLabels'
import { WALLET_TYPES, walletOptionLabel } from '@/utils/walletTypes'
import type { CashReconciliation, CashSource, CashSuggestion } from '@/types'

const fieldId = useId()

type Destination = 'wallet' | 'bank' | 'keep'

interface ReconciliationLine {
  key: number
  destination: Destination
  walletId: string | null
  date: Date | null
  amount: number | ''
  rate: number | ''
  bankName: string
}

const DESTINATIONS: { value: Destination; label: string }[] = [
  { value: 'wallet', label: 'Outra carteira' },
  { value: 'bank', label: 'Banco' },
  { value: 'keep', label: 'Continua em caixa' },
]

const BANK_NAME_MAX_LENGTH = 60

const props = defineProps<{ reconciliation: CashReconciliation; awaitingReload?: boolean }>()

const emit = defineEmits<{
  registered: [descriptions: string[]]
  interrupted: [descriptions: string[], registeredAmount: number, unconfirmed: boolean]
}>()

const walletsStore = useWalletsStore()
const ratesStore = useRatesStore()

const firstSourceDate = computed(() => {
  const dates = props.reconciliation.sources.map((source) => source.date).sort()
  return dates.length > 0 ? parseIsoDate(dates[0]!) : new Date()
})

let lineCount = 0

const lines = ref<ReconciliationLine[]>([newLine()])
const submitting = ref(false)
const error = ref('')
const registeredCount = ref(0)

const registeredNotice = computed(() =>
  registeredCount.value === 1
    ? '1 destino já foi registrado e saiu do formulário.'
    : `${registeredCount.value} destinos já foram registrados e saíram do formulário.`,
)

const destinationWallets = computed(() =>
  walletsStore.wallets.filter((wallet) => wallet.id !== props.reconciliation.walletId),
)

function sourceLabel(source: CashSource): string {
  return source.type === 'INCOME' ? INCOME_TYPE_LABELS[source.incomeType!] : 'Resgate'
}

function parseIsoDate(isoDate: string): Date {
  return new Date(`${isoDate}T12:00:00`)
}

function newLine(destination: Destination = 'wallet'): ReconciliationLine {
  lineCount += 1
  return {
    key: lineCount,
    destination,
    walletId: null,
    date: firstSourceDate.value,
    amount: '',
    rate: '',
    bankName: '',
  }
}

function destinationWalletOf(line: ReconciliationLine) {
  return destinationWallets.value.find((wallet) => wallet.id === line.walletId)
}

function isCrossCurrency(line: ReconciliationLine): boolean {
  const destination = destinationWalletOf(line)
  return !!destination && destination.currency !== props.reconciliation.currency
}

function targetCurrencyOf(line: ReconciliationLine): string {
  return destinationWalletOf(line)?.currency ?? props.reconciliation.currency
}

function onDestinationWalletChange(line: ReconciliationLine) {
  const destination = destinationWalletOf(line)!
  line.rate = crossRate(ratesStore.rates, props.reconciliation.currency, destination.currency)
}

function amountOf(line: ReconciliationLine): number {
  return line.destination === 'keep' ? 0 : Number(line.amount || 0)
}

const allocated = computed(() => lines.value.reduce((total, line) => total + amountOf(line), 0))
const remaining = computed(() => props.reconciliation.cash - allocated.value)
const exceedsCash = computed(() => remaining.value < -0.005)

function isLineValid(line: ReconciliationLine): boolean {
  if (line.destination === 'keep') return true
  if (!line.date || amountOf(line) <= 0) return false
  if (line.destination === 'bank') return true
  return !!destinationWalletOf(line) && (!isCrossCurrency(line) || Number(line.rate || 0) > 0)
}

const valid = computed(() => !exceedsCash.value && lines.value.every(isLineValid))

function useSuggestion(suggestion: CashSuggestion) {
  const [first] = lines.value
  first!.destination = 'wallet'
  first!.walletId = suggestion.walletId
  first!.date = parseIsoDate(suggestion.purchaseDate)
  first!.rate = suggestion.rate
  first!.amount = Math.min(
    props.reconciliation.cash,
    Number((suggestion.newMoney / suggestion.rate).toFixed(2)),
  )
}

function addLine() {
  lines.value.push(newLine())
}

function removeLine(index: number) {
  lines.value.splice(index, 1)
}

async function register(line: ReconciliationLine, amount: number): Promise<string | null> {
  const { walletId, currency } = props.reconciliation
  if (line.destination === 'keep') return null
  const date = toIsoDate(line.date!)
  if (line.destination === 'bank') {
    const bankName = line.bankName.trim()
    await cashApi.withdrawToBank(walletId, {
      withdrawalDate: date,
      amount,
      ...(bankName ? { bankName } : {}),
    })
    return `${fmt.money(amount, currency)} sacados para ${bankName || 'o banco'}`
  }
  const destination = destinationWalletOf(line)!
  await cashApi.transfer(walletId, {
    destinationWalletId: destination.id,
    transferDate: date,
    amount,
    ...(isCrossCurrency(line) ? { rate: Number(line.rate) } : {}),
  })
  return `${fmt.money(amount, currency)} transferidos para ${destination.name}`
}

async function submit() {
  if (!valid.value || props.awaitingReload) return
  error.value = ''
  registeredCount.value = 0
  submitting.value = true
  const { walletName, currency } = props.reconciliation
  const leftInCash = remaining.value
  const descriptions: string[] = []
  let registeredAmount = 0
  try {
    for (const line of [...lines.value]) {
      const amount = amountOf(line)
      const description = await register(line, amount)
      if (!description) continue
      descriptions.push(`${walletName}: ${description}`)
      registeredAmount += amount
      lines.value = lines.value.filter((candidate) => candidate.key !== line.key)
    }
    await cashApi.markReconciled(props.reconciliation.walletId)
    if (leftInCash > 0.005) {
      descriptions.push(`${walletName}: ${fmt.money(leftInCash, currency)} continuam em caixa`)
    }
    emit('registered', descriptions)
  } catch (caughtError) {
    const unconfirmed = isAxiosError(caughtError) && !caughtError.response
    error.value =
      problemDetailMessage(caughtError) ??
      (unconfirmed
        ? 'Não foi possível confirmar se o registro foi feito. Confira o caixa da carteira antes de tentar novamente.'
        : 'Não foi possível registrar a conciliação.')
    registeredCount.value = descriptions.length
    if (lines.value.length === 0) lines.value = [newLine('keep')]
    emit('interrupted', descriptions, registeredAmount, unconfirmed)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <EntityCard
    :name="reconciliation.walletName"
    class="mb-0"
    :data-testid="`reconciliation-card-${reconciliation.walletId}`"
  >
    <template #leading>
      <span class="type-ic sm" :style="{ background: WALLET_TYPES[reconciliation.kind].accent }">
        <b-icon :icon="WALLET_TYPES[reconciliation.kind].icon" size="is-small" />
      </span>
    </template>
    <template #tags>
      <b-tag :class="`tt-${reconciliation.kind.toLowerCase()}`">
        {{ WALLET_TYPES[reconciliation.kind].label }}
      </b-tag>
      <span class="cur-chip">{{ reconciliation.currency }}</span>
    </template>
    <template #actions>
      <div class="has-text-right">
        <div class="has-text-weight-bold" data-testid="reconciliation-cash">
          {{ fmt.money(reconciliation.cash, reconciliation.currency) }}
        </div>
        <div class="sub-caption">Caixa</div>
      </div>
    </template>

    <div class="sub-caption mb-1">Resgates e proventos que formaram este caixa</div>
    <div
      v-for="source in reconciliation.sources"
      :key="source.resultId"
      class="is-flex is-justify-content-space-between is-align-items-center is-size-7 py-1"
      data-testid="reconciliation-source"
    >
      <span class="is-flex is-align-items-center is-gap-1">
        <b-icon
          :icon="source.type === 'INCOME' ? 'hand-coin-outline' : 'cash-minus'"
          size="is-small"
          type="is-grey"
        />
        <span class="has-text-weight-semibold">{{ source.ticker ?? source.holdingName }}</span>
        <span class="has-text-muted">{{ sourceLabel(source) }} · {{ fmt.date(source.date) }}</span>
      </span>
      <strong>{{ fmt.money(source.amount, reconciliation.currency) }}</strong>
    </div>

    <b-message
      v-if="reconciliation.suggestion"
      type="is-info"
      size="is-small"
      class="mt-3"
      data-testid="reconciliation-suggestion"
    >
      <div class="is-flex is-align-items-center is-justify-content-space-between is-gap-2">
        <span>
          Parece ter ido para
          <strong>{{
            reconciliation.suggestion.ticker ?? reconciliation.suggestion.holdingName
          }}</strong>
          em {{ reconciliation.suggestion.walletName }}, comprado em
          {{ fmt.date(reconciliation.suggestion.purchaseDate) }} com
          {{
            fmt.money(reconciliation.suggestion.newMoney, reconciliation.suggestion.walletCurrency)
          }}
          de dinheiro novo.
        </span>
        <b-button
          type="is-info"
          size="is-small"
          data-testid="reconciliation-use-suggestion"
          @click="useSuggestion(reconciliation.suggestion)"
        >
          Usar sugestão
        </b-button>
      </div>
    </b-message>

    <b-message v-if="error" type="is-danger" size="is-small" data-testid="reconciliation-error">
      {{ error }}
      <p v-if="registeredCount > 0">{{ registeredNotice }}</p>
    </b-message>

    <div
      v-for="(line, index) in lines"
      :key="line.key"
      class="reconciliation-line mt-3"
      data-testid="reconciliation-line"
    >
      <div class="is-flex is-align-items-center is-justify-content-space-between is-gap-2 mb-3">
        <div class="is-flex is-align-items-center is-gap-2">
          <span
            v-if="lines.length > 1"
            class="sub-caption has-text-weight-semibold"
            data-testid="reconciliation-line-title"
          >
            Destino {{ index + 1 }}
          </span>
          <SegmentedControl
            v-model="line.destination"
            :options="DESTINATIONS"
            group-label="Para onde foi este caixa"
          />
        </div>
        <b-button
          v-if="index > 0"
          type="is-danger"
          outlined
          size="is-small"
          icon-left="delete"
          aria-label="Remover destino"
          data-testid="reconciliation-remove-line"
          @click="removeLine(index)"
        />
      </div>

      <p v-if="line.destination === 'keep'" class="is-size-7 has-text-muted">
        O valor continua no caixa desta carteira, disponível para compras.
      </p>

      <div v-else class="columns is-variable is-2 is-multiline">
        <b-field
          :label-for="`${fieldId}-data-${index}`"
          label="Data"
          class="column is-2-desktop is-6-tablet mb-0"
        >
          <DateInput v-model="line.date" :input-id="`${fieldId}-data-${index}`" />
        </b-field>

        <b-field
          v-if="line.destination === 'wallet'"
          :label-for="`${fieldId}-carteira-de-destino-${index}`"
          label="Carteira de destino"
          class="column is-4-desktop is-6-tablet mb-0"
        >
          <b-select
            :id="`${fieldId}-carteira-de-destino-${index}`"
            v-model="line.walletId"
            :compat-fallthrough="false"
            placeholder="Selecione a carteira"
            expanded
            data-testid="reconciliation-destination"
            @update:model-value="onDestinationWalletChange(line)"
          >
            <option v-for="wallet in destinationWallets" :key="wallet.id" :value="wallet.id">
              {{ walletOptionLabel(wallet) }}
            </option>
          </b-select>
        </b-field>
        <b-field
          v-else
          :label-for="`${fieldId}-banco-${index}`"
          label="Banco (opcional)"
          class="column is-4-desktop is-6-tablet mb-0"
        >
          <b-input
            :id="`${fieldId}-banco-${index}`"
            v-model="line.bankName"
            :compat-fallthrough="false"
            :maxlength="BANK_NAME_MAX_LENGTH"
            :has-counter="false"
            placeholder="Ex.: Itaú, Nubank"
            data-testid="reconciliation-bank"
          />
        </b-field>

        <b-field
          :label-for="`${fieldId}-valor-${index}`"
          label="Valor"
          class="column is-3-desktop is-6-tablet mb-0"
        >
          <NumberInput
            :id="`${fieldId}-valor-${index}`"
            v-model="line.amount"
            :prefix="fmt.sym(reconciliation.currency)"
            placeholder="0,00"
            data-testid="reconciliation-amount"
          />
        </b-field>

        <b-field
          :label-for="`${fieldId}-cambio-${index}`"
          label="Câmbio"
          class="column is-3-desktop is-6-tablet mb-0"
        >
          <NumberInput
            :id="`${fieldId}-cambio-${index}`"
            :model-value="isCrossCurrency(line) ? line.rate : 1"
            mode="decimal"
            :prefix="`1 ${reconciliation.currency} = ${fmt.sym(targetCurrencyOf(line))}`"
            :disabled="!isCrossCurrency(line)"
            placeholder="0,00"
            data-testid="reconciliation-rate"
            @update:model-value="line.rate = $event"
          />
        </b-field>
      </div>
    </div>

    <div
      class="is-flex is-align-items-center is-justify-content-space-between is-flex-wrap-wrap is-gap-2 mt-4"
    >
      <b-button
        type="is-ghost"
        size="is-small"
        icon-left="call-split"
        data-testid="reconciliation-add-line"
        @click="addLine"
      >
        Dividir em outro destino
      </b-button>
      <div class="is-flex is-align-items-center is-gap-2">
        <span
          class="is-size-7"
          :class="exceedsCash ? 'has-text-danger-on-scheme' : 'has-text-muted'"
          data-testid="reconciliation-remaining"
        >
          {{
            exceedsCash
              ? `Excede o caixa em ${fmt.money(-remaining, reconciliation.currency)}`
              : `Fica em caixa: ${fmt.money(remaining, reconciliation.currency)}`
          }}
        </span>
        <b-button
          type="is-success"
          icon-left="check"
          :disabled="!valid || awaitingReload"
          :loading="submitting"
          data-testid="reconciliation-submit"
          @click="submit"
        >
          Registrar
        </b-button>
      </div>
    </div>
  </EntityCard>
</template>

<style scoped>
.reconciliation-line {
  padding: 14px 16px;
  border: 1px solid var(--bulma-border-weak);
  border-radius: var(--radius);
}
</style>
