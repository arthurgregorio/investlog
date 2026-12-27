<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{
  activeKey: string | null
  direction: 'asc' | 'desc'
  showWallet?: boolean
}>()
const emit = defineEmits<{ sort: [key: string] }>()

const options = computed(() => [
  { key: 'asset', label: 'Ativo' },
  ...(props.showWallet ? [{ key: 'wallet', label: 'Carteira · tipo' }] : []),
  { key: 'price', label: 'Preço atual' },
  { key: 'current', label: 'Valor atual' },
  { key: 'gainPct', label: 'Resultado' },
])

const activeOption = computed(() => options.value.find((option) => option.key === props.activeKey))
const directionIcon = computed(() => (props.direction === 'asc' ? 'chevron-up' : 'chevron-down'))
const directionLabel = computed(() => (props.direction === 'asc' ? 'crescente' : 'decrescente'))
</script>

<template>
  <b-dropdown aria-role="list" expanded class="phone-dropdown">
    <template #trigger>
      <b-button
        expanded
        class="touch-target"
        icon-left="sort"
        :icon-right="activeOption ? directionIcon : undefined"
        :aria-label="activeOption ? `Ordenar por ${activeOption.label}` : 'Ordenar'"
        data-testid="sort-menu-trigger"
      >
        {{ activeOption?.label ?? 'Ordenar' }}
      </b-button>
    </template>

    <p class="actions-group-label" aria-hidden="true">Ordenar por</p>
    <b-dropdown-item
      v-for="option in options"
      :key="option.key"
      aria-role="listitem"
      :class="{ 'has-text-weight-bold has-text-primary': option === activeOption }"
      :data-testid="`sort-${option.key}`"
      @click="emit('sort', option.key)"
    >
      <b-icon :icon="option === activeOption ? directionIcon : 'blank'" size="is-small" />
      {{ option.label }}
      <span v-if="option === activeOption" class="is-sr-only" data-testid="sort-direction"
        >, {{ directionLabel }}</span
      >
    </b-dropdown-item>
  </b-dropdown>
</template>
