<script setup lang="ts">
import { onMounted } from 'vue'
import AppModal from '@/components/ui/AppModal.vue'
import AddInvestmentForm from '@/components/forms/AddInvestmentForm.vue'
import { useAddInvestmentForm } from '@/composables/useAddInvestmentForm'
import { useWalletsStore } from '@/stores/wallets'
import { useTypesListStore } from '@/stores/typesList'
import { useStrategiesStore } from '@/stores/strategies'
import { invalidatePortfolio } from '@/stores/invalidatePortfolio'
import type { WalletKind } from '@/types'

const props = defineProps<{ initialKind?: WalletKind; initialWalletId?: string }>()
const emit = defineEmits<{ close: []; 'create-wallet': [WalletKind] }>()

const walletsStore = useWalletsStore()
const typesListStore = useTypesListStore()
const strategiesStore = useStrategiesStore()

onMounted(() => {
  Promise.all([walletsStore.load(), typesListStore.load(), strategiesStore.load()])
})

const { form, submit } = useAddInvestmentForm(
  props.initialKind ?? 'STOCKS',
  props.initialWalletId,
  () => {
    invalidatePortfolio()
    emit('close')
  },
)
</script>

<template>
  <AppModal
    title="Adicionar investimento"
    subtitle="Registre uma aquisição no seu logbook."
    extra-wide
    submit-label="Adicionar"
    submit-icon="check"
    :submitting="form.submitting"
    :submit-disabled="!form.valid"
    @close="emit('close')"
    @submit="submit"
  >
    <AddInvestmentForm :form="form" @create-wallet="(kind) => emit('create-wallet', kind)" />
  </AppModal>
</template>
