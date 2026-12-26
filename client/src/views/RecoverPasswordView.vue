<script setup lang="ts">
import { computed, ref, watch, useId } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { authApi } from '@/api/auth'
import AuthLayout from '@/components/auth/AuthLayout.vue'
import BackToLoginButton from '@/components/auth/BackToLoginButton.vue'
import PasswordRequirementHint from '@/components/forms/PasswordRequirementHint.vue'
import { useAuthStore } from '@/stores/auth'
import { fieldValidationMessage, hasErrorCode } from '@/utils/apiErrors'
import { meetsPasswordRequirements } from '@/utils/passwordRules'

const fieldId = useId()

const RECOVERY_HASH = /^#token=([^&]+)&email=(.+)$/

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

const token = ref('')
const email = ref('')
const linkInvalid = ref(false)
const newPassword = ref('')
const confirmPassword = ref('')
const newPasswordError = ref('')
const submitting = ref(false)

const passwordsMatch = computed(
  () => confirmPassword.value.length === 0 || newPassword.value === confirmPassword.value,
)

const valid = computed(
  () => meetsPasswordRequirements(newPassword.value) && newPassword.value === confirmPassword.value,
)

watch(newPassword, () => {
  newPasswordError.value = ''
})

watch(
  () => route.hash,
  (hash) => {
    if (route.name === 'recover-password') readLink(hash)
  },
)

readLink(route.hash)

function readLink(hash: string) {
  const [, linkToken = '', linkEmail = ''] = RECOVERY_HASH.exec(hash) ?? []
  token.value = linkToken
  email.value = linkEmail
  linkInvalid.value = !linkToken
  newPassword.value = ''
  confirmPassword.value = ''
}

async function goToLogin() {
  if (auth.session) {
    await auth.expireSession('password-recovered')
    return
  }
  await router.replace({ name: 'login', query: { reason: 'password-recovered' } })
}

async function submit() {
  if (!valid.value || submitting.value) return
  newPasswordError.value = ''
  submitting.value = true
  try {
    await authApi.recoverPassword(token.value, email.value, newPassword.value)
    await goToLogin()
  } catch (caughtError) {
    linkInvalid.value = hasErrorCode(caughtError, 'invalid_token')
    newPasswordError.value = fieldValidationMessage(caughtError) ?? ''
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AuthLayout
    v-if="linkInvalid"
    title="Link inválido ou expirado"
    subtitle="O link de recuperação vale por 3 horas e só pode ser usado uma vez. Peça outro para criar sua nova senha."
  >
    <div class="form-stack">
      <b-button
        tag="router-link"
        :to="{ name: 'forgot-password' }"
        type="is-primary"
        expanded
        class="auth-submit"
        data-testid="request-new-link"
      >
        Pedir novo link
      </b-button>
      <BackToLoginButton />
    </div>
  </AuthLayout>

  <AuthLayout v-else title="Criar nova senha" :subtitle="`Para a conta ${email}.`">
    <form class="form-stack" @submit.prevent="submit">
      <div class="field-with-hint">
        <b-field
          :label-for="`${fieldId}-nova-senha`"
          label="Nova senha"
          :type="newPasswordError ? 'is-danger' : undefined"
          :message="newPasswordError || undefined"
        >
          <b-input
            :id="`${fieldId}-nova-senha`"
            v-model="newPassword"
            :compat-fallthrough="false"
            type="password"
            placeholder="••••••••"
            password-reveal
            required
          />
        </b-field>
        <PasswordRequirementHint :password="newPassword" />
      </div>
      <b-field
        :label-for="`${fieldId}-confirmar-nova-senha`"
        label="Confirmar nova senha"
        :type="passwordsMatch ? undefined : 'is-danger'"
        :message="passwordsMatch ? undefined : 'As senhas não coincidem.'"
      >
        <b-input
          :id="`${fieldId}-confirmar-nova-senha`"
          v-model="confirmPassword"
          :compat-fallthrough="false"
          type="password"
          placeholder="••••••••"
          password-reveal
          required
        />
      </b-field>
      <b-button
        type="is-primary"
        expanded
        native-type="submit"
        :loading="submitting"
        :disabled="!valid"
        class="auth-submit"
      >
        Salvar nova senha
      </b-button>
    </form>
  </AuthLayout>
</template>
