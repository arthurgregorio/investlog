import { computed, ref } from 'vue'
import { fromIsoDate, toIsoDate } from '@/utils/isoDate'
import type { IncomeType, IncomeValues } from '@/types'

export function useIncomeFields(entry?: IncomeValues, initialType: IncomeType = 'DIVIDEND') {
  const date = ref<Date | null>(entry ? fromIsoDate(entry.incomeDate) : new Date())
  const type = ref<IncomeType>(entry?.type ?? initialType)
  const grossAmount = ref<number | ''>(entry?.grossAmount ?? '')
  const tax = ref<number | ''>(entry?.tax || '')

  const gross = computed(() => Number(grossAmount.value || 0))
  const taxAmount = computed(() => Number(tax.value || 0))

  const dateError = computed(() =>
    date.value && toIsoDate(date.value) > toIsoDate(new Date()) ? 'Não pode ser futura' : '',
  )
  const taxError = computed(() =>
    gross.value > 0 && taxAmount.value >= gross.value ? 'Maior que o bruto' : '',
  )
  const netAmount = computed(() => (taxError.value ? null : gross.value - taxAmount.value))
  const valid = computed(
    () => !!date.value && !dateError.value && gross.value > 0 && !taxError.value,
  )

  const changed = computed(
    () =>
      !!entry &&
      !!date.value &&
      (toIsoDate(date.value) !== entry.incomeDate ||
        type.value !== entry.type ||
        gross.value !== entry.grossAmount ||
        taxAmount.value !== entry.tax),
  )

  function values(): IncomeValues {
    return {
      incomeDate: toIsoDate(date.value!),
      type: type.value,
      grossAmount: gross.value,
      tax: taxAmount.value,
    }
  }

  function clearAmounts() {
    grossAmount.value = ''
    tax.value = ''
  }

  return {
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
    clearAmounts,
  }
}
