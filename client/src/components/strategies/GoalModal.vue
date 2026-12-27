<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { useToast } from 'buefy'
import AppModal from '@/components/ui/AppModal.vue'
import DateInput from '@/components/ui/DateInput.vue'
import FieldLabel from '@/components/ui/FieldLabel.vue'
import NumberInput from '@/components/ui/NumberInput.vue'
import SegmentedControl from '@/components/ui/SegmentedControl.vue'
import { fmt } from '@/composables/useFormat'
import { useGoalsStore } from '@/stores/goals'
import { GOAL_TYPES, goalSubtitle, monthsLabel } from '@/utils/goalLabels'
import { fromIsoDate, toIsoDate } from '@/utils/isoDate'
import type { NumberInputValue } from '@/utils/numberInput'
import type { Goal, GoalPayload, GoalType, Strategy } from '@/types'

const MAXIMUM_PERCENTAGE = 30
const MAXIMUM_COVERAGE_MONTHS = 120

const FIELDS = {
  NET_WORTH: ['targetAmount', 'monthlyContribution', 'realReturn', 'startDate'],
  MONTHLY_INCOME: [
    'monthlyIncome',
    'incomeYield',
    'monthlyContribution',
    'realReturn',
    'startDate',
  ],
  EMERGENCY_RESERVE: ['monthlyCost', 'coverageMonths'],
} as const

type Field = (typeof FIELDS)[GoalType][number]

const props = defineProps<{
  strategy: Strategy
  goal: Goal | null
  strategyValue: number | null
}>()
const emit = defineEmits<{ close: [] }>()

const toast = useToast()
const goalsStore = useGoalsStore()
const today = new Date()
const fieldId = useId()

const initialNumber = (value: number | null | undefined): NumberInputValue => value ?? ''

const type = ref<GoalType>(props.goal?.type ?? 'NET_WORTH')
const targetAmount = ref(initialNumber(props.goal?.targetAmount))
const monthlyIncome = ref(initialNumber(props.goal?.monthlyIncome))
const incomeYield = ref(initialNumber(props.goal?.incomeYield))
const monthlyCost = ref(initialNumber(props.goal?.monthlyCost))
const coverageMonths = ref(initialNumber(props.goal?.coverageMonths))
const monthlyContribution = ref(initialNumber(props.goal?.monthlyContribution))
const realReturn = ref(initialNumber(props.goal?.realReturn))
const startDate = ref<Date | null>(
  props.goal?.startDate ? fromIsoDate(props.goal.startDate) : new Date(),
)
const attempted = ref(false)
const submitting = ref(false)

function positiveError(value: NumberInputValue): string {
  return Number(value) > 0 ? '' : 'Informe um valor maior que zero'
}

function percentageError(value: NumberInputValue): string {
  if (Number(value) > MAXIMUM_PERCENTAGE) return `Informe no máximo ${MAXIMUM_PERCENTAGE}% ao ano`
  return positiveError(value)
}

function coverageError(value: NumberInputValue): string {
  const months = Number(value)
  if (months > MAXIMUM_COVERAGE_MONTHS || !Number.isInteger(months)) {
    return `Informe de 1 a ${MAXIMUM_COVERAGE_MONTHS} meses, sem decimais`
  }
  return positiveError(value)
}

function startDateError(value: Date | null): string {
  if (!value) return 'Informe a data de início'
  return toIsoDate(value) > toIsoDate(today) ? 'A data de início não pode ser depois de hoje' : ''
}

const errors = computed<Record<Field, string>>(() => ({
  targetAmount: positiveError(targetAmount.value),
  monthlyIncome: positiveError(monthlyIncome.value),
  incomeYield: percentageError(incomeYield.value),
  monthlyCost: positiveError(monthlyCost.value),
  coverageMonths: coverageError(coverageMonths.value),
  monthlyContribution: positiveError(monthlyContribution.value),
  realReturn: percentageError(realReturn.value),
  startDate: startDateError(startDate.value),
}))

function shownError(field: Field): string {
  return attempted.value ? errors.value[field] : ''
}

function fieldType(field: Field): string {
  return shownError(field) ? 'is-danger' : ''
}

const requiredNetWorth = computed<NumberInputValue>(() => {
  const income = Number(monthlyIncome.value)
  const yearlyYield = Number(incomeYield.value)
  if (income <= 0 || yearlyYield <= 0) return ''
  return Math.round((income * 12 * 100 * 100) / yearlyYield) / 100
})

const requiredReserve = computed(
  () => Number(monthlyCost.value) * Number(coverageMonths.value) || null,
)

const currentReserve = computed(() => {
  if (props.strategyValue === null) return '—'
  const value = fmt.money(props.strategyValue)
  const cost = Number(monthlyCost.value)
  if (cost <= 0) return value
  return `${value} · ${monthsLabel(Math.round((props.strategyValue / cost) * 10) / 10)}`
})

function payload(): GoalPayload {
  if (type.value === 'EMERGENCY_RESERVE') {
    return {
      type: type.value,
      monthlyCost: Number(monthlyCost.value),
      coverageMonths: Number(coverageMonths.value),
    }
  }
  const accumulation = {
    type: type.value,
    monthlyContribution: Number(monthlyContribution.value),
    realReturn: Number(realReturn.value),
    startDate: toIsoDate(startDate.value!),
  }
  if (type.value === 'NET_WORTH') {
    return { ...accumulation, targetAmount: Number(targetAmount.value) }
  }
  return {
    ...accumulation,
    monthlyIncome: Number(monthlyIncome.value),
    incomeYield: Number(incomeYield.value),
  }
}

async function submit() {
  attempted.value = true
  if (FIELDS[type.value].some((field) => errors.value[field]) || submitting.value) return
  submitting.value = true
  try {
    await goalsStore.save(props.strategy.id, payload())
    toast.open({ message: 'Objetivo salvo.', type: 'is-success' })
    emit('close')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AppModal
    :title="goal ? 'Editar objetivo' : 'Definir objetivo'"
    :subtitle="goalSubtitle(type, strategy.name)"
    wide
    :dismissible="!submitting"
    submit-label="Salvar objetivo"
    submit-icon="check"
    :submitting="submitting"
    @close="emit('close')"
    @submit="submit"
  >
    <b-field label="Tipo de objetivo">
      <SegmentedControl v-model="type" :options="GOAL_TYPES" group-label="Tipo de objetivo" />
    </b-field>

    <div class="fixed-grid has-2-cols mb-3">
      <div class="grid is-gap-2">
        <b-field
          v-if="type === 'NET_WORTH'"
          :label-for="`${fieldId}-valor-alvo`"
          class="cell is-col-span-2-mobile mb-0"
          :type="fieldType('targetAmount')"
          :message="shownError('targetAmount')"
        >
          <template #label>
            <FieldLabel
              text="Valor alvo"
              tip="Em dinheiro de hoje. O app não corrige este número: edite se o alvo mudar."
            />
          </template>
          <NumberInput
            :id="`${fieldId}-valor-alvo`"
            v-model="targetAmount"
            prefix="R$"
            data-testid="goal-target"
          />
        </b-field>

        <template v-if="type === 'MONTHLY_INCOME'">
          <b-field
            class="cell is-col-span-2-mobile mb-0"
            :type="fieldType('monthlyIncome')"
            :label-for="`${fieldId}-renda-mensal`"
            :message="shownError('monthlyIncome')"
          >
            <template #label>
              <FieldLabel text="Renda mensal" tip="Em dinheiro de hoje." />
            </template>
            <NumberInput
              :id="`${fieldId}-renda-mensal`"
              v-model="monthlyIncome"
              prefix="R$"
              data-testid="goal-income"
            />
          </b-field>
          <b-field
            class="cell is-col-span-2-mobile mb-0"
            :type="fieldType('incomeYield')"
            :label-for="`${fieldId}-rendimento`"
            :message="shownError('incomeYield')"
          >
            <template #label>
              <FieldLabel
                text="Rendimento da renda"
                tip="Quanto o patrimônio paga por ano, já descontada a inflação. Define quanto é preciso juntar."
              />
            </template>
            <NumberInput
              :id="`${fieldId}-rendimento`"
              v-model="incomeYield"
              suffix="% a.a."
              data-testid="goal-yield"
            />
          </b-field>
        </template>

        <template v-if="type !== 'EMERGENCY_RESERVE'">
          <b-field
            class="cell is-col-span-2-mobile mb-0"
            :type="fieldType('monthlyContribution')"
            :label-for="`${fieldId}-aporte-mensal`"
            :message="shownError('monthlyContribution')"
          >
            <template #label>
              <FieldLabel
                text="Aporte mensal"
                tip="Quanto você pretende colocar por mês, em dinheiro de hoje."
              />
            </template>
            <NumberInput
              :id="`${fieldId}-aporte-mensal`"
              v-model="monthlyContribution"
              prefix="R$"
              data-testid="goal-contribution"
            />
          </b-field>
          <b-field
            class="cell is-col-span-2-mobile mb-0"
            :type="fieldType('realReturn')"
            :label-for="`${fieldId}-rentabilidade`"
            :message="shownError('realReturn')"
          >
            <template #label>
              <FieldLabel
                text="Rentabilidade real"
                :tip="
                  type === 'NET_WORTH'
                    ? 'Quanto você espera render por ano acima da inflação.'
                    : 'Quanto você espera render por ano acima da inflação enquanto acumula.'
                "
              />
            </template>
            <NumberInput
              :id="`${fieldId}-rentabilidade`"
              v-model="realReturn"
              suffix="% a.a."
              data-testid="goal-return"
            />
          </b-field>
          <b-field
            class="cell is-col-span-2-mobile mb-0"
            :type="fieldType('startDate')"
            :label-for="`${fieldId}-data-de-inicio`"
            :message="shownError('startDate')"
          >
            <template #label>
              <FieldLabel
                text="Data de início"
                tip="A linha planejada parte do valor da estratégia nesta data."
              />
            </template>
            <DateInput
              v-model="startDate"
              :input-id="`${fieldId}-data-de-inicio`"
              :max-date="today"
            />
          </b-field>
        </template>

        <b-field
          v-if="type === 'MONTHLY_INCOME'"
          class="cell is-col-span-2-mobile mb-0"
          :label-for="`${fieldId}-patrimonio-necessario`"
        >
          <template #label>
            <FieldLabel
              text="Patrimônio necessário"
              tip="Renda mensal × 12 ÷ rendimento da renda."
            />
          </template>
          <NumberInput
            :id="`${fieldId}-patrimonio-necessario`"
            :model-value="requiredNetWorth"
            prefix="R$"
            disabled
            data-testid="goal-required"
          />
        </b-field>

        <template v-if="type === 'EMERGENCY_RESERVE'">
          <b-field
            class="cell is-col-span-2-mobile mb-0"
            :type="fieldType('monthlyCost')"
            :label-for="`${fieldId}-custo-de-vida`"
            :message="shownError('monthlyCost')"
          >
            <template #label>
              <FieldLabel text="Custo de vida mensal" tip="Em dinheiro de hoje." />
            </template>
            <NumberInput
              :id="`${fieldId}-custo-de-vida`"
              v-model="monthlyCost"
              prefix="R$"
              data-testid="goal-cost"
            />
          </b-field>
          <b-field
            label="Meses de cobertura"
            :label-for="`${fieldId}-meses-de-cobertura`"
            class="cell is-col-span-2-mobile mb-0"
            :type="fieldType('coverageMonths')"
            :message="shownError('coverageMonths')"
          >
            <NumberInput
              :id="`${fieldId}-meses-de-cobertura`"
              v-model="coverageMonths"
              mode="decimal"
              suffix="meses"
              data-testid="goal-months"
            />
          </b-field>
        </template>
      </div>
    </div>

    <div
      v-if="type === 'EMERGENCY_RESERVE'"
      class="notification is-size-7 mb-0"
      data-testid="goal-reserve-summary"
    >
      <div class="is-flex is-justify-content-space-between is-gap-3">
        <span>Reserva necessária</span>
        <strong>{{ requiredReserve === null ? '—' : fmt.money(requiredReserve) }}</strong>
      </div>
      <div class="is-flex is-justify-content-space-between is-gap-3 mt-1">
        <span>Valor atual da estratégia</span>
        <strong class="has-text-right">{{ currentReserve }}</strong>
      </div>
    </div>
  </AppModal>
</template>
