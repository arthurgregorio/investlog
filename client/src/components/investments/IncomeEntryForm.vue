<script setup lang="ts">
import { computed, nextTick, ref, useId } from 'vue'
import DateInput from '@/components/ui/DateInput.vue'
import NumberInput from '@/components/ui/NumberInput.vue'
import { fmt } from '@/composables/useFormat'
import { useIncomeFields } from '@/composables/useIncomeFields'
import { INCOME_TYPE_LABELS, INCOME_TYPES } from '@/utils/incomeLabels'
import type { IncomeHolding, IncomeValues } from '@/types'

const fieldId = useId()

const props = defineProps<{ holdings: IncomeHolding[] }>()

const emit = defineEmits<{ add: [holding: IncomeHolding, values: IncomeValues] }>()

const { date, type, grossAmount, tax, dateError, taxError, valid, values, clearAmounts } =
  useIncomeFields()

const holdingId = ref<string | null>(null)
const holdingSelect = ref<{ focus: () => void } | null>(null)
const dateInput = ref<InstanceType<typeof DateInput> | null>(null)

const selected = computed(() => props.holdings.find((holding) => holding.id === holdingId.value))
const sym = computed(() => fmt.symbol(selected.value?.walletCurrency))

const groups = computed(() => {
  const byWallet = new Map<string, { key: string; label: string; holdings: IncomeHolding[] }>()
  const sold: IncomeHolding[] = []
  for (const holding of props.holdings) {
    if (holding.status === 'COMPLETED') {
      sold.push(holding)
      continue
    }
    const group = byWallet.get(holding.walletId) ?? {
      key: holding.walletId,
      label: holding.walletName,
      holdings: [],
    }
    group.holdings.push(holding)
    byWallet.set(holding.walletId, group)
  }
  const wallets = [...byWallet.values()]
  return sold.length ? [...wallets, { key: 'sold', label: 'Vendidas', holdings: sold }] : wallets
})

const canAdd = computed(() => !!selected.value && valid.value)

async function add() {
  if (!canAdd.value) return
  emit('add', selected.value!, values())
  clearAmounts()
  dateInput.value?.close()
  await nextTick()
  holdingSelect.value?.focus()
}
</script>

<template>
  <form class="income-form" data-testid="income-form" @submit.prevent="add">
    <b-field
      :label-for="`${fieldId}-investimento`"
      label="Investimento"
      class="mb-0 income-form-stock"
    >
      <b-select
        :id="`${fieldId}-investimento`"
        ref="holdingSelect"
        v-model="holdingId"
        :compat-fallthrough="false"
        placeholder="Selecione o investimento"
        expanded
        data-testid="income-holding"
      >
        <optgroup v-for="group in groups" :key="group.key" :label="group.label">
          <option v-for="holding in group.holdings" :key="holding.id" :value="holding.id">
            {{ holding.ticker }} · {{ holding.name }}
          </option>
        </optgroup>
      </b-select>
    </b-field>
    <b-field
      :label-for="`${fieldId}-data`"
      label="Data"
      class="mb-0"
      :type="dateError ? 'is-danger' : ''"
      :message="dateError"
    >
      <DateInput ref="dateInput" v-model="date" :input-id="`${fieldId}-data`" />
    </b-field>
    <b-field :label-for="`${fieldId}-tipo`" label="Tipo" class="mb-0">
      <b-select
        :id="`${fieldId}-tipo`"
        v-model="type"
        :compat-fallthrough="false"
        expanded
        data-testid="income-entry-type"
      >
        <option v-for="incomeType in INCOME_TYPES" :key="incomeType" :value="incomeType">
          {{ INCOME_TYPE_LABELS[incomeType] }}
        </option>
      </b-select>
    </b-field>
    <b-field :label-for="`${fieldId}-valor-bruto`" label="Valor bruto" class="mb-0">
      <NumberInput
        :id="`${fieldId}-valor-bruto`"
        v-model="grossAmount"
        :prefix="sym"
        placeholder="0,00"
        data-testid="income-entry-gross"
      />
    </b-field>
    <b-field
      :label-for="`${fieldId}-impostos`"
      label="Impostos (opcional)"
      class="mb-0"
      :type="taxError ? 'is-danger' : ''"
      :message="taxError"
    >
      <NumberInput
        :id="`${fieldId}-impostos`"
        v-model="tax"
        :prefix="sym"
        placeholder="0,00"
        data-testid="income-entry-tax"
      />
    </b-field>
    <b-button
      class="income-form-add"
      type="is-primary"
      native-type="submit"
      icon-left="plus"
      :disabled="!canAdd"
      data-testid="income-add"
    >
      Adicionar
    </b-button>
  </form>
</template>

<style scoped>
.income-form {
  display: grid;
  grid-template-columns: minmax(0, 1.7fr) repeat(4, minmax(0, 1fr)) auto;
  gap: 12px;
  align-items: start;
}

.income-form-add {
  margin-top: 26px;
}

@media (1024px <= width < 1408px) {
  .income-form {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }

  .income-form-stock,
  .income-form-add {
    grid-column: span 2;
  }

  .income-form-add {
    justify-self: end;
  }
}

@media (width <= 1023px) {
  .income-form {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .income-form-stock,
  .income-form-add {
    grid-column: 1 / -1;
  }

  .income-form-add {
    margin-top: 0;
  }
}
</style>
