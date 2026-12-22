<script setup lang="ts">
import { computed, ref } from 'vue'
import { useToast } from 'buefy'
import AppModal from '@/components/ui/AppModal.vue'
import DateInput from '@/components/ui/DateInput.vue'
import { holdingsApi } from '@/api/holdings'
import { fromIsoDate, toIsoDate } from '@/utils/isoDate'
import { MATURITY_YEARS_RANGE } from '@/utils/maturity'

const props = defineProps<{
  holdingId: string
  walletId: string
  holdingName: string
  walletName: string
  initialMaturityDate: string | null
}>()

const emit = defineEmits<{ updated: []; close: [] }>()

const toast = useToast()

const maturityDate = ref(props.initialMaturityDate ? fromIsoDate(props.initialMaturityDate) : null)
const submitting = ref(false)

const isoMaturityDate = computed(() => maturityDate.value && toIsoDate(maturityDate.value))
const changed = computed(() => isoMaturityDate.value !== props.initialMaturityDate)

async function submit() {
  submitting.value = true
  try {
    await holdingsApi.updateFundMaturityDate(props.walletId, props.holdingId, isoMaturityDate.value)
    emit('updated')
    toast.open({ message: 'Vencimento atualizado.', type: 'is-success' })
    emit('close')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AppModal
    title="Editar vencimento"
    :subtitle="`Data em que o dinheiro de ${holdingName} · ${walletName} precisa ser resgatado.`"
    @close="emit('close')"
  >
    <b-field label="Vencimento (opcional)" class="mb-0" grouped>
      <div class="control is-expanded">
        <DateInput
          v-model="maturityDate"
          :years-range="MATURITY_YEARS_RANGE"
          data-testid="edit-maturity-date"
        />
      </div>
      <div class="control">
        <b-button
          icon-left="calendar-remove-outline"
          :disabled="!maturityDate"
          data-testid="edit-maturity-remove"
          @click="maturityDate = null"
        >
          Remover data
        </b-button>
      </div>
    </b-field>
    <p v-if="!maturityDate" class="help">
      Sem vencimento, o fundo não mostra data nem entra no lembrete por e-mail.
    </p>

    <template #footer>
      <b-button outlined type="is-danger" :disabled="submitting" @click="emit('close')">
        Cancelar
      </b-button>
      <b-button
        type="is-success"
        icon-left="check"
        :loading="submitting"
        :disabled="!changed"
        data-testid="edit-maturity-submit"
        @click="submit"
      >
        Salvar
      </b-button>
    </template>
  </AppModal>
</template>
