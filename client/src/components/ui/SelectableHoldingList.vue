<script
  setup
  lang="ts"
  generic="
    Holding extends {
      id: string
      kind: WalletKind
      name: string
      ticker: string | null
      frozen: boolean
    }
  "
>
import FrozenBadge from '@/components/ui/FrozenBadge.vue'
import TickerBadge from '@/components/ui/TickerBadge.vue'
import { badgeColor } from '@/utils/walletTypes'
import type { WalletKind } from '@/types'

defineProps<{
  holdings: Holding[]
  loading: boolean
  selected: Record<string, boolean>
  checked: Record<string, boolean>
  emptyText: string
  itemTestId: string
  secondLine: (holding: Holding) => string
  marksFrozen?: boolean
}>()

const moveAll = defineModel<boolean>('moveAll', { required: true })

const emit = defineEmits<{ select: [holdingId: string, checked: boolean] }>()

defineSlots<{ extra?(props: { holding: Holding; displayName: string }): unknown }>()

function displayName(holding: Holding): string {
  return holding.ticker ?? holding.name
}
</script>

<template>
  <div class="move-list-head">
    <span class="kpi-label">Investimentos</span>
    <b-switch v-model="moveAll" :disabled="holdings.length === 0" data-testid="move-all">
      Mover tudo
    </b-switch>
  </div>

  <div class="move-list">
    <b-loading :is-full-page="false" :model-value="loading" />
    <p v-if="!loading && holdings.length === 0" class="move-hint">{{ emptyText }}</p>
    <div
      v-for="holding in holdings"
      :key="holding.id"
      class="move-item"
      :class="{ 'is-selected': moveAll || selected[holding.id] }"
      :data-testid="itemTestId"
    >
      <b-checkbox
        :model-value="!!checked[holding.id]"
        :disabled="moveAll"
        @update:model-value="(value: boolean) => emit('select', holding.id, value)"
      >
        <span class="is-sr-only">{{ displayName(holding) }}</span>
      </b-checkbox>
      <FrozenBadge v-if="marksFrozen && holding.frozen" />
      <TickerBadge
        v-else
        :ticker="displayName(holding)"
        :color="badgeColor(holding.ticker, holding.kind)"
      />
      <div class="move-item-meta">
        <div class="t-ticker" :data-testid="`${itemTestId}-name`">{{ displayName(holding) }}</div>
        <div class="t-name" :data-testid="`${itemTestId}-detail`">{{ secondLine(holding) }}</div>
      </div>
      <slot name="extra" :holding="holding" :display-name="displayName(holding)" />
    </div>
  </div>
</template>

<style scoped>
.move-hint {
  color: var(--text-muted);
  font-size: 13px;
  margin: 8px 0;
}

.move-list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 16px 0 8px;
}

.move-list {
  position: relative;
  min-height: 60px;
  max-height: 320px;
  overflow-y: auto;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.move-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-bottom: 1px solid var(--border-2);
}

.move-item:last-child {
  border-bottom: 0;
}

.move-item.is-selected {
  background: var(--surface-2);
}

.move-item .checkbox {
  margin-right: 0;
}

.move-item-meta {
  flex: 1;
  min-width: 0;
}

.move-item-meta .t-name {
  max-width: none;
}
</style>
