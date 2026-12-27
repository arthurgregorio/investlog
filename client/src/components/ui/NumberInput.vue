<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  formatNumberInput,
  maskNumberInput,
  parseNumberInput,
  type NumberInputMode,
  type NumberInputValue,
} from '@/utils/numberInput'

defineOptions({ inheritAttrs: false })
const props = withDefaults(
  defineProps<{
    modelValue: NumberInputValue
    mode?: NumberInputMode
    placeholder?: string
    prefix?: string
    suffix?: string
  }>(),
  { mode: 'cents', placeholder: '', prefix: '', suffix: '' },
)
const emit = defineEmits<{ 'update:modelValue': [value: NumberInputValue] }>()

const hasAddon = computed(() => props.prefix !== '' || props.suffix !== '')
const inputMode = computed(() => (props.mode === 'cents' ? 'numeric' : 'decimal'))

const text = ref(formatNumberInput(props.modelValue, props.mode))
let selection: { start: number; end: number } | undefined

watch(
  () => props.modelValue,
  (value) => {
    if (value !== parseNumberInput(text.value)) text.value = formatNumberInput(value, props.mode)
  },
)

watch(
  () => props.mode,
  (mode) => {
    text.value = formatNumberInput(props.modelValue, mode)
  },
)

function rememberSelection(event: Event) {
  const input = event.target as HTMLInputElement
  selection = { start: input.selectionStart ?? 0, end: input.selectionEnd ?? 0 }
}

// Runs in the capture phase so the field already holds the masked text when b-input's own v-model
// reads it. Masking afterwards would leave a refused character on screen: the model does not
// change, so Vue has nothing to re-render.
function maskTyped(event: Event) {
  const input = event.target as HTMLInputElement
  const { start, end } = selection ?? { start: 0, end: text.value.length }
  selection = undefined
  const replacesEverything = start === 0 && end === text.value.length

  const masked = maskNumberInput(
    {
      previous: replacesEverything ? '' : text.value,
      typed: input.value,
      editStart: start,
      caret: input.selectionStart ?? input.value.length,
    },
    props.mode,
  )
  input.value = masked.text
  input.setSelectionRange(masked.caret, masked.caret)
}

function onInput(value: string) {
  if (value === text.value) return
  text.value = value
  emit('update:modelValue', parseNumberInput(value))
}
</script>
<template>
  <div v-if="hasAddon" class="field has-addons mb-0" data-testid="number-addons">
    <div v-if="prefix" class="control">
      <span class="button is-static" data-testid="number-addon">{{ prefix }}</span>
    </div>
    <b-input
      type="text"
      :model-value="text"
      :placeholder="placeholder"
      :inputmode="inputMode"
      expanded
      v-bind="$attrs"
      :compat-fallthrough="!$attrs.id"
      @beforeinput="rememberSelection"
      @input.capture="maskTyped"
      @update:model-value="onInput"
    />
    <div v-if="suffix" class="control">
      <span class="button is-static" data-testid="number-addon">{{ suffix }}</span>
    </div>
  </div>
  <b-input
    v-else
    type="text"
    :model-value="text"
    :placeholder="placeholder"
    :inputmode="inputMode"
    v-bind="$attrs"
    :compat-fallthrough="!$attrs.id"
    @beforeinput="rememberSelection"
    @input.capture="maskTyped"
    @update:model-value="onInput"
  />
</template>
