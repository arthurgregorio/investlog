<script setup lang="ts">
withDefaults(
  defineProps<{
    title: string
    subtitle?: string
    wide?: boolean
    extraWide?: boolean
    dismissible?: boolean
  }>(),
  {
    subtitle: undefined,
    dismissible: true,
  },
)
const emit = defineEmits<{ close: [] }>()
</script>

<template>
  <b-modal
    :model-value="true"
    has-modal-card
    trap-focus
    :can-cancel="dismissible ? ['escape', 'outside'] : false"
    @close="emit('close')"
  >
    <div
      data-testid="modal-card"
      class="modal-card"
      :class="{ 'is-wide': wide, 'is-extra-wide': extraWide }"
    >
      <header class="modal-card-head">
        <p data-testid="modal-title" class="modal-card-title">{{ title }}</p>
        <b-button
          icon-left="close"
          aria-label="Fechar"
          :disabled="!dismissible"
          @click="emit('close')"
        />
      </header>
      <section data-testid="modal-body" class="modal-card-body">
        <p v-if="subtitle" data-testid="modal-subtitle" class="subtitle is-6 mb-4">
          {{ subtitle }}
        </p>
        <slot />
      </section>
      <footer
        v-if="$slots.footer"
        data-testid="modal-footer"
        class="modal-card-foot is-justify-content-flex-end"
      >
        <slot name="footer" />
      </footer>
    </div>
  </b-modal>
</template>
