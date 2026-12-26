<script setup lang="ts">
import { onMounted, ref, watch, type ComponentPublicInstance } from 'vue'
import { fmt } from '@/composables/useFormat'
import { parseTypedDate } from '@/utils/typedDate'

const props = defineProps<{ modelValue: Date | null; inputId?: string }>()
const emit = defineEmits<{ 'update:modelValue': [Date | null] }>()

const picker = ref<(ComponentPublicInstance & { togglePicker: (active: boolean) => void }) | null>(
  null,
)

// b-datepicker forwards an id to its wrapper element, never to the text field a label must point at.
function applyInputId() {
  if (props.inputId) picker.value?.$el.querySelector('input')?.setAttribute('id', props.inputId)
}

onMounted(applyInputId)
watch(() => props.inputId, applyInputId, { flush: 'post' })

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
