<script setup lang="ts">
import { computed, useId } from 'vue'
import NumberInput from '@/components/ui/NumberInput.vue'
import DateInput from '@/components/ui/DateInput.vue'
import FieldLabel from '@/components/ui/FieldLabel.vue'
import FundAttributeFields from '@/components/forms/FundAttributeFields.vue'
import { useTypesListStore } from '@/stores/typesList'
import { useStrategiesStore } from '@/stores/strategies'
import { fmt } from '@/composables/useFormat'
import { MATURITY_YEARS_RANGE } from '@/utils/maturity'
import type { AddInvestmentForm } from '@/composables/useAddInvestmentForm'
import type { WalletKind } from '@/types'
import { WALLET_KINDS, WALLET_TYPES } from '@/utils/walletTypes'

const fieldId = useId()

const props = defineProps<{ form: AddInvestmentForm }>()
const emit = defineEmits<{ 'create-wallet': [WalletKind] }>()

const typesListStore = useTypesListStore()
const strategiesStore = useStrategiesStore()

const THIRD = 'cell is-col-span-2 is-col-span-6-mobile'
const HALF = 'cell is-col-span-3 is-col-span-6-mobile'

const walletCurrency = computed(() => {
  const wallet = props.form.walletsOfKind.find((wallet) => wallet.id === props.form.walletId)
  return wallet?.currency ?? 'BRL'
})
const sym = computed(() => fmt.symbol(walletCurrency.value))

const ticker = computed({
  get: () => props.form.ticker,
  set: (value: string) => {
    props.form.ticker = value.toUpperCase().replace(/[^A-Z0-9]/g, '')
  },
})

const walletOptions = computed(() =>
  props.form.walletsOfKind.map((wallet) => ({
    value: wallet.id,
    label: `${wallet.name} · ${wallet.currency}`,
  })),
)

const kindTypes = computed(() => typesListStore.typesForKind(props.form.kind))

const strategyClasses = computed(
  () => strategiesStore.strategyById(props.form.strategyId)?.classes ?? [],
)

const kindLabelPt = computed(() =>
  props.form.kind === 'STOCKS' ? 'ações' : props.form.kind === 'CRYPTO' ? 'cripto' : 'fundos',
)
</script>

<template>
  <div class="form-stack">
    <b-field label="Tipo de investimento">
      <b-field grouped role="radiogroup" aria-label="Tipo de investimento">
        <b-radio-button
          v-for="walletKind in WALLET_KINDS"
          :key="walletKind"
          v-model="form.kind"
          :native-value="walletKind"
          type="is-primary"
        >
          <b-icon :icon="WALLET_TYPES[walletKind].icon" size="is-small" />
          <span>{{ WALLET_TYPES[walletKind].label }}</span>
        </b-radio-button>
      </b-field>
    </b-field>

    <div v-if="form.walletsOfKind.length === 0" data-testid="form-notice" class="form-notice">
      <b-icon icon="information-outline" />
      <span
        >Nenhuma carteira de <b>{{ kindLabelPt }}</b> ainda.</span
      >
      <b-button
        size="is-small"
        type="is-primary"
        icon-left="plus"
        @click="emit('create-wallet', form.kind)"
      >
        Criar carteira
      </b-button>
    </div>

    <div v-else class="fixed-grid has-6-cols">
      <div class="grid is-gap-2" data-testid="investment-grid">
        <b-field :label-for="`${fieldId}-carteira`" label="Carteira" :class="THIRD">
          <b-select
            :id="`${fieldId}-carteira`"
            v-model="form.walletId"
            :compat-fallthrough="false"
            expanded
          >
            <option v-for="opt in walletOptions" :key="opt.value" :value="opt.value">
              {{ opt.label }}
            </option>
          </b-select>
        </b-field>

        <b-field
          :label-for="`${fieldId}-type-id`"
          :label="form.kind === 'CRYPTO' ? 'Tipo (opcional)' : 'Tipo'"
          :class="THIRD"
        >
          <b-select
            :id="`${fieldId}-type-id`"
            v-model="form.typeId"
            :compat-fallthrough="false"
            expanded
            data-testid="type-select"
          >
            <option v-if="form.kind === 'CRYPTO'" value="">Sem tipo</option>
            <option v-for="holdingType in kindTypes" :key="holdingType.id" :value="holdingType.id">
              {{ holdingType.name }}
            </option>
          </b-select>
        </b-field>

        <b-field :label-for="`${fieldId}-segmento`" label="Segmento (opcional)" :class="THIRD">
          <b-select
            :id="`${fieldId}-segmento`"
            v-model="form.segmentId"
            :compat-fallthrough="false"
            expanded
            data-testid="segment-select"
          >
            <option value="">Sem segmento</option>
            <option
              v-for="segment in typesListStore.segments"
              :key="segment.id"
              :value="segment.id"
            >
              {{ segment.name }}
            </option>
          </b-select>
        </b-field>

        <template v-if="form.kind !== 'FUNDS'">
          <b-field
            :label-for="`${fieldId}-ticker`"
            :label="form.kind === 'CRYPTO' ? 'Sigla / código' : 'Ticker'"
            :class="THIRD"
          >
            <b-input
              :id="`${fieldId}-ticker`"
              v-model="ticker"
              :compat-fallthrough="false"
              :placeholder="form.kind === 'CRYPTO' ? 'BTC' : 'PETR4'"
            />
          </b-field>
          <b-field :label-for="`${fieldId}-nome`" label="Nome (opcional)" :class="THIRD">
            <b-input
              :id="`${fieldId}-nome`"
              v-model="form.name"
              :compat-fallthrough="false"
              :placeholder="form.kind === 'CRYPTO' ? 'Bitcoin' : 'Petrobras'"
              maxlength="100"
              :has-counter="false"
            />
          </b-field>
          <b-field
            :label-for="`${fieldId}-data-da-aquisicao`"
            label="Data da aquisição"
            :class="THIRD"
          >
            <DateInput v-model="form.date" :input-id="`${fieldId}-data-da-aquisicao`" />
          </b-field>
          <b-field :label-for="`${fieldId}-quantidade`" label="Quantidade" :class="THIRD">
            <NumberInput
              :id="`${fieldId}-quantidade`"
              v-model="form.quantity"
              mode="decimal"
              placeholder="0"
            />
          </b-field>
          <b-field
            :label-for="`${fieldId}-preco-na-aquisicao`"
            label="Preço na aquisição"
            :class="THIRD"
          >
            <NumberInput
              :id="`${fieldId}-preco-na-aquisicao`"
              v-model="form.price"
              :mode="form.kind === 'CRYPTO' ? 'decimal' : 'cents'"
              placeholder="0,00"
              :prefix="sym"
            />
          </b-field>
          <b-field :label-for="`${fieldId}-preco-atual`" :class="THIRD">
            <template #label>
              <FieldLabel
                text="Preço atual (opcional)"
                tip="Preencha para acompanhar lucro/prejuízo."
              />
            </template>
            <NumberInput
              :id="`${fieldId}-preco-atual`"
              v-model="form.currentPrice"
              :mode="form.kind === 'CRYPTO' ? 'decimal' : 'cents'"
              placeholder="0,00"
              :prefix="sym"
            />
          </b-field>
        </template>

        <template v-else>
          <b-field :label-for="`${fieldId}-nome-do-fundo`" label="Nome do fundo" :class="HALF">
            <b-input
              :id="`${fieldId}-nome-do-fundo`"
              v-model="form.name"
              :compat-fallthrough="false"
              placeholder="ex.: Tesouro Selic 2029"
              maxlength="100"
              :has-counter="false"
            />
          </b-field>
          <b-field :label-for="`${fieldId}-vencimento`" label="Vencimento (opcional)" :class="HALF">
            <DateInput
              v-model="form.maturityDate"
              :input-id="`${fieldId}-vencimento`"
              :years-range="MATURITY_YEARS_RANGE"
              data-testid="maturity-date"
            />
          </b-field>
          <FundAttributeFields
            v-model:issuer="form.issuer"
            v-model:liquidity="form.liquidity"
            v-model:fgc-coverage="form.fgcCoverage"
          />
          <b-field
            :label-for="`${fieldId}-taxa-de-administracao`"
            label="Taxa de administração (% a.a.)"
            :class="THIRD"
          >
            <NumberInput
              :id="`${fieldId}-taxa-de-administracao`"
              v-model="form.administrationFeeRate"
              placeholder="0,00"
            />
          </b-field>
          <b-field
            :label-for="`${fieldId}-taxa-de-performance`"
            label="Taxa de performance (%)"
            :class="THIRD"
          >
            <NumberInput
              :id="`${fieldId}-taxa-de-performance`"
              v-model="form.performanceFeeRate"
              placeholder="0,00"
            />
          </b-field>
          <b-field :label-for="`${fieldId}-data-do-aporte`" label="Data do aporte" :class="THIRD">
            <DateInput v-model="form.date" :input-id="`${fieldId}-data-do-aporte`" />
          </b-field>
          <b-field :label-for="`${fieldId}-valor-aportado`" label="Valor aportado" :class="HALF">
            <NumberInput
              :id="`${fieldId}-valor-aportado`"
              v-model="form.amount"
              placeholder="0,00"
              :prefix="sym"
            />
          </b-field>
          <b-field :label-for="`${fieldId}-valor-atual`" :class="HALF">
            <template #label>
              <FieldLabel
                text="Valor atual (opcional)"
                tip="Saldo atual do fundo, para calcular o rendimento."
              />
            </template>
            <NumberInput
              :id="`${fieldId}-valor-atual`"
              v-model="form.currentValue"
              placeholder="0,00"
              :prefix="sym"
            />
          </b-field>
        </template>

        <b-field :label-for="`${fieldId}-estrategia`" :class="HALF">
          <template #label>
            <FieldLabel
              text="Estratégia"
              tip="Sem escolha, o investimento entra em Sem estratégia · Não definida."
            />
          </template>
          <b-select
            :id="`${fieldId}-estrategia`"
            v-model="form.strategyId"
            :compat-fallthrough="false"
            expanded
            data-testid="strategy-select"
          >
            <option
              v-for="strategy in strategiesStore.strategies"
              :key="strategy.id"
              :value="strategy.id"
            >
              {{ strategy.name }}
            </option>
          </b-select>
        </b-field>
        <b-field :label-for="`${fieldId}-classe`" label="Classe" :class="HALF">
          <b-select
            :id="`${fieldId}-classe`"
            v-model="form.strategyClassId"
            :compat-fallthrough="false"
            expanded
            data-testid="strategy-class-select"
          >
            <option
              v-for="strategyClass in strategyClasses"
              :key="strategyClass.id"
              :value="strategyClass.id"
            >
              {{ strategyClass.name }}
            </option>
          </b-select>
        </b-field>
      </div>
    </div>
  </div>
</template>

<style scoped>
.form-notice {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: 9px;
  padding: 14px 16px;
  font-size: 13.5px;
  color: var(--text-2);
}

.form-notice b {
  color: var(--text);
}

.form-notice .button {
  margin-left: auto;
}
</style>
