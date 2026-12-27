<script setup lang="ts">
import Card from '@/components/ui/Card.vue'
import { WALLET_TYPES } from '@/utils/walletTypes'
import type { AssetType, HoldingType } from '@/types'

defineProps<{
  types: (AssetType | HoldingType)[]
  noun: string
  editable: boolean
  showKinds?: boolean
}>()

const emit = defineEmits<{
  rename: [type: AssetType | HoldingType]
  remove: [type: AssetType | HoldingType]
}>()
</script>

<template>
  <Card class="table-card">
    <div class="table-wrap">
      <div class="table-scroll">
        <table data-testid="data-table" class="inv-table">
          <thead>
            <tr>
              <th>Nome</th>
              <th v-if="showKinds">Aplica-se a</th>
              <th class="c-num has-text-right">Investimentos</th>
              <th v-if="editable" data-testid="actions-cell" class="c-act is-wide">Ações</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="type in types" :key="type.id">
              <td data-testid="type-name" class="has-text-weight-bold">{{ type.name }}</td>
              <td v-if="showKinds">
                <div v-if="'kinds' in type" class="tags" data-testid="type-kinds">
                  <span v-for="kind in type.kinds" :key="kind" class="tag">{{
                    WALLET_TYPES[kind].label
                  }}</span>
                </div>
              </td>
              <td data-testid="numeric-cell" class="c-num has-text-right">{{ type.usageCount }}</td>
              <td v-if="editable" data-testid="actions-cell" class="c-act">
                <div class="is-flex is-gap-1 is-justify-content-center">
                  <b-button
                    outlined
                    type="is-primary"
                    size="is-small"
                    icon-left="pencil"
                    :aria-label="`Renomear ${type.name}`"
                    @click="emit('rename', type)"
                  />
                  <b-tooltip
                    v-if="type.usageCount > 0"
                    :label="`Não é possível remover: ${noun} em uso`"
                    position="is-left"
                  >
                    <b-button
                      outlined
                      type="is-danger"
                      size="is-small"
                      icon-left="delete"
                      :aria-label="`Remover ${type.name}`"
                      disabled
                    />
                  </b-tooltip>
                  <b-button
                    v-else
                    outlined
                    type="is-danger"
                    size="is-small"
                    icon-left="delete"
                    :aria-label="`Remover ${type.name}`"
                    @click="emit('remove', type)"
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
