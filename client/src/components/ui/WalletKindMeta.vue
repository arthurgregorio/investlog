<script setup lang="ts">
import { WALLET_TYPES } from '@/utils/walletTypes'
import type { WalletKind } from '@/types'

defineProps<{ kind: WalletKind; tagLabel: string; walletName?: string }>()
</script>

<template>
  <div>
    <span v-if="walletName" data-testid="wallet-ref" class="wallet-ref">
      <span class="wref-dot" :style="{ background: WALLET_TYPES[kind].accent }" />
      {{ walletName }}
    </span>
    <span data-testid="type-tag" class="type-tag" :class="`tt-${kind.toLowerCase()}`">{{
      tagLabel
    }}</span>
  </div>
</template>
