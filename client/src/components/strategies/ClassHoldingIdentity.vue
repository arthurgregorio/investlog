<script setup lang="ts">
import { computed } from 'vue'
import FrozenBadge from '@/components/ui/FrozenBadge.vue'
import HoldingSubtitle from '@/components/ui/HoldingSubtitle.vue'
import TickerBadge from '@/components/ui/TickerBadge.vue'
import WalletKindMeta from '@/components/ui/WalletKindMeta.vue'
import { badgeColor } from '@/utils/walletTypes'
import type { ClassHolding } from '@/types'

const props = defineProps<{
  holding: Pick<
    ClassHolding,
    | 'kind'
    | 'walletName'
    | 'ticker'
    | 'name'
    | 'typeLabel'
    | 'segmentLabel'
    | 'frozen'
    | 'maturityDate'
    | 'daysToMaturity'
  >
  compact?: boolean
}>()

const displayName = computed(() => props.holding.ticker ?? props.holding.name)
const tagLabel = computed(() => props.holding.segmentLabel ?? props.holding.typeLabel ?? '—')
</script>

<template>
  <td>
    <div class="is-flex is-align-items-center is-gap-1.5">
      <FrozenBadge v-if="holding.frozen" />
      <TickerBadge v-else :ticker="displayName" :color="badgeColor(holding.ticker, holding.kind)" />
      <div class="name-meta">
        <div class="t-ticker has-text-weight-bold">{{ displayName }}</div>
        <HoldingSubtitle :holding="holding" />
        <template v-if="compact">
          <slot />
          <WalletKindMeta
            data-testid="phone-kind"
            class="phone-kind"
            :kind="holding.kind"
            :tag-label="tagLabel"
            :wallet-name="holding.walletName"
          />
        </template>
      </div>
    </div>
  </td>
  <td v-if="!compact">
    <WalletKindMeta
      class="kind-meta"
      :kind="holding.kind"
      :tag-label="tagLabel"
      :wallet-name="holding.walletName"
    />
  </td>
</template>
