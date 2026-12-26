<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { useToast } from 'buefy'
import AppModal from '@/components/ui/AppModal.vue'
import FieldLabel from '@/components/ui/FieldLabel.vue'
import NumberInput from '@/components/ui/NumberInput.vue'
import { holdingsApi } from '@/api/holdings'
import { fmt } from '@/composables/useFormat'
import type { WalletKind } from '@/types'

const props = defineProps<{
  holdingId: string
  walletId: string
  kind: WalletKind
  walletCurrency: string
  initialValue: number | null
}>()

const emit = defineEmits<{ updated: []; close: [] }>()

const toast = useToast()
const isFund = computed(() => props.kind === 'FUNDS')
const isStock = computed(() => props.kind === 'STOCKS')
const sym = computed(() => fmt.sym(props.walletCurrency))

const priceId = useId()
const priceInput = ref<number | ''>(props.initialValue ?? '')
const submitting = ref(false)

const valid = computed(() => priceInput.value !== '' && Number(priceInput.value) >= 0)

async function submit() {
  if (!valid.value) return
  submitting.value = true
  const amount = Number(priceInput.value)
  try {
    if (isStock.value) {
      await holdingsApi.updateStockHolding(props.walletId, props.holdingId, {
        currentPrice: amount,
      })
    } else if (props.kind === 'CRYPTO') {
      await holdingsApi.updateCryptoHolding(props.walletId, props.holdingId, {
        currentPrice: amount,
      })
    } else {
      await holdingsApi.updateFundHolding(props.walletId, props.holdingId, {
        currentValue: amount,
      })
    }
    toast.open({
      message: isFund.value ? 'Valor atual atualizado.' : 'Preço atualizado.',
      type: 'is-success',
    })
    emit('updated')
    emit('close')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AppModal
    :title="isFund ? 'Atualizar fundo' : 'Atualizar preço'"
    :subtitle="isFund ? 'Informe o valor atual do fundo.' : 'Informe o preço atual do ativo.'"
    :dismissible="!submitting"
    @close="emit('close')"
  >
    <b-field :label-for="priceId" class="mb-0">
      <template #label>
        <template v-if="isFund">Valor atual</template>
        <FieldLabel
          v-else
          text="Preço atual"
          position="is-right"
          tip="Com a atualização automática ligada, o preço digitado vale até a próxima sincronização."
        />
      </template>
      <NumberInput
        :id="priceId"
        v-model="priceInput"
        :compat-fallthrough="false"
        :mode="kind === 'CRYPTO' ? 'decimal' : 'cents'"
        :prefix="sym"
        placeholder="0,00"
      />
    </b-field>
    <template #footer>
      <b-button outlined type="is-danger" :disabled="submitting" @click="emit('close')"
        >Cancelar</b-button
      >
      <b-button
        type="is-success"
        icon-left="check"
        :disabled="!valid"
        :loading="submitting"
        @click="submit"
      >
        Salvar
      </b-button>
    </template>
  </AppModal>
</template>
