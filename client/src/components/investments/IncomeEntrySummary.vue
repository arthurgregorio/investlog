<script setup lang="ts">
import { computed } from 'vue'
import { fmt } from '@/composables/useFormat'

export interface WalletCashTotal {
  walletId: string
  walletName: string
  currency: string
  amount: number
}

const props = defineProps<{
  count: number
  totals: WalletCashTotal[]
  blocked: boolean
  saving: boolean
}>()

const emit = defineEmits<{ submit: [] }>()

const submitLabel = computed(() => {
  if (props.count === 0) return 'Registrar'
  return `Registrar ${props.count} ${props.count === 1 ? 'provento' : 'proventos'}`
})
</script>

<template>
  <aside class="card filter-rail income-summary">
    <div
      class="is-flex is-justify-content-space-between is-align-items-center px-4 py-3 is-hidden-touch"
    >
      <h2 class="is-flex is-align-items-center is-gap-1 has-text-weight-bold">Resumo</h2>
    </div>
    <div class="px-4 pb-4 is-flex is-flex-direction-column is-gap-1.5 income-summary-body">
      <div class="notification is-size-7 mb-0" data-testid="income-totals">
        <div class="is-flex is-justify-content-space-between is-hidden-touch">
          <span>Proventos na lista</span><strong>{{ count }}</strong>
        </div>
        <div
          v-for="total in totals"
          :key="total.walletId"
          class="is-flex is-justify-content-space-between mt-1"
        >
          <span>Caixa de {{ total.walletName }}</span>
          <strong class="has-text-success">{{ fmt.money(total.amount, total.currency) }}</strong>
        </div>
      </div>
      <b-button
        type="is-success"
        expanded
        icon-left="check"
        :disabled="count === 0 || blocked"
        :loading="saving"
        data-testid="income-register"
        @click="emit('submit')"
      >
        {{ submitLabel }}
      </b-button>
      <p class="is-size-7 has-text-grey is-hidden-touch">
        O valor líquido entra no caixa da carteira na data do provento e conta como lucro realizado.
        Nada é registrado antes de você confirmar aqui.
      </p>
    </div>
  </aside>
</template>

<style scoped>
.income-summary {
  position: sticky;
  top: 16px;
  flex-basis: 288px;
  max-width: 304px;
}

.income-summary strong {
  white-space: nowrap;
}

@media (width <= 1023px) {
  .income-summary {
    order: 2;
    flex: none;
    max-width: none;
    top: auto;
    bottom: 0;
    z-index: 5;
    box-shadow: var(--shadow-raised);
  }

  .income-summary-body {
    padding: 12px;
  }

  .income-summary .notification {
    padding: 8px 12px;
  }
}
</style>
