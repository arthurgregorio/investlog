<script setup lang="ts">
import Card from './Card.vue'
import CardBody from './CardBody.vue'

defineProps<{ label: string; value: string; valueClass?: string; valueTestId?: string }>()
</script>

<template>
  <Card data-testid="kpi-card" class="kpi-card">
    <CardBody>
      <div data-testid="kpi-label" class="kpi-label">{{ label }}</div>
      <div class="kpi-value" :class="valueClass" :data-testid="valueTestId">{{ value }}</div>
      <div data-testid="kpi-foot" class="kpi-foot">
        <slot name="foot" />
      </div>
    </CardBody>
  </Card>
</template>
