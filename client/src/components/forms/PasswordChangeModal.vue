<script setup lang="ts">
import { computed, ref, watch, useId } from 'vue'
import { useToast } from 'buefy'
import AppModal from '@/components/ui/AppModal.vue'
import NewPasswordFields from '@/components/forms/NewPasswordFields.vue'
import { profileApi } from '@/api/profile'
import { hasErrorCode, problemDetailMessage } from '@/utils/apiErrors'
import { isAcceptedNewPassword } from '@/utils/passwordRules'

const fieldId = useId()

const emit = defineEmits<{ close: [] }>()

const toast = useToast()

const currentPassword = ref('')
const newPassword = ref('')
const confirmPassword = ref('')
const submitting = ref(false)
const currentPasswordError = ref('')
const newPasswordError = ref('')

const valid = computed(
  () =>
    currentPassword.value.trim().length > 0 &&
    isAcceptedNewPassword(newPassword.value, confirmPassword.value),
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
    submit-label="Salvar"
    :submitting="submitting"
    :submit-disabled="!valid"
    @close="emit('close')"
    @submit="submit"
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
      <NewPasswordFields
        v-model:password="newPassword"
        v-model:confirmation="confirmPassword"
        :error="newPasswordError"
      />
    </div>
  </AppModal>
</template>
