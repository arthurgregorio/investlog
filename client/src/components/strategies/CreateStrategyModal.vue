<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { useToast } from 'buefy'
import AppModal from '@/components/ui/AppModal.vue'
import { useStrategiesStore } from '@/stores/strategies'
import type { Strategy } from '@/types'

const fieldId = useId()

const emit = defineEmits<{ created: [Strategy]; close: [] }>()

const toast = useToast()
const strategiesStore = useStrategiesStore()

const name = ref('')
const submitting = ref(false)
const valid = computed(() => !!name.value.trim())

async function submit() {
  if (!valid.value || submitting.value) return
  submitting.value = true
  try {
    const created = await strategiesStore.create(name.value.trim())
    toast.open({ message: 'Estratégia criada.', type: 'is-success' })
    emit('created', created)
    emit('close')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AppModal
    title="Nova estratégia"
    subtitle="Dê um nome à estratégia. As classes e as metas vêm em seguida."
    submit-label="Criar estratégia"
    submit-icon="check"
    :submitting="submitting"
    :submit-disabled="!valid"
    @close="emit('close')"
    @submit="submit"
  >
    <b-field :label-for="`${fieldId}-nome`" label="Nome">
      <b-input
        :id="`${fieldId}-nome`"
        v-model="name"
        :compat-fallthrough="false"
        placeholder="ex.: Aposentadoria"
        maxlength="60"
        autofocus
        data-testid="new-strategy-name"
      />
    </b-field>
  </AppModal>
</template>
