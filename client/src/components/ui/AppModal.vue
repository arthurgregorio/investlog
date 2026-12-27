<script setup lang="ts">
import type { MdiIconName } from '@/components/ui/mdiIcons'

const props = withDefaults(
  defineProps<{
    title: string
    subtitle?: string
    wide?: boolean
    extraWide?: boolean
    dismissible?: boolean
    submitLabel?: string
    submitIcon?: MdiIconName
    submitType?: 'is-success' | 'is-primary'
    submitting?: boolean
    submitDisabled?: boolean
  }>(),
  {
    subtitle: undefined,
    dismissible: true,
    submitLabel: undefined,
    submitIcon: undefined,
    submitType: 'is-success',
  },
)
const emit = defineEmits<{ close: []; submit: [] }>()

function submit() {
  if (props.submitting || props.submitDisabled) return
  emit('submit')
}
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
      <component
        :is="submitLabel ? 'form' : 'div'"
        class="modal-card-form"
        novalidate
        @submit.prevent="submit"
      >
        <section class="modal-card-body" data-testid="modal-body">
          <p v-if="subtitle" class="subtitle is-6 mb-4" data-testid="modal-subtitle">
            {{ subtitle }}
          </p>
          <slot />
        </section>
        <footer
          v-if="submitLabel || $slots.footer"
          class="modal-card-foot is-justify-content-flex-end"
          data-testid="modal-footer"
        >
          <slot name="footer">
            <b-button outlined type="is-danger" :disabled="submitting" @click="emit('close')">
              Cancelar
            </b-button>
            <b-button
              native-type="submit"
              :type="submitType"
              :icon-left="submitIcon"
              :disabled="submitDisabled"
              :loading="submitting"
              data-testid="modal-submit"
            >
              {{ submitLabel }}
            </b-button>
          </slot>
        </footer>
      </component>
    </div>
  </b-modal>
</template>

<style scoped>
.modal-card-form {
  display: contents;
}
</style>
