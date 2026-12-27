<script setup lang="ts">
import { fmt } from '@/composables/useFormat'

defineProps<{ cash: number; currency: string; phone?: boolean }>()
const emit = defineEmits<{ transfer: []; 'withdraw-to-bank': [] }>()
</script>

<template>
  <tr data-testid="cash-row">
    <td>
      <div class="is-flex is-align-items-center is-gap-1.5">
        <b-icon
          data-testid="ticker-badge"
          icon="cash"
          custom-size="mdi-24px"
          class="ticker-badge cash-badge"
        />
        <div>
          <div class="t-ticker">Caixa</div>
          <div class="t-name phone-wrap">Disponível para compras</div>
        </div>
      </div>
    </td>
    <template v-if="phone">
      <td
        class="c-num has-text-right has-text-weight-bold phone-figures"
        data-testid="cash-row-value"
      >
        {{ fmt.money(cash, currency) }}
      </td>
      <td class="phone-action">
        <b-dropdown aria-role="list" position="is-bottom-left">
          <template #trigger>
            <b-button
              type="is-ghost"
              icon-left="dots-vertical"
              class="touch-target"
              aria-label="Ações do caixa"
              data-testid="cash-row-menu"
            />
          </template>
          <b-dropdown-item
            aria-role="listitem"
            data-testid="cash-row-transfer"
            @click="emit('transfer')"
          >
            <b-icon icon="bank-transfer" size="is-small" /> Transferir caixa
          </b-dropdown-item>
          <b-dropdown-item
            aria-role="listitem"
            data-testid="cash-row-withdraw"
            @click="emit('withdraw-to-bank')"
          >
            <b-icon icon="bank-outline" size="is-small" /> Sacar para o banco
          </b-dropdown-item>
        </b-dropdown>
      </td>
    </template>
    <template v-else>
      <td>
        <span class="type-tag">Caixa</span>
      </td>
      <td class="c-num has-text-right">—</td>
      <td class="c-num has-text-right"><span class="gl-empty">—</span></td>
      <td class="c-num has-text-right"><span class="gl-empty">—</span></td>
      <td class="c-num has-text-right has-text-weight-bold" data-testid="cash-row-value">
        {{ fmt.money(cash, currency) }}
      </td>
      <td class="c-num has-text-right"><span class="gl-empty">—</span></td>
      <td class="c-act is-wide">
        <div class="is-flex is-justify-content-flex-end">
          <b-tooltip label="Transferir caixa" position="is-left">
            <b-button
              type="is-ghost"
              icon-left="bank-transfer"
              aria-label="Transferir caixa"
              data-testid="cash-row-transfer"
              @click="emit('transfer')"
            />
          </b-tooltip>
          <b-tooltip label="Sacar para o banco" position="is-left">
            <b-button
              type="is-ghost"
              icon-left="bank-outline"
              aria-label="Sacar para o banco"
              data-testid="cash-row-withdraw"
              @click="emit('withdraw-to-bank')"
            />
          </b-tooltip>
        </div>
      </td>
    </template>
  </tr>
</template>

<style scoped>
.ticker-badge.cash-badge {
  width: 36px;
  height: 36px;
  background: var(--neutral-fill);
}
</style>
