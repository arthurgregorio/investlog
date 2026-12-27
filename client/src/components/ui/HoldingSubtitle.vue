<script setup lang="ts">
import { computed } from 'vue'
import { maturityText, maturityToneClass, type Maturity } from '@/utils/maturity'

const props = defineProps<{ holding: Maturity & { ticker: string | null; name: string } }>()

const text = computed(() =>
  props.holding.ticker
    ? props.holding.name
    : (maturityText(props.holding) ?? 'Fundo de investimento'),
)
const toneClass = computed(() => (props.holding.ticker ? '' : maturityToneClass(props.holding)))
</script>

<template>
  <div data-testid="holding-subtitle" class="t-name" :class="toneClass">{{ text }}</div>
</template>
