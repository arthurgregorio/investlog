<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { useToast } from 'buefy'
import AppModal from '@/components/ui/AppModal.vue'
import NumberInput from '@/components/ui/NumberInput.vue'
import { holdingsApi } from '@/api/holdings'
import { fmt } from '@/composables/useFormat'
import type { WalletKind } from '@/types'

const fieldId = useId()

const props = defineProps<{
  holdingId: string
  walletId: string
  kind: WalletKind
  walletCurrency: string
  initialValue: number | null
  initialAdministrationFeeRate?: number | null
  initialPerformanceFeeRate?: number | null
}>()

const emit = defineEmits<{ updated: []; close: [] }>()

const toast = useToast()
const isFund = computed(() => props.kind === 'FUNDS')
const isStock = computed(() => props.kind === 'STOCKS')
const sym = computed(() => fmt.sym(props.walletCurrency))

const priceInput = ref<number | ''>(props.initialValue ?? '')
const administrationFeeRateInput = ref<number | ''>(props.initialAdministrationFeeRate ?? '')
const performanceFeeRateInput = ref<number | ''>(props.initialPerformanceFeeRate ?? '')
const submitting = ref(false)

const valid = computed(() => {
  if (!isFund.value) return priceInput.value !== '' && Number(priceInput.value) >= 0
  const filledFields = [
    priceInput.value,
    administrationFeeRateInput.value,
    performanceFeeRateInput.value,
  ].filter((field) => field !== '')
  return filledFields.length > 0 && filledFields.every((field) => Number(field) >= 0)
})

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
        ...(priceInput.value !== '' && { currentValue: amount }),
        ...(administrationFeeRateInput.value !== '' && {
          administrationFeeRate: Number(administrationFeeRateInput.value),
        }),
        ...(performanceFeeRateInput.value !== '' && {
          performanceFeeRate: Number(performanceFeeRateInput.value),
        }),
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
    :subtitle="
      isFund ? 'Informe o valor atual e as taxas do fundo.' : 'Informe o preço atual do ativo.'
    "
    @close="emit('close')"
  >
    <div class="fixed-grid has-2-cols">
      <div class="grid is-gap-2">
        <b-field
          :label-for="`${fieldId}-price-input`"
          :label="isFund ? 'Valor atual' : 'Preço atual'"
          class="cell is-col-span-2"
        >
          <NumberInput
            :id="`${fieldId}-price-input`"
            v-model="priceInput"
            :mode="kind === 'CRYPTO' ? 'decimal' : 'cents'"
            :prefix="sym"
            placeholder="0,00"
          />
        </b-field>
        <template v-if="isFund">
          <b-field
            :label-for="`${fieldId}-taxa-de-administracao`"
            label="Taxa de administração (% a.a.)"
            class="cell is-col-span-2-mobile"
          >
            <NumberInput
              :id="`${fieldId}-taxa-de-administracao`"
              v-model="administrationFeeRateInput"
              placeholder="0,00"
            />
          </b-field>
          <b-field
            :label-for="`${fieldId}-taxa-de-performance`"
            label="Taxa de performance (%)"
            class="cell is-col-span-2-mobile"
          >
            <NumberInput
              :id="`${fieldId}-taxa-de-performance`"
              v-model="performanceFeeRateInput"
              placeholder="0,00"
            />
          </b-field>
        </template>
      </div>
    </div>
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
