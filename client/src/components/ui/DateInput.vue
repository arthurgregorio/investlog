<script setup lang="ts">
import { fmt } from '@/composables/useFormat'
import { parseTypedDate } from '@/utils/typedDate'

defineProps<{ modelValue: Date | null }>()
const emit = defineEmits<{ 'update:modelValue': [Date | null] }>()
</script>
<template>
  <b-datepicker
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
