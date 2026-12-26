<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import PasswordRequirementHint from '@/components/forms/PasswordRequirementHint.vue'
import { meetsPasswordRequirements } from '@/utils/passwordRules'

const fieldId = useId()

defineProps<{
  submitting: boolean
}>()

const emit = defineEmits<{
  submit: [name: string]
  toggleRegister: []
}>()

const email = defineModel<string>('email', { required: true })
const password = defineModel<string>('password', { required: true })

const name = ref('')

const registrationValid = computed(
  () =>
    name.value.trim().length > 0 &&
    email.value.trim().length > 0 &&
    meetsPasswordRequirements(password.value),
)
</script>

<template>
  <form class="form-stack" @submit.prevent="emit('submit', name)">
    <b-field :label-for="`${fieldId}-nome`" label="Nome">
      <b-input
        :id="`${fieldId}-nome`"
        v-model="name"
        :compat-fallthrough="false"
        type="text"
        placeholder="Seu nome"
        required
      />
    </b-field>
    <b-field :label-for="`${fieldId}-e-mail`" label="E-mail">
      <b-input
        :id="`${fieldId}-e-mail`"
        v-model="email"
        :compat-fallthrough="false"
        type="email"
        placeholder="voce@email.com"
        required
      />
    </b-field>
    <div class="field-with-hint">
      <b-field :label-for="`${fieldId}-senha`" label="Senha">
        <b-input
          :id="`${fieldId}-senha`"
          v-model="password"
          :compat-fallthrough="false"
          type="password"
          placeholder="••••••••"
          required
        />
      </b-field>
      <PasswordRequirementHint :password="password" />
    </div>
    <b-button
      type="is-primary"
      expanded
      native-type="submit"
      :loading="submitting"
      :disabled="!registrationValid"
      class="auth-submit"
    >
      Criar conta
    </b-button>
    <b-button
      type="is-ghost"
      size="is-small"
      class="has-text-primary has-text-weight-semibold"
      data-testid="toggle-register"
      @click="emit('toggleRegister')"
    >
      Já tem uma conta? Entrar
    </b-button>
  </form>
</template>
