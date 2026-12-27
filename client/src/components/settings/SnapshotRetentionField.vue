<script setup lang="ts">
import { computed, ref, useId, watch } from 'vue'
import { useToast } from 'buefy'
import { safeHtml, useConfirmDialog } from '@/composables/useConfirmDialog'
import { useConfigurationsStore } from '@/stores/configurations'

const CONFIGURATION_KEY = 'snapshot_retention'
const OPTIONS_FROM_SHORTEST = [
  { value: 'TWO_MONTHS', label: '2 meses' },
  { value: 'SIX_MONTHS', label: '6 meses' },
  { value: 'ONE_YEAR', label: '1 ano' },
  { value: 'FOREVER', label: 'Para sempre' },
]

defineProps<{ disabled: boolean }>()

const fieldId = useId()

const toast = useToast()
const { confirm } = useConfirmDialog()
const configurationsStore = useConfigurationsStore()

const storedOption = computed(
  () =>
    OPTIONS_FROM_SHORTEST.find(
      (option) => option.value === configurationsStore.values[CONFIGURATION_KEY],
    ) ?? OPTIONS_FROM_SHORTEST[OPTIONS_FROM_SHORTEST.length - 1],
)
const selectedValue = ref(storedOption.value.value)

watch(storedOption, showStoredValue)

function showStoredValue() {
  selectedValue.value = storedOption.value.value
}

async function save(value: string) {
  try {
    await configurationsStore.updateConfiguration(CONFIGURATION_KEY, value)
  } catch {
    showStoredValue()
    return
  }
  toast.open({ message: 'Histórico diário atualizado.', type: 'is-success' })
}

async function choose(value: string) {
  const chosenIndex = OPTIONS_FROM_SHORTEST.findIndex((option) => option.value === value)
  selectedValue.value = value
  if (chosenIndex >= OPTIONS_FROM_SHORTEST.indexOf(storedOption.value)) {
    await save(value)
    return
  }
  confirm({
    title: 'Reduzir o histórico diário?',
    message: safeHtml`Os registros diários com mais de ${OPTIONS_FROM_SHORTEST[chosenIndex].label} serão apagados no dia 1º do próximo mês e não poderão ser recuperados.`,
    confirmText: 'Reduzir',
    onConfirm: () => save(value),
    onCancel: showStoredValue,
  })
}
</script>

<template>
  <b-field
    :label-for="fieldId"
    label="Manter o histórico diário por"
    message="Todo mês, os registros diários mais antigos são apagados. O último valor de cada mês é mantido."
    class="mt-4"
  >
    <b-select :id="fieldId" :compat-fallthrough="false" :model-value="selectedValue" :disabled="disabled" @update:model-value="choose">
      <option v-for="option in OPTIONS_FROM_SHORTEST" :key="option.value" :value="option.value">
        {{ option.label }}
      </option>
    </b-select>
  </b-field>
</template>
