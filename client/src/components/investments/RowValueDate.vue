<script setup lang="ts">
import type { ValueDateNote } from '@/utils/valueDate'

defineProps<{ note: ValueDateNote }>()
</script>

<template>
  <div class="is-flex is-justify-content-flex-end">
    <b-tooltip :label="note.tooltip" position="is-left">
      <span
        class="is-size-7 is-flex is-align-items-center is-gap-0.5"
        :class="note.toneClass"
        data-testid="row-value-date"
      >
        <b-icon :icon="note.icon" size="is-small" />
        <span>{{ note.date }}</span>
      </span>
    </b-tooltip>
  </div>
</template>
