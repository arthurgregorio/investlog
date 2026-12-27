<script setup lang="ts">
import { computed, onMounted, ref, useId } from 'vue'
import { authApi } from '@/api/auth'
import AuthLayout from '@/components/auth/AuthLayout.vue'
import BackToLoginButton from '@/components/auth/BackToLoginButton.vue'
import { hasErrorCode } from '@/utils/apiErrors'

const fieldId = useId()

type ForgotPasswordState = 'loading' | 'form' | 'sent' | 'unavailable'

const state = ref<ForgotPasswordState>('loading')
const email = ref('')
const error = ref('')
const submitting = ref(false)

const title = computed(() => (state.value === 'sent' ? 'Confira seu e-mail' : 'Esqueci a senha'))

const subtitle = computed(() => {
  if (state.value === 'form')
    return 'Informe o e-mail da conta para receber um link de recuperação.'
  if (state.value === 'sent')
    return `Se ${email.value} estiver cadastrado, você vai receber um link para criar uma nova senha. Olhe também a caixa de spam.`
  if (state.value === 'unavailable')
    return 'O envio de e-mails não está ativo neste InvestLog. Peça a um administrador para redefinir sua senha.'
  return undefined
})

onMounted(async () => {
  try {
    const config = await authApi.fetchConfig()
    state.value = config.passwordRecoveryEnabled ? 'form' : 'unavailable'
  } catch {
    state.value = 'form'
  }
})

async function submit() {
  if (submitting.value) return
  error.value = ''
  submitting.value = true
  try {
    await authApi.forgotPassword(email.value)
    state.value = 'sent'
  } catch (caughtError) {
    if (hasErrorCode(caughtError, 'too_many_recovery_attempts')) {
      error.value =
        'Muitas tentativas seguidas. Por segurança, espere alguns minutos antes de tentar de novo.'
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AuthLayout :title="title" :subtitle="subtitle">
    <p v-if="error" data-testid="auth-error" class="auth-error">{{ error }}</p>

    <form v-if="state === 'form'" class="form-stack" @submit.prevent="submit">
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
      <b-button
        type="is-primary"
        expanded
        native-type="submit"
        :loading="submitting"
        class="auth-submit"
      >
        Enviar link
      </b-button>
      <BackToLoginButton />
    </form>
    <BackToLoginButton v-else expanded />
  </AuthLayout>
</template>
