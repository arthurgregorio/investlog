<script setup lang="ts">
import EmptyState from '@/components/ui/EmptyState.vue'

const emit = defineEmits<{ retry: [] }>()
</script>

<template>
  <EmptyState
    icon="alert-circle-outline"
    title="Não foi possível carregar"
    text="Verifique sua conexão e tente de novo."
    data-testid="load-error"
  >
    <template #action>
      <b-button type="is-primary" icon-left="refresh" class="mt-4" @click="emit('retry')">
        Tentar novamente
      </b-button>
    </template>
  </EmptyState>
</template>
