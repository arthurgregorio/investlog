<script setup lang="ts">
import NumberInput from '@/components/ui/NumberInput.vue'
import type { NumberInputValue } from '@/utils/numberInput'

defineOptions({ inheritAttrs: false })
defineProps<{ allDisabled?: boolean; allTestId?: string }>()

const amount = defineModel<NumberInputValue>({ required: true })
const all = defineModel<boolean>('all', { required: true })
</script>

<template>
  <div class="control is-expanded">
    <NumberInput v-bind="$attrs" v-model="amount" :disabled="all" />
  </div>
  <div class="control is-flex is-align-items-center">
    <b-checkbox v-model="all" :disabled="allDisabled" :data-testid="allTestId">Tudo</b-checkbox>
  </div>
</template>
