<script setup lang="ts">
import { computed, useId } from 'vue'
import PasswordRequirementHint from '@/components/forms/PasswordRequirementHint.vue'

defineProps<{ error?: string; autofocus?: boolean; placeholder?: string; required?: boolean }>()

const password = defineModel<string>('password', { required: true })
const confirmation = defineModel<string>('confirmation', { required: true })

const fieldId = useId()

const passwordsMatch = computed(
  () => confirmation.value.length === 0 || password.value === confirmation.value,
)
</script>

<template>
  <div class="field-with-hint">
    <b-field
      :label-for="`${fieldId}-nova-senha`"
      label="Nova senha"
      :type="error ? 'is-danger' : undefined"
      :message="error || undefined"
    >
      <b-input
        :id="`${fieldId}-nova-senha`"
        v-model="password"
        :compat-fallthrough="false"
        type="password"
        password-reveal
        :placeholder="placeholder"
        :autofocus="autofocus || undefined"
        :required="required || undefined"
      />
    </b-field>
    <PasswordRequirementHint :password="password" />
  </div>
  <b-field
    :label-for="`${fieldId}-confirmar-nova-senha`"
    label="Confirmar nova senha"
    :type="passwordsMatch ? undefined : 'is-danger'"
    :message="passwordsMatch ? undefined : 'As senhas não coincidem.'"
  >
    <b-input
      :id="`${fieldId}-confirmar-nova-senha`"
      v-model="confirmation"
      :compat-fallthrough="false"
      type="password"
      password-reveal
      :placeholder="placeholder"
      :required="required || undefined"
    />
  </b-field>
</template>
