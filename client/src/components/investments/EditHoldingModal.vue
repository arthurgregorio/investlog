<script setup lang="ts">
import { computed, onMounted, ref, useId, watch } from 'vue'
import { useToast } from 'buefy'
import AppModal from '@/components/ui/AppModal.vue'
import DateInput from '@/components/ui/DateInput.vue'
import FieldLabel from '@/components/ui/FieldLabel.vue'
import FundAttributeFields from '@/components/forms/FundAttributeFields.vue'
import NumberInput from '@/components/ui/NumberInput.vue'
import { holdingsApi, type HoldingDetailsPayload } from '@/api/holdings'
import { useStrategiesStore } from '@/stores/strategies'
import { useTypesListStore } from '@/stores/typesList'
import { problemDetailMessage } from '@/utils/apiErrors'
import { fromIsoDate, toIsoDate } from '@/utils/isoDate'
import { MATURITY_YEARS_RANGE } from '@/utils/maturity'
import type {
  FgcCoverage,
  FundHoldingDetail,
  FundLiquidity,
  HoldingDetail,
  WalletKind,
} from '@/types'

const props = defineProps<{
  walletId: string
  walletName: string
  kind: WalletKind
  detail: HoldingDetail
}>()

const emit = defineEmits<{ updated: []; close: [] }>()

const HALF = 'cell is-col-span-3 is-col-span-6-mobile'

const toast = useToast()
const typesListStore = useTypesListStore()
const strategiesStore = useStrategiesStore()

const tickerId = useId()
const nameId = useId()
const maturityId = useId()
const typeSelectId = useId()
const segmentSelectId = useId()
const administrationFeeRateId = useId()
const performanceFeeRateId = useId()
const strategySelectId = useId()
const classSelectId = useId()

const fund = props.kind === 'FUNDS' ? (props.detail as FundHoldingDetail) : null
const ticker = 'ticker' in props.detail ? props.detail.ticker : null

const name = ref(props.detail.name)
const typeId = ref(props.detail.typeId ?? '')
const segmentId = ref(props.detail.segmentId ?? '')
const maturityDate = ref(fund?.maturityDate ? fromIsoDate(fund.maturityDate) : null)
const administrationFeeRate = ref<number | ''>(fund?.administrationFeeRate ?? '')
const performanceFeeRate = ref<number | ''>(fund?.performanceFeeRate ?? '')
const issuer = ref(fund?.issuer ?? '')
const liquidity = ref<FundLiquidity | ''>(fund?.liquidity ?? '')
const fgcCoverage = ref<FgcCoverage | ''>(fund?.fgcCoverage ?? '')
const strategyId = ref('')
const strategyClassId = ref(props.detail.strategyClassId ?? '')
const submitting = ref(false)
const errorMessage = ref('')

const typeOptions = computed(() => typesListStore.typesForKind(props.kind))

const strategyClasses = computed(
  () => strategiesStore.strategyById(strategyId.value)?.classes ?? [],
)

const shownClassId = computed(
  () => props.detail.strategyClassId ?? strategiesStore.defaultStrategy?.classes[0]?.id ?? '',
)

const classChanged = computed(
  () => strategyClassId.value !== '' && strategyClassId.value !== shownClassId.value,
)

const storedDetails: HoldingDetailsPayload = {
  name: props.detail.name,
  typeId: props.detail.typeId,
  segmentId: props.detail.segmentId,
  strategyClassId: props.detail.strategyClassId ?? null,
  ...(fund && {
    maturityDate: fund.maturityDate,
    administrationFeeRate: fund.administrationFeeRate,
    performanceFeeRate: fund.performanceFeeRate,
    issuer: fund.issuer ?? null,
    liquidity: fund.liquidity ?? null,
    fgcCoverage: fund.fgcCoverage ?? null,
  }),
}

const editedDetails = computed<HoldingDetailsPayload>(() => ({
  name: name.value.trim(),
  typeId: typeId.value || null,
  segmentId: segmentId.value || null,
  strategyClassId: classChanged.value ? strategyClassId.value : storedDetails.strategyClassId,
  ...(fund && {
    maturityDate: maturityDate.value && toIsoDate(maturityDate.value),
    administrationFeeRate: rateOrNull(administrationFeeRate.value),
    performanceFeeRate: rateOrNull(performanceFeeRate.value),
    issuer: issuer.value.trim() || null,
    liquidity: liquidity.value || null,
    fgcCoverage: fgcCoverage.value || null,
  }),
}))

const changed = computed(() =>
  Object.entries(editedDetails.value).some(
    ([field, value]) => value !== storedDetails[field as keyof HoldingDetailsPayload],
  ),
)

const valid = computed(() => editedDetails.value.name !== '')

function rateOrNull(rate: number | ''): number | null {
  return rate === '' ? null : rate
}

function strategyOfClass(classId: string) {
  return strategiesStore.strategies.find((strategy) =>
    strategy.classes.some((strategyClass) => strategyClass.id === classId),
  )
}

watch(strategyId, () => {
  if (!strategyClasses.value.some((strategyClass) => strategyClass.id === strategyClassId.value)) {
    strategyClassId.value = strategyClasses.value[0]?.id ?? ''
  }
})

onMounted(async () => {
  typesListStore.load()
  await strategiesStore.load()
  strategyId.value =
    strategyOfClass(strategyClassId.value)?.id ?? strategiesStore.defaultStrategy?.id ?? ''
})

async function submit() {
  submitting.value = true
  errorMessage.value = ''
  try {
    await holdingsApi.updateHoldingDetails(
      props.kind,
      props.walletId,
      props.detail.id,
      editedDetails.value,
    )
    emit('updated')
    toast.open({ message: 'Investimento atualizado.', type: 'is-success' })
    emit('close')
  } catch (error) {
    errorMessage.value = problemDetailMessage(error) ?? 'Não foi possível salvar o investimento.'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AppModal
    title="Editar investimento"
    :subtitle="`Dados cadastrais de ${ticker ?? detail.name} · ${walletName}.`"
    :dismissible="!submitting"
    @close="emit('close')"
  >
    <b-message v-if="errorMessage" type="is-danger" :closable="false" role="alert">
      {{ errorMessage }}
    </b-message>

    <div class="fixed-grid has-6-cols mb-0">
      <div class="grid is-gap-2">
        <b-field v-if="ticker !== null" label="Ticker" :label-for="tickerId" :class="HALF">
          <b-input :id="tickerId" :compat-fallthrough="false" :model-value="ticker" disabled />
        </b-field>

        <b-field :label-for="nameId" :class="HALF">
          <template #label>
            <FieldLabel
              v-if="fund"
              text="Nome"
              position="is-right"
              tip="Fundos com o mesmo nome, tipo, vencimento e emissor contam como um só ativo no relatório e ao mover entre carteiras."
            />
            <template v-else>Nome</template>
          </template>
          <b-input
            :id="nameId"
            v-model="name"
            :compat-fallthrough="false"
            maxlength="100"
            :has-counter="false"
            data-testid="edit-holding-name"
          />
        </b-field>

        <b-field v-if="fund" :label-for="maturityId" :class="HALF" grouped>
          <template #label>
            <FieldLabel
              text="Vencimento (opcional)"
              position="is-bottom"
              tip="Sem vencimento, o fundo não mostra data nem entra no lembrete por e-mail."
            />
          </template>
          <div class="control is-expanded">
            <DateInput
              v-model="maturityDate"
              :input-id="maturityId"
              :years-range="MATURITY_YEARS_RANGE"
              data-testid="edit-holding-maturity"
            />
          </div>
          <div class="control">
            <b-button
              icon-left="calendar-remove-outline"
              aria-label="Remover data"
              :disabled="!maturityDate"
              data-testid="edit-holding-maturity-remove"
              @click="maturityDate = null"
            />
          </div>
        </b-field>

        <b-field label="Tipo" :label-for="typeSelectId" :class="HALF">
          <b-select
            :id="typeSelectId"
            v-model="typeId"
            :compat-fallthrough="false"
            expanded
            data-testid="edit-holding-type"
          >
            <option v-if="!detail.typeId" value="">Sem tipo</option>
            <option v-for="type in typeOptions" :key="type.id" :value="type.id">
              {{ type.name }}
            </option>
          </b-select>
        </b-field>
        <b-field label="Segmento" :label-for="segmentSelectId" :class="HALF">
          <b-select
            :id="segmentSelectId"
            v-model="segmentId"
            :compat-fallthrough="false"
            expanded
            data-testid="edit-holding-segment"
          >
            <option value="">Sem segmento</option>
            <option
              v-for="segment in typesListStore.segments"
              :key="segment.id"
              :value="segment.id"
            >
              {{ segment.name }}
            </option>
          </b-select>
        </b-field>

        <template v-if="fund">
          <b-field
            label="Taxa de administração (% a.a.)"
            :label-for="administrationFeeRateId"
            :class="HALF"
          >
            <NumberInput
              :id="administrationFeeRateId"
              v-model="administrationFeeRate"
              placeholder="0,00"
              data-testid="edit-holding-administration-fee"
            />
          </b-field>
          <b-field label="Taxa de performance (%)" :label-for="performanceFeeRateId" :class="HALF">
            <NumberInput
              :id="performanceFeeRateId"
              v-model="performanceFeeRate"
              placeholder="0,00"
              data-testid="edit-holding-performance-fee"
            />
          </b-field>
          <FundAttributeFields
            v-model:issuer="issuer"
            v-model:liquidity="liquidity"
            v-model:fgc-coverage="fgcCoverage"
          />
        </template>

        <b-field label="Estratégia" :label-for="strategySelectId" :class="HALF">
          <b-select
            :id="strategySelectId"
            v-model="strategyId"
            :compat-fallthrough="false"
            expanded
            data-testid="edit-holding-strategy"
          >
            <option
              v-for="strategy in strategiesStore.strategies"
              :key="strategy.id"
              :value="strategy.id"
            >
              {{ strategy.name }}
            </option>
          </b-select>
        </b-field>
        <b-field label="Classe" :label-for="classSelectId" :class="HALF">
          <b-select
            :id="classSelectId"
            v-model="strategyClassId"
            :compat-fallthrough="false"
            expanded
            data-testid="edit-holding-class"
          >
            <option
              v-for="strategyClass in strategyClasses"
              :key="strategyClass.id"
              :value="strategyClass.id"
            >
              {{ strategyClass.name }}
            </option>
          </b-select>
        </b-field>
      </div>
    </div>

    <template #footer>
      <b-button outlined type="is-danger" :disabled="submitting" @click="emit('close')">
        Cancelar
      </b-button>
      <b-button
        type="is-success"
        icon-left="check"
        :loading="submitting"
        :disabled="!valid || !changed"
        data-testid="edit-holding-submit"
        @click="submit"
      >
        Salvar
      </b-button>
    </template>
  </AppModal>
</template>
