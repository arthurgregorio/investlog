<script setup lang="ts">
import { fmt } from '@/composables/useFormat'
import { useIsPhone } from '@/composables/useIsPhone'
import { INCOME_TYPE_LABELS } from '@/utils/incomeLabels'
import type { IncomeRow } from '@/types'

defineProps<{ rows: IncomeRow[] }>()

const emit = defineEmits<{ edit: [income: IncomeRow]; remove: [income: IncomeRow] }>()

const isPhone = useIsPhone()
</script>

<template>
  <div class="table-scroll">
    <table
      data-testid="data-table"
      class="inv-table income-table"
      :class="{ 'phone-table': isPhone }"
    >
      <thead v-if="!isPhone">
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
          <template v-if="isPhone">
            <td>
              <div class="has-text-weight-bold">
                {{ income.ticker }}
                <span v-if="income.holdingStatus === 'COMPLETED'" class="type-tag ml-2">
                  Vendida
                </span>
              </div>
              <div class="is-size-7 has-text-muted">
                {{ income.holdingName }} · {{ income.walletName }}
              </div>
              <div class="t-name c-num">
                {{ fmt.date(income.incomeDate) }} · {{ INCOME_TYPE_LABELS[income.type] }}
              </div>
            </td>
            <td class="c-num has-text-right phone-figures">
              <div class="has-text-weight-bold gl-up">
                {{ fmt.money(income.netAmount, income.walletCurrency) }}
              </div>
              <div v-if="income.tax" data-testid="income-row-tax">
                <div class="t-name c-num">
                  Bruto {{ fmt.money(income.grossAmount, income.walletCurrency) }}
                </div>
                <div class="t-name c-num">
                  IR {{ fmt.money(income.tax, income.walletCurrency) }}
                </div>
              </div>
            </td>
            <td class="phone-action">
              <b-dropdown aria-role="list" position="is-bottom-left">
                <template #trigger>
                  <b-button
                    type="is-ghost"
                    icon-left="dots-vertical"
                    class="touch-target"
                    :aria-label="`Ações do provento de ${income.ticker}`"
                    data-testid="income-menu"
                  />
                </template>
                <b-dropdown-item
                  aria-role="listitem"
                  data-testid="income-edit"
                  @click="emit('edit', income)"
                >
                  <b-icon icon="pencil" size="is-small" /> Editar
                </b-dropdown-item>
                <b-dropdown-item
                  aria-role="listitem"
                  class="has-text-danger"
                  data-testid="income-remove"
                  @click="emit('remove', income)"
                >
                  <b-icon icon="delete" size="is-small" /> Remover
                </b-dropdown-item>
              </b-dropdown>
            </td>
          </template>
          <template v-else>
            <td>{{ fmt.date(income.incomeDate) }}</td>
            <td>
              <div class="has-text-weight-bold">
                {{ income.ticker }}
                <span v-if="income.holdingStatus === 'COMPLETED'" class="type-tag ml-2"
                  >Vendida</span
                >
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
          </template>
        </tr>
      </tbody>
    </table>
  </div>
</template>
