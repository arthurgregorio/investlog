<script setup lang="ts">
withDefaults(defineProps<{ text: string; tip: string; position?: string }>(), {
  position: 'is-top',
})
</script>

<template>
  <span class="is-inline-flex is-align-items-center is-gap-1">
    {{ text }}
    <span class="is-inline-flex" data-testid="field-label-tip" @click.prevent>
      <b-tooltip :label="tip" :position="position" multilined>
        <b-icon
          icon="information-outline"
          size="is-small"
          class="has-text-muted"
          :aria-label="tip"
        />
      </b-tooltip>
    </span>
  </span>
</template>
