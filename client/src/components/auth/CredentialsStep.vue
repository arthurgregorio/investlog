<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, useId } from 'vue'
import GoogleMark from '@/components/icons/GoogleMark.vue'

const fieldId = useId()

defineProps<{
  submitting: boolean
  googleAuthEnabled: boolean
  passwordRecoveryEnabled: boolean
}>()

const emit = defineEmits<{
  submit: []
  toggleRegister: []
}>()

const email = defineModel<string>('email', { required: true })
const password = defineModel<string>('password', { required: true })

const redirectingToGoogle = ref(false)

function resetAfterBackForwardRestore(event: PageTransitionEvent) {
  if (event.persisted) {
    redirectingToGoogle.value = false
  }
}

onMounted(() => window.addEventListener('pageshow', resetAfterBackForwardRestore))
onBeforeUnmount(() => window.removeEventListener('pageshow', resetAfterBackForwardRestore))
</script>

<template>
  <form class="form-stack" @submit.prevent="emit('submit')">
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
    <b-field :label-for="`${fieldId}-password`">
      <template #label>
        <span class="is-flex is-justify-content-space-between is-align-items-baseline">
          Senha
          <RouterLink
            v-if="passwordRecoveryEnabled"
            :to="{ name: 'forgot-password' }"
            class="is-size-7 has-text-primary has-text-weight-semibold"
            data-testid="forgot-password"
          >
            Esqueci a senha
          </RouterLink>
        </span>
      </template>
      <b-input
        :id="`${fieldId}-password`"
        v-model="password"
        :compat-fallthrough="false"
        type="password"
        placeholder="••••••••"
        aria-label="Senha"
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
      Entrar
    </b-button>
    <b-button
      type="is-ghost"
      size="is-small"
      class="has-text-primary has-text-weight-semibold"
      data-testid="toggle-register"
      @click="emit('toggleRegister')"
    >
      Não tem uma conta? Criar conta
    </b-button>
    <div v-if="googleAuthEnabled" data-testid="auth-divider" class="auth-divider">ou</div>
    <b-button
      v-if="googleAuthEnabled"
      tag="a"
      href="/private/oauth2/authorization/google"
      expanded
      class="auth-submit google-signin"
      data-testid="google-login"
      @click="redirectingToGoogle = true"
    >
      <span class="google-signin-content is-flex is-align-items-center">
        <svg
          v-if="redirectingToGoogle"
          class="google-signin-spinner"
          width="18"
          height="18"
          viewBox="0 0 24 24"
          fill="none"
          aria-hidden="true"
          data-testid="google-spinner"
        >
          <circle class="google-signin-spinner-track" cx="12" cy="12" r="9" stroke-width="3" />
          <path d="M21 12a9 9 0 0 0-9-9" stroke="#4285F4" stroke-width="3" stroke-linecap="round" />
        </svg>
        <GoogleMark v-else />
        <span>{{ redirectingToGoogle ? 'Redirecionando…' : 'Continuar com o Google' }}</span>
      </span>
    </b-button>
  </form>
</template>

<style scoped>
.auth-divider {
  display: flex;
  align-items: center;
  gap: 12px;
  color: var(--text-muted);
  font-size: 12px;
  text-align: center;
}

.auth-divider::before,
.auth-divider::after {
  content: '';
  flex: 1;
  height: 1px;
  background: var(--border);
}

.button.google-signin {
  background-color: var(--google-button-background);
  border-color: var(--google-button-border);
  color: var(--google-button-text);
  font-family: Roboto, var(--font);
  font-size: 14px;
  font-weight: 500;
  letter-spacing: 0.25px;
}

.button.google-signin:hover {
  background-color: var(--google-button-hover);
  border-color: var(--google-button-border);
  color: var(--google-button-text);
}

.button.google-signin:active {
  background-color: var(--google-button-pressed);
}

.button.google-signin:focus-visible {
  border-color: var(--google-button-border);
  box-shadow:
    0 0 0 2px var(--surface),
    0 0 0 4px color-mix(in srgb, var(--primary) 45%, transparent);
  outline: none;
}

.google-signin-content {
  gap: 10px;
}

.google-signin-spinner {
  animation: google-signin-spin 0.8s linear infinite;
}

.google-signin-spinner-track {
  stroke: var(--google-spinner-track);
}

@keyframes google-signin-spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
