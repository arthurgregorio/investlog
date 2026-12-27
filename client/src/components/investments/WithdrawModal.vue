<script setup lang="ts">
import { computed, ref, watch, useId } from 'vue'
import { useToast } from 'buefy'
import AppModal from '@/components/ui/AppModal.vue'
import NumberInput from '@/components/ui/NumberInput.vue'
import DateInput from '@/components/ui/DateInput.vue'
import { resultsApi } from '@/api/results'
import { fmt } from '@/composables/useFormat'
import { failureMessage } from '@/utils/apiErrors'
import { toIsoDate } from '@/utils/isoDate'
import type { WalletKind } from '@/types'

const fieldId = useId()

const props = defineProps<{
  holdingId: string
  walletId: string
  kind: WalletKind
  walletCurrency: string
  remainingQuantity: number | null
  currentValue: number | null
  currentPrice: number | null
}>()

const emit = defineEmits<{ withdrawn: [completed: boolean]; close: [] }>()

const toast = useToast()
const isFund = computed(() => props.kind === 'FUNDS')
const symbol = computed(() => fmt.sym(props.walletCurrency))

const date = ref<Date | null>(new Date())
const quantity = ref<number | ''>('')
const unitPrice = ref<number | ''>(props.currentPrice ?? '')
const amount = ref<number | ''>('')
const fees = ref<number | ''>('')
const taxes = ref<number | ''>('')
const wholePosition = ref(false)
const submitting = ref(false)
const error = ref('')

const availableAmount = computed(() =>
  isFund.value ? props.currentValue : props.remainingQuantity,
)

watch(wholePosition, (checked) => {
  const available = availableAmount.value
  if (!checked || available == null) return
  if (isFund.value) amount.value = available
  else quantity.value = available
})

const grossAmount = computed(() =>
  isFund.value
    ? Number(amount.value || 0)
    : Number(quantity.value || 0) * Number(unitPrice.value || 0),
)

const valid = computed(() =>
  isFund.value
    ? Number(amount.value) > 0 && !!date.value
    : Number(quantity.value) > 0 && Number(unitPrice.value) > 0 && !!date.value,
)

const exitsWholePosition = computed(() =>
  isFund.value
    ? props.currentValue != null && Number(amount.value) === props.currentValue
    : props.remainingQuantity != null && Number(quantity.value) === props.remainingQuantity,
)

async function submit() {
  if (!valid.value || !date.value) return
  error.value = ''
  submitting.value = true
  const resultDate = toIsoDate(date.value)
  const feesValue = Number(fees.value || 0)
  const taxesValue = Number(taxes.value || 0)
  try {
    if (isFund.value) {
      await resultsApi.withdrawFromFundHolding(props.walletId, props.holdingId, {
        resultDate,
        amount: Number(amount.value),
        fees: feesValue,
        taxes: taxesValue,
      })
    } else {
      const payload = {
        resultDate,
        quantity: Number(quantity.value),
        unitPrice: Number(unitPrice.value),
        fees: feesValue,
        taxes: taxesValue,
      }
      if (props.kind === 'STOCKS') {
        await resultsApi.withdrawFromStockHolding(props.walletId, props.holdingId, payload)
      } else {
        await resultsApi.withdrawFromCryptoHolding(props.walletId, props.holdingId, payload)
      }
    }
    toast.open({ message: 'Resgate registrado!', type: 'is-success' })
    emit('withdrawn', exitsWholePosition.value)
    emit('close')
  } catch (caughtError) {
    error.value = failureMessage(caughtError) ?? 'Não foi possível registrar o resgate.'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AppModal
    :dismissible="!submitting"
    :title="isFund ? 'Resgatar' : 'Vender / resgatar'"
    :subtitle="
      isFund
        ? 'Registre um resgate deste fundo.'
        : 'Registre a saída de parte ou de toda a posição.'
    "
    @close="emit('close')"
  >
    <b-message v-if="error" type="is-danger" size="is-small" data-testid="withdraw-error">
      {{ error }}
    </b-message>

    <div class="fixed-grid has-2-cols">
      <div class="grid is-gap-2">
        <b-field :label-for="`${fieldId}-data`" label="Data" class="cell is-col-span-2-mobile">
          <DateInput v-model="date" :input-id="`${fieldId}-data`" />
        </b-field>

        <b-field
          v-if="isFund"
          :label-for="`${fieldId}-valor-resgatado`"
          label="Valor resgatado"
          class="cell is-col-span-2-mobile"
          grouped
        >
          <div class="control is-expanded">
            <NumberInput
              :id="`${fieldId}-valor-resgatado`"
              v-model="amount"
              :prefix="symbol"
              placeholder="0,00"
              :disabled="wholePosition"
              data-testid="withdraw-amount"
            />
          </div>
          <div class="control is-flex is-align-items-center">
            <b-checkbox
              v-model="wholePosition"
              :disabled="availableAmount == null"
              data-testid="withdraw-whole-position"
              >Tudo</b-checkbox
            >
          </div>
        </b-field>
        <template v-else>
          <b-field
            :label-for="`${fieldId}-quantidade`"
            label="Quantidade"
            class="cell is-col-span-2-mobile"
            grouped
          >
            <div class="control is-expanded">
              <NumberInput
                :id="`${fieldId}-quantidade`"
                v-model="quantity"
                mode="decimal"
                placeholder="0"
                :disabled="wholePosition"
                data-testid="withdraw-quantity"
              />
            </div>
            <div class="control is-flex is-align-items-center">
              <b-checkbox
                v-model="wholePosition"
                :disabled="availableAmount == null"
                data-testid="withdraw-whole-position"
                >Tudo</b-checkbox
              >
            </div>
          </b-field>
          <b-field
            :label-for="`${fieldId}-preco-unitario`"
            label="Preço unitário"
            class="cell is-col-span-2-mobile"
          >
            <NumberInput
              :id="`${fieldId}-preco-unitario`"
              v-model="unitPrice"
              :mode="kind === 'CRYPTO' ? 'decimal' : 'cents'"
              :prefix="symbol"
              placeholder="0,00"
            />
          </b-field>
          <b-field
            :label-for="`${fieldId}-valor-bruto`"
            label="Valor bruto"
            class="cell is-col-span-2-mobile"
          >
            <b-input
              :id="`${fieldId}-valor-bruto`"
              :compat-fallthrough="false"
              :model-value="fmt.money(grossAmount, walletCurrency)"
              disabled
              data-testid="withdraw-gross"
            />
          </b-field>
        </template>

        <b-field
          :label-for="`${fieldId}-taxas`"
          label="Taxas (opcional)"
          class="cell is-col-span-2-mobile"
        >
          <NumberInput
            :id="`${fieldId}-taxas`"
            v-model="fees"
            :prefix="symbol"
            placeholder="0,00"
          />
        </b-field>
        <b-field
          :label-for="`${fieldId}-impostos`"
          label="Impostos (opcional)"
          class="cell is-col-span-2-mobile"
        >
          <NumberInput
            :id="`${fieldId}-impostos`"
            v-model="taxes"
            :prefix="symbol"
            placeholder="0,00"
          />
        </b-field>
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
        Resgatar
      </b-button>
    </template>
  </AppModal>
</template>
