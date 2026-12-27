<script setup lang="ts">
import { onMounted, useId } from 'vue'
import AppModal from '@/components/ui/AppModal.vue'
import MoveHoldingList from '@/components/investments/MoveHoldingList.vue'
import { useMoveHoldingsForm } from '@/composables/useMoveHoldingsForm'
import { useWalletsStore } from '@/stores/wallets'
import { walletOptionLabel } from '@/utils/walletTypes'

const fieldId = useId()

const props = defineProps<{
  originWalletId?: string
  preselectedHoldingId?: string
}>()

const emit = defineEmits<{ moved: []; close: [] }>()

const walletsStore = useWalletsStore()

const {
  selectedOriginId,
  destinationId,
  holdings,
  loadingHoldings,
  moveAll,
  selected,
  quantities,
  submitting,
  error,
  origin,
  destinations,
  valid,
  select,
  setQuantity,
  load,
  submit,
} = useMoveHoldingsForm(
  { originWalletId: props.originWalletId, preselectedHoldingId: props.preselectedHoldingId },
  () => {
    emit('moved')
    emit('close')
  },
)

onMounted(load)
</script>

<template>
  <AppModal
    :dismissible="!submitting"
    title="Mover investimentos"
    subtitle="Leve investimentos para outra carteira do mesmo tipo e moeda, mantendo o histórico de compras."
    wide
    @close="emit('close')"
  >
    <b-message v-if="error" type="is-danger" size="is-small" data-testid="move-error">
      {{ error }}
    </b-message>

    <div class="fixed-grid has-2-cols mb-0">
      <div class="grid is-gap-2">
        <b-field
          v-if="!originWalletId"
          :label-for="`${fieldId}-carteira-de-origem`"
          label="Carteira de origem"
          class="cell is-col-span-2"
        >
          <b-select
            :id="`${fieldId}-carteira-de-origem`"
            :compat-fallthrough="false"
            :model-value="selectedOriginId || null"
            placeholder="Selecione a carteira"
            expanded
            data-testid="move-origin"
            @update:model-value="(id: string) => (selectedOriginId = id)"
          >
            <option v-for="wallet in walletsStore.wallets" :key="wallet.id" :value="wallet.id">
              {{ walletOptionLabel(wallet) }}
            </option>
          </b-select>
        </b-field>

        <b-field
          :label-for="`${fieldId}-carteira-de-destino`"
          label="Carteira de destino"
          class="cell is-col-span-2"
        >
          <b-select
            :id="`${fieldId}-carteira-de-destino`"
            :compat-fallthrough="false"
            :model-value="destinationId || null"
            placeholder="Selecione a carteira"
            expanded
            :disabled="destinations.length === 0"
            data-testid="move-destination"
            @update:model-value="(id: string) => (destinationId = id)"
          >
            <option v-for="wallet in destinations" :key="wallet.id" :value="wallet.id">
              {{ walletOptionLabel(wallet) }}
            </option>
          </b-select>
        </b-field>
      </div>
    </div>

    <b-message
      v-if="origin && destinations.length === 0"
      class="mt-2"
      type="is-info"
      size="is-small"
      data-testid="move-no-destination"
    >
      Nenhuma outra carteira do mesmo tipo e moeda para receber os investimentos.
    </b-message>

    <MoveHoldingList
      v-else-if="origin"
      v-model:move-all="moveAll"
      :holdings="holdings"
      :loading="loadingHoldings"
      :selected="selected"
      :quantities="quantities"
      @select="select"
      @update-quantity="setQuantity"
    />

    <template #footer>
      <b-button outlined type="is-danger" :disabled="submitting" @click="emit('close')"
        >Cancelar</b-button
      >
      <b-button
        type="is-primary"
        icon-left="swap-horizontal"
        :disabled="!valid"
        :loading="submitting"
        data-testid="move-submit"
        @click="submit"
      >
        Mover
      </b-button>
    </template>
  </AppModal>
</template>
