<script setup lang="ts">
import AuthLayout from '@/components/auth/AuthLayout.vue'
import CredentialsStep from '@/components/auth/CredentialsStep.vue'
import GoogleLinkStep from '@/components/auth/GoogleLinkStep.vue'
import RegisterStep from '@/components/auth/RegisterStep.vue'
import TotpEnrollStep from '@/components/auth/TotpEnrollStep.vue'
import TotpVerifyStep from '@/components/auth/TotpVerifyStep.vue'
import { useLoginFlow } from '@/composables/useLoginFlow'

const {
  step,
  email,
  password,
  error,
  notice,
  submitting,
  googleAuthEnabled,
  passwordRecoveryEnabled,
  qrCodeDataUri,
  secretKey,
  title,
  subtitle,
  toggleRegister,
  submitCredentials,
  submitRegistration,
  submitEnrollment,
  submitTotpCode,
  submitGoogleLink,
} = useLoginFlow()
</script>

<template>
  <AuthLayout :title="title" :subtitle="subtitle">
    <p
      v-if="notice && step === 'credentials'"
      class="notification is-light"
      :class="notice.type"
      data-testid="login-notice"
    >
      {{ notice.message }}
    </p>

    <p v-if="error" data-testid="auth-error" class="auth-error">{{ error }}</p>

    <CredentialsStep
      v-if="step === 'credentials'"
      v-model:email="email"
      v-model:password="password"
      :submitting="submitting"
      :google-auth-enabled="googleAuthEnabled"
      :password-recovery-enabled="passwordRecoveryEnabled"
      @submit="submitCredentials"
      @toggle-register="toggleRegister"
    />

    <RegisterStep
      v-else-if="step === 'register'"
      v-model:email="email"
      v-model:password="password"
      :submitting="submitting"
      @submit="submitRegistration"
      @toggle-register="toggleRegister"
    />

    <TotpEnrollStep
      v-else-if="step === 'enroll'"
      :submitting="submitting"
      :qr-code-data-uri="qrCodeDataUri"
      :secret-key="secretKey"
      :invalid="Boolean(error)"
      @submit="submitEnrollment"
    />

    <TotpVerifyStep
      v-else-if="step === 'totp'"
      :submitting="submitting"
      :invalid="Boolean(error)"
      @submit="submitTotpCode"
    />

    <GoogleLinkStep v-else :submitting="submitting" @submit="submitGoogleLink" />
  </AuthLayout>
</template>
