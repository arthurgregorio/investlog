<script setup lang="ts">
import { fmt } from '@/composables/useFormat'
import { INCOME_TYPE_LABELS } from '@/utils/incomeLabels'
import type { IncomeRow } from '@/types'

defineProps<{ rows: IncomeRow[] }>()

const emit = defineEmits<{ edit: [income: IncomeRow]; remove: [income: IncomeRow] }>()
</script>

<template>
  <div class="table-scroll">
    <table class="inv-table income-table">
      <thead>
        <tr>
          <th>Data</th>
          <th>Ativo</th>
          <th>Tipo</th>
          <th class="c-num has-text-right">Valor bruto</th>
          <th class="c-num has-text-right">Imposto retido</th>
          <th class="c-num has-text-right">Valor líquido</th>
          <th class="c-act is-wide"><span class="is-sr-only">Ações</span></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="income in rows" :key="income.id" data-testid="income-row">
          <td>{{ fmt.date(income.incomeDate) }}</td>
          <td>
            <div class="has-text-weight-bold">
              {{ income.ticker }}
              <span v-if="income.holdingStatus === 'COMPLETED'" class="type-tag ml-2">Vendida</span>
            </div>
            <div class="is-size-7 has-text-muted">
              {{ income.holdingName }} · {{ income.walletName }}
            </div>
          </td>
          <td>{{ INCOME_TYPE_LABELS[income.type] }}</td>
          <td class="c-num has-text-right">
            {{ fmt.money(income.grossAmount, income.walletCurrency) }}
          </td>
          <td class="c-num has-text-right" data-testid="income-row-tax">
            <span v-if="!income.tax" class="gl-empty">—</span>
            <template v-else>{{ fmt.money(income.tax, income.walletCurrency) }}</template>
          </td>
          <td class="c-num has-text-right has-text-weight-bold gl-up">
            {{ fmt.money(income.netAmount, income.walletCurrency) }}
          </td>
          <td class="c-act is-wide">
            <div class="is-flex is-justify-content-flex-end is-gap-0.5">
              <b-button
                type="is-ghost"
                size="is-small"
                icon-left="pencil"
                :aria-label="`Editar provento de ${income.ticker}`"
                data-testid="income-edit"
                @click="emit('edit', income)"
              />
              <b-button
                type="is-danger"
                outlined
                size="is-small"
                icon-left="delete"
                :aria-label="`Remover provento de ${income.ticker}`"
                data-testid="income-remove"
                @click="emit('remove', income)"
              />
            </div>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
.income-table > tbody > tr > td.c-num {
  white-space: nowrap;
}
</style>
