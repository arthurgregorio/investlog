<script setup lang="ts">
import Card from '@/components/ui/Card.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import TickerBadge from '@/components/ui/TickerBadge.vue'
import { fmt } from '@/composables/useFormat'
import { INCOME_TYPE_LABELS } from '@/utils/incomeLabels'
import { badgeColor, WALLET_TYPES } from '@/utils/walletTypes'
import type { IncomeDraft } from '@/utils/incomeDrafts'

defineProps<{ drafts: IncomeDraft[] }>()

const emit = defineEmits<{ edit: [draft: IncomeDraft]; remove: [draft: IncomeDraft] }>()

function net(draft: IncomeDraft): string {
  return fmt.money(draft.values.grossAmount - draft.values.tax, draft.holding.walletCurrency)
}
</script>

<template>
  <Card class="table-card mb-0" data-testid="income-drafts">
    <div class="card-body">
      <div class="chart-title">Lista para registrar</div>
      <div class="sub-caption">Do último adicionado para o primeiro</div>
    </div>
    <div v-if="drafts.length === 0" class="p-4">
      <EmptyState
        icon="hand-coin-outline"
        title="Nenhum provento na lista"
        text="Preencha os dados acima e clique em Adicionar. Você confere tudo aqui antes de registrar."
      />
    </div>
    <div v-else class="table-wrap">
      <div class="table-scroll">
        <table class="inv-table income-drafts">
          <thead>
            <tr>
              <th>Ativo</th>
              <th class="is-hidden-touch">Carteira</th>
              <th class="is-hidden-touch">Data</th>
              <th class="is-hidden-touch">Tipo</th>
              <th class="c-num has-text-right is-hidden-touch">Valor bruto</th>
              <th class="c-num has-text-right is-hidden-touch">Impostos</th>
              <th class="c-num has-text-right">Valor líquido</th>
              <th class="c-act is-wide"><span class="is-sr-only">Ações</span></th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="draft in drafts"
              :key="draft.key"
              :class="{ 'has-error': draft.error }"
              data-testid="income-draft"
            >
              <td>
                <div class="is-flex is-align-items-center is-gap-1.5">
                  <TickerBadge
                    :ticker="draft.holding.ticker"
                    :color="badgeColor(draft.holding.ticker, 'STOCKS')"
                  />
                  <div class="name-meta">
                    <div class="t-ticker">
                      {{ draft.holding.ticker }}
                      <span v-if="draft.holding.status === 'COMPLETED'" class="type-tag ml-2"
                        >Vendida</span
                      >
                    </div>
                    <div class="t-name is-hidden-touch">{{ draft.holding.name }}</div>
                    <div class="t-name is-hidden-desktop">
                      {{ INCOME_TYPE_LABELS[draft.values.type] }}
                      {{ fmt.date(draft.values.incomeDate) }}
                    </div>
                    <div v-if="draft.error" class="is-size-7 has-text-danger-on-scheme">
                      {{ draft.error }}
                    </div>
                  </div>
                </div>
              </td>
              <td class="is-hidden-touch">
                <span class="wallet-ref">
                  <span class="wref-dot" :style="{ background: WALLET_TYPES.STOCKS.accent }" />
                  {{ draft.holding.walletName }}
                </span>
              </td>
              <td class="is-hidden-touch">{{ fmt.date(draft.values.incomeDate) }}</td>
              <td class="is-hidden-touch">{{ INCOME_TYPE_LABELS[draft.values.type] }}</td>
              <td class="c-num has-text-right is-hidden-touch">
                {{ fmt.money(draft.values.grossAmount, draft.holding.walletCurrency) }}
              </td>
              <td class="c-num has-text-right is-hidden-touch">
                <span v-if="!draft.values.tax" class="gl-empty">—</span>
                <template v-else>
                  {{ fmt.money(draft.values.tax, draft.holding.walletCurrency) }}
                </template>
              </td>
              <td class="c-num has-text-right has-text-weight-bold">{{ net(draft) }}</td>
              <td class="c-act is-wide">
                <div class="is-flex is-justify-content-flex-end is-gap-0.5">
                  <b-button
                    type="is-ghost"
                    size="is-small"
                    icon-left="pencil"
                    :aria-label="`Editar provento de ${draft.holding.ticker}`"
                    data-testid="draft-edit"
                    @click="emit('edit', draft)"
                  />
                  <b-button
                    type="is-danger"
                    outlined
                    size="is-small"
                    icon-left="delete"
                    :aria-label="`Remover provento de ${draft.holding.ticker}`"
                    data-testid="draft-remove"
                    @click="emit('remove', draft)"
                  />
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </Card>
</template>

<style scoped>
.income-drafts td.c-num {
  white-space: nowrap;
}

.income-drafts tr.has-error > td {
  background: var(--down-faint);
}

@media (width <= 1023px) {
  .inv-table.income-drafts {
    min-width: 0;
  }

  .income-drafts > :is(thead, tbody) > tr > :is(th, td) {
    padding-left: 8px;
    padding-right: 8px;
  }

  .income-drafts .t-name {
    max-width: 90px;
    white-space: normal;
  }

  .income-drafts > :is(thead, tbody) > tr > .c-act {
    width: 1%;
  }
}
</style>
