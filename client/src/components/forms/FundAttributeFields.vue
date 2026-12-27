<script setup lang="ts">
import { computed, onMounted, ref, useId, useTemplateRef } from 'vue'
import FieldLabel from '@/components/ui/FieldLabel.vue'
import { holdingsApi } from '@/api/holdings'
import { FGC_COVERAGE_OPTION_LABELS, LIQUIDITY_LABELS } from '@/utils/fundAttributes'
import type { FgcCoverage, FundLiquidity } from '@/types'

const issuer = defineModel<string>('issuer', { required: true })
const liquidity = defineModel<FundLiquidity | ''>('liquidity', { required: true })
const fgcCoverage = defineModel<FgcCoverage | ''>('fgcCoverage', { required: true })

const THIRD = 'cell is-col-span-2 is-col-span-6-mobile'

const fieldId = useId()
const issuerInput = useTemplateRef('issuerInput')
const knownIssuers = ref<string[]>([])

const suggestions = computed(() => {
  const typed = issuer.value.trim().toLocaleLowerCase('pt-BR')
  return knownIssuers.value.filter((known) => {
    const candidate = known.toLocaleLowerCase('pt-BR')
    return candidate !== typed && candidate.includes(typed)
  })
})

onMounted(async () => {
  // Buefy puts an autocomplete's id on a wrapper, out of reach of the label.
  const input = issuerInput.value?.$el.querySelector('input')
  if (input) input.id = `${fieldId}-emissor`
  knownIssuers.value = await holdingsApi.getIssuers().catch(() => [])
})
</script>

<template>
  <b-field :label-for="`${fieldId}-emissor`" :class="THIRD">
    <template #label>
      <FieldLabel
        text="Emissor (opcional)"
        tip="Use o nome do grupo financeiro: o limite do FGC vale para o conglomerado inteiro."
      />
    </template>
    <b-autocomplete
      ref="issuerInput"
      v-model="issuer"
      :data="suggestions"
      placeholder="ex.: Banco Aurora"
      maxlength="100"
      :has-counter="false"
      open-on-focus
      data-testid="issuer-input"
    />
  </b-field>
  <b-field :label-for="`${fieldId}-liquidez`" :class="THIRD">
    <template #label>
      <FieldLabel text="Liquidez (opcional)" tip="Diária permite resgatar a qualquer momento." />
    </template>
    <b-select
      :id="`${fieldId}-liquidez`"
      v-model="liquidity"
      :compat-fallthrough="false"
      expanded
      data-testid="liquidity-select"
    >
      <option value="">Não informada</option>
      <option v-for="(label, value) in LIQUIDITY_LABELS" :key="value" :value="value">
        {{ label }}
      </option>
    </b-select>
  </b-field>
  <b-field :label-for="`${fieldId}-cobertura-fgc`" :class="THIRD">
    <template #label>
      <FieldLabel
        text="Cobertura FGC"
        tip="O FGC cobre CDB, LCI e LCA, entre outros. Debêntures, CRI, CRA e letras financeiras ficam de fora."
      />
    </template>
    <b-select
      :id="`${fieldId}-cobertura-fgc`"
      v-model="fgcCoverage"
      :compat-fallthrough="false"
      expanded
      data-testid="fgc-coverage-select"
    >
      <option value="">Não informada</option>
      <option v-for="(label, value) in FGC_COVERAGE_OPTION_LABELS" :key="value" :value="value">
        {{ label }}
      </option>
    </b-select>
  </b-field>
</template>
