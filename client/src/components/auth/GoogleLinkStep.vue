<script setup lang="ts">
import { ref, useId } from 'vue'

const fieldId = useId()

defineProps<{
  submitting: boolean
}>()

const emit = defineEmits<{
  submit: [linkPassword: string]
}>()

const linkPassword = ref('')
</script>

<template>
  <form class="form-stack" @submit.prevent="emit('submit', linkPassword)">
    <b-field :label-for="`${fieldId}-senha`" label="Senha">
      <b-input
        :id="`${fieldId}-senha`"
        v-model="linkPassword"
        :compat-fallthrough="false"
        type="password"
        placeholder="••••••••"
        required
      />
    </b-field>
    <b-button
      type="is-primary"
      expanded
      native-type="submit"
      :loading="submitting"
      class="auth-submit"
    >
      Vincular conta
    </b-button>
  </form>
</template>
