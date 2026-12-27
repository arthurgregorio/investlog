<script setup lang="ts">
import { onMounted, useTemplateRef } from 'vue'

defineProps<{ resultCount: string }>()
const emit = defineEmits<{ close: [] }>()

const panel = useTemplateRef<HTMLElement>('panel')

function closeOnBackdrop(event: MouseEvent) {
  if ((event.target as HTMLElement).classList.contains('sidebar-background')) emit('close')
}

onMounted(() => panel.value?.querySelector<HTMLButtonElement>('[data-filters-close]')?.focus())
</script>

<template>
  <b-sidebar
    :model-value="true"
    right
    overlay
    fullheight
    mobile="fullwidth"
    :can-cancel="['escape']"
    class="filter-panel"
    @close="emit('close')"
    @click="closeOnBackdrop"
  >
    <div
      ref="panel"
      class="filter-panel-body is-flex is-flex-direction-column"
      role="dialog"
      aria-modal="true"
      aria-label="Filtros"
      data-testid="filter-panel"
    >
      <slot />
      <footer class="filter-panel-foot px-4 py-3">
        <b-button
          type="is-primary"
          expanded
          class="touch-target"
          data-testid="filter-panel-done"
          @click="emit('close')"
        >
          Ver {{ resultCount }}
        </b-button>
      </footer>
    </div>
  </b-sidebar>
</template>

<style scoped>
.filter-panel {
  --bulma-sidebar-overlay-background: hsl(
    var(--bulma-scheme-h) var(--bulma-scheme-s) var(--bulma-scheme-invert-l) / 30%
  );
}

.filter-panel :deep(.sidebar-content) {
  background: var(--surface);
  overflow-y: auto;
}

.filter-panel-body {
  min-height: 100%;
}

.filter-panel-body :deep(.filter-rail) {
  flex: 1 0 auto;
  max-width: none;
  border: 0;
  border-radius: 0;
  box-shadow: none;
  background: transparent;
}

.filter-panel-body :deep(.rail-option) {
  min-height: 44px;
}

.filter-panel-foot {
  position: sticky;
  bottom: 0;
  border-top: 1px solid var(--border);
  background: var(--surface);
}
</style>
