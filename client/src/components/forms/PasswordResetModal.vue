<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useToast } from 'buefy'
import AppModal from '@/components/ui/AppModal.vue'
import NewPasswordFields from '@/components/forms/NewPasswordFields.vue'
import { useUsersAdminStore } from '@/stores/usersAdmin'
import { problemDetailMessage } from '@/utils/apiErrors'
import { isAcceptedNewPassword } from '@/utils/passwordRules'

const props = defineProps<{ userId: string; userName: string }>()
const emit = defineEmits<{ close: [] }>()

const toast = useToast()
const usersAdminStore = useUsersAdminStore()

const newPassword = ref('')
const confirmPassword = ref('')
const submitting = ref(false)
const newPasswordError = ref('')

const valid = computed(() => isAcceptedNewPassword(newPassword.value, confirmPassword.value))

watch(newPassword, () => {
  newPasswordError.value = ''
})

async function submit() {
  if (!valid.value || submitting.value) return
  newPasswordError.value = ''
  submitting.value = true
  try {
    await usersAdminStore.resetPassword(props.userId, newPassword.value)
    emit('close')
    toast.open({ message: 'Senha redefinida.', type: 'is-success' })
  } catch (caughtError) {
    newPasswordError.value = problemDetailMessage(caughtError) ?? ''
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AppModal
    :title="`Redefinir senha de ${userName}`"
    subtitle="Defina uma nova senha para este usuário."
    submit-label="Redefinir"
    :submitting="submitting"
    :submit-disabled="!valid"
    @close="emit('close')"
    @submit="submit"
  >
    <div class="form-stack">
      <NewPasswordFields
        v-model:password="newPassword"
        v-model:confirmation="confirmPassword"
        :error="newPasswordError"
        autofocus
      />
    </div>
  </AppModal>
</template>
