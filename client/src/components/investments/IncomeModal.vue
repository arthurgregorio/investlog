<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { useToast } from 'buefy'
import AppModal from '@/components/ui/AppModal.vue'
import DateInput from '@/components/ui/DateInput.vue'
import NumberInput from '@/components/ui/NumberInput.vue'
import { incomeApi } from '@/api/income'
import { fmt } from '@/composables/useFormat'
import { useIncomeFields } from '@/composables/useIncomeFields'
import { failureMessage } from '@/utils/apiErrors'
import { INCOME_TYPE_LABELS, INCOME_TYPES } from '@/utils/incomeLabels'
import type { IncomeType, IncomeValues } from '@/types'

const fieldId = useId()

const props = defineProps<{
  walletId: string
  holdingId: string
  walletName: string
  currency: string
  holdingLabel?: string
  entry?: IncomeValues & { id?: string }
  initialType?: IncomeType
  draft?: boolean
}>()

const emit = defineEmits<{ saved: [values: IncomeValues]; close: [] }>()

const toast = useToast()
const {
  date,
  type,
  grossAmount,
  tax,
  gross,
  netAmount,
  dateError,
  taxError,
  valid,
  changed,
  values,
} = useIncomeFields(props.entry, props.initialType)

const submitting = ref(false)
const error = ref('')

const title = computed(() => (props.entry ? 'Editar provento' : 'Registrar provento'))

const subtitle = computed(() => {
  if (!props.entry) return 'Registre um provento recebido deste ativo.'
  const holding = `${props.holdingLabel} · ${props.walletName}`
  return props.draft ? holding : `${holding} · registrado em ${fmt.date(props.entry.incomeDate)}`
})

const net = computed(() =>
  netAmount.value == null ? '—' : fmt.money(netAmount.value, props.currency),
)

const previousNet = computed(() =>
  props.entry ? fmt.money(props.entry.grossAmount - props.entry.tax, props.currency) : '',
)

const canSubmit = computed(() => valid.value && (!props.entry || changed.value))

async function save(income: IncomeValues) {
  if (props.draft) return
  if (props.entry) {
    await incomeApi.update(props.walletId, props.holdingId, props.entry.id!, income)
    toast.open({ message: 'Provento atualizado!', type: 'is-success' })
    return
  }
  await incomeApi.create(props.walletId, props.holdingId, income)
  toast.open({ message: 'Provento registrado!', type: 'is-success' })
}

async function submit() {
  if (!canSubmit.value) return
  const income = values()
  error.value = ''
  submitting.value = true
  try {
    await save(income)
  } catch (caughtError) {
    error.value = failureMessage(caughtError) ?? 'Não foi possível salvar o provento.'
    return
  } finally {
    submitting.value = false
  }
  emit('saved', income)
  emit('close')
}
</script>

<template>
  <AppModal :dismissible="!submitting" :title="title" :subtitle="subtitle" @close="emit('close')">
    <b-message v-if="error" type="is-danger" size="is-small" data-testid="income-error">
      {{ error }}
    </b-message>
    <div class="fixed-grid has-2-cols">
      <div class="grid is-gap-2">
        <b-field
          :label-for="`${fieldId}-data`"
          label="Data"
          class="cell is-col-span-2-mobile"
          :type="dateError ? 'is-danger' : ''"
          :message="dateError"
        >
          <DateInput v-model="date" :input-id="`${fieldId}-data`" />
        </b-field>
        <b-field :label-for="`${fieldId}-tipo`" label="Tipo" class="cell is-col-span-2-mobile">
          <b-select
            :id="`${fieldId}-tipo`"
            v-model="type"
            :compat-fallthrough="false"
            expanded
            data-testid="income-type"
          >
            <option v-for="incomeType in INCOME_TYPES" :key="incomeType" :value="incomeType">
              {{ INCOME_TYPE_LABELS[incomeType] }}
            </option>
          </b-select>
        </b-field>
        <b-field
          :label-for="`${fieldId}-valor-bruto`"
          label="Valor bruto"
          class="cell is-col-span-2-mobile"
        >
          <NumberInput
            :id="`${fieldId}-valor-bruto`"
            v-model="grossAmount"
            :prefix="fmt.sym(currency)"
            placeholder="0,00"
            data-testid="income-gross"
          />
        </b-field>
        <b-field
          :label-for="`${fieldId}-impostos`"
          label="Impostos (opcional)"
          class="cell is-col-span-2-mobile"
          :type="taxError ? 'is-danger' : ''"
          :message="taxError"
        >
          <NumberInput
            :id="`${fieldId}-impostos`"
            v-model="tax"
            :prefix="fmt.sym(currency)"
            placeholder="0,00"
            data-testid="income-tax"
          />
        </b-field>
        <div
          v-if="!entry"
          class="cell is-col-span-2 notification is-size-7 mb-0"
          data-testid="income-summary"
        >
          <div class="is-flex is-justify-content-space-between">
            <span>Valor bruto</span>
            <strong>{{ fmt.money(gross, currency) }}</strong>
          </div>
          <div class="is-flex is-justify-content-space-between mt-1">
            <span>Entra no caixa de {{ walletName }}</span>
            <strong>{{ net }}</strong>
          </div>
        </div>
      </div>
    </div>
    <div v-if="entry" class="position-total" data-testid="income-total">
      <div class="is-flex is-justify-content-space-between is-align-items-center">
        <span class="has-text-muted has-text-weight-semibold is-size-7">Valor líquido</span>
        <span class="has-text-weight-bold">{{ net }}</span>
      </div>
      <p v-if="changed" class="has-text-muted is-size-7 mt-1" data-testid="income-impact">
        Antes: {{ previousNet }}.
        <template v-if="!draft">Caixa e lucro realizado serão recalculados.</template>
      </p>
    </div>
    <template #footer>
      <b-button outlined type="is-danger" :disabled="submitting" @click="emit('close')">
        Cancelar
      </b-button>
      <b-button
        type="is-success"
        icon-left="check"
        :disabled="!canSubmit"
        :loading="submitting"
        data-testid="income-submit"
        @click="submit"
      >
        {{ entry ? 'Salvar alterações' : 'Registrar provento' }}
      </b-button>
    </template>
  </AppModal>
</template>
