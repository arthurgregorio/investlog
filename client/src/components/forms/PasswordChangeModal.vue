<script setup lang="ts">
import { computed, ref, watch, useId } from 'vue'
import { useToast } from 'buefy'
import AppModal from '@/components/ui/AppModal.vue'
import PasswordRequirementHint from '@/components/forms/PasswordRequirementHint.vue'
import { profileApi } from '@/api/profile'
import { hasErrorCode, problemDetailMessage } from '@/utils/apiErrors'
import { meetsPasswordRequirements } from '@/utils/passwordRules'

const fieldId = useId()

const emit = defineEmits<{ close: [] }>()

const toast = useToast()

const currentPassword = ref('')
const newPassword = ref('')
const confirmPassword = ref('')
const submitting = ref(false)
const currentPasswordError = ref('')
const newPasswordError = ref('')

const passwordsMatch = computed(
  () => confirmPassword.value.length === 0 || newPassword.value === confirmPassword.value,
)

const valid = computed(
  () =>
    currentPassword.value.trim().length > 0 &&
    meetsPasswordRequirements(newPassword.value) &&
    newPassword.value === confirmPassword.value,
)

watch(currentPassword, () => {
  currentPasswordError.value = ''
})

watch(newPassword, () => {
  newPasswordError.value = ''
})

async function submit() {
  if (!valid.value || submitting.value) return
  currentPasswordError.value = ''
  newPasswordError.value = ''
  submitting.value = true
  try {
    await profileApi.changePassword(currentPassword.value, newPassword.value)
    emit('close')
    toast.open({ message: 'Senha alterada!', type: 'is-success' })
  } catch (caughtError) {
    const refusal = problemDetailMessage(caughtError)
    if (refusal) {
      newPasswordError.value = refusal
    } else if (hasErrorCode(caughtError, 'invalid_credentials')) {
      currentPasswordError.value = 'Senha atual incorreta.'
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AppModal
    title="Trocar senha"
    subtitle="Informe sua senha atual e escolha a nova senha."
    @close="emit('close')"
  >
    <div class="form-stack">
      <b-field
        :label-for="`${fieldId}-senha-atual`"
        label="Senha atual"
        :type="currentPasswordError ? 'is-danger' : undefined"
        :message="currentPasswordError || undefined"
      >
        <b-input
          :id="`${fieldId}-senha-atual`"
          v-model="currentPassword"
          :compat-fallthrough="false"
          type="password"
          password-reveal
          autofocus
        />
      </b-field>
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
            password-reveal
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
          password-reveal
        />
      </b-field>
    </div>
    <template #footer>
      <b-button outlined type="is-danger" :disabled="submitting" @click="emit('close')"
        >Cancelar</b-button
      >
      <b-button type="is-success" :disabled="!valid" :loading="submitting" @click="submit">
        Salvar
      </b-button>
    </template>
  </AppModal>
</template>
