<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { useToast } from 'buefy'
import AppModal from '@/components/ui/AppModal.vue'
import FieldLabel from '@/components/ui/FieldLabel.vue'
import { walletsApi } from '@/api/wallets'
import { invalidatePortfolio } from '@/stores/invalidatePortfolio'
import { useWalletsStore } from '@/stores/wallets'
import { useRatesStore } from '@/stores/rates'
import type { WalletKind } from '@/types'
import { BASE_CURRENCY } from '@/utils/baseCurrency'
import type { MdiIconName } from '@/components/ui/mdiIcons'

const fieldId = useId()

const props = defineProps<{ initialType?: WalletKind }>()
const emit = defineEmits<{ close: []; created: [id: string, kind: WalletKind] }>()

const toast = useToast()
const walletsStore = useWalletsStore()
const ratesStore = useRatesStore()

const name = ref('')
const kind = ref<WalletKind>(props.initialType ?? 'STOCKS')
const currency = ref<string>(BASE_CURRENCY)
const submitting = ref(false)
const valid = computed(() => name.value.trim().length > 0)

const KIND_OPTS: { value: WalletKind; label: string; icon: MdiIconName }[] = [
  { value: 'STOCKS', label: 'Ações', icon: 'trending-up' },
  { value: 'CRYPTO', label: 'Cripto', icon: 'bitcoin' },
  { value: 'FUNDS', label: 'Fundos', icon: 'office-building-outline' },
]

const currencyOptions = computed(() =>
  ratesStore.currencyCodes.length > 0 ? ratesStore.currencyCodes : ['BRL', 'USD', 'EUR'],
)

async function submit() {
  if (!valid.value || submitting.value) return
  submitting.value = true
  try {
    const wallet = await walletsApi.create({
      name: name.value.trim(),
      kind: kind.value,
      currency: currency.value,
    })
    invalidatePortfolio()
    await walletsStore.load()
    emit('created', wallet.id, kind.value)
    emit('close')
    toast.open({ message: 'Carteira criada!', type: 'is-success' })
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AppModal
    title="Nova carteira"
    subtitle="Agrupe seus investimentos por objetivo e moeda."
    @close="emit('close')"
  >
    <div class="fixed-grid has-2-cols">
      <div class="grid is-gap-2">
        <b-field
          :label-for="`${fieldId}-nome-da-carteira`"
          label="Nome da carteira"
          class="cell is-col-span-2-mobile"
        >
          <b-input
            :id="`${fieldId}-nome-da-carteira`"
            v-model="name"
            :compat-fallthrough="false"
            placeholder="ex.: Carteira de Dividendos"
            autofocus
          />
        </b-field>
        <b-field :label-for="`${fieldId}-moeda`" class="cell is-col-span-2-mobile">
          <template #label>
            <FieldLabel text="Moeda" tip="Convertida para a moeda base na visão consolidada." />
          </template>
          <b-select
            :id="`${fieldId}-moeda`"
            v-model="currency"
            :compat-fallthrough="false"
            expanded
          >
            <option v-for="code in currencyOptions" :key="code" :value="code">{{ code }}</option>
          </b-select>
        </b-field>
        <b-field class="cell is-col-span-2">
          <template #label>
            <FieldLabel text="Tipo" tip="Define quais investimentos a carteira aceita." />
          </template>
          <b-field grouped role="radiogroup" aria-label="Tipo de carteira">
            <b-radio-button
              v-for="opt in KIND_OPTS"
              :key="opt.value"
              v-model="kind"
              :native-value="opt.value"
              type="is-primary"
            >
              <b-icon :icon="opt.icon" size="is-small" />
              <span>{{ opt.label }}</span>
            </b-radio-button>
          </b-field>
        </b-field>
      </div>
    </div>
    <template #footer>
      <b-button outlined type="is-danger" :disabled="submitting" @click="emit('close')"
        >Cancelar</b-button
      >
      <b-button type="is-success" :disabled="!valid" :loading="submitting" @click="submit">
        Criar carteira
      </b-button>
    </template>
  </AppModal>
</template>
