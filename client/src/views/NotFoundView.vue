<script setup lang="ts">
import { useRouter } from 'vue-router'
import Card from '@/components/ui/Card.vue'
import EmptyState from '@/components/ui/EmptyState.vue'

const router = useRouter()
</script>

<template>
  <div class="page">
    <Card class="mb-0">
      <EmptyState icon="map-marker-question-outline" title="Página não encontrada">
        <template #action>
          <b-button type="is-primary" class="mt-4" @click="router.push({ name: 'overview' })">
            Visão geral
          </b-button>
        </template>
      </EmptyState>
    </Card>
  </div>
</template>
