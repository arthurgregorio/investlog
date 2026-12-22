<script setup lang="ts">
import { ref } from 'vue'
import { fmt } from '@/composables/useFormat'
import { parseTypedDate } from '@/utils/typedDate'

defineProps<{ modelValue: Date | null }>()
const emit = defineEmits<{ 'update:modelValue': [Date | null] }>()

const picker = ref<{ togglePicker: (active: boolean) => void } | null>(null)

defineExpose({ close: () => picker.value?.togglePicker(false) })
</script>
<template>
  <b-datepicker
    ref="picker"
    :model-value="modelValue"
    locale="pt-BR"
    trap-focus
    append-to-body
    editable
    inputmode="none"
    :mobile-native="false"
    :date-formatter="fmt.calendarDate"
    :date-parser="parseTypedDate"
    @update:model-value="emit('update:modelValue', $event)"
  />
</template>
