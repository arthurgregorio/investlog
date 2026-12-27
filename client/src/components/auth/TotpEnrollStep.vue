<script setup lang="ts">
import { computed, ref } from 'vue'
import { useToast } from 'buefy'
import TotpCodeInput from './TotpCodeInput.vue'

const props = withDefaults(
  defineProps<{
    submitting: boolean
    qrCodeDataUri: string
    secretKey: string
    invalid?: boolean
  }>(),
  { invalid: false },
)

const emit = defineEmits<{
  submit: [totpCode: string]
}>()

const toast = useToast()

const totpCode = ref('')
const secretKeyShown = ref(false)
const secretKeyGroups = computed(() => props.secretKey.match(/.{1,4}/g) ?? [])

async function copySecretKey() {
  try {
    await navigator.clipboard.writeText(props.secretKey)
    toast.open({ message: 'Chave copiada!', type: 'is-success' })
  } catch {
    toast.open({
      message: 'Não foi possível copiar. Selecione a chave e copie manualmente.',
      type: 'is-danger',
    })
  }
}
</script>

<template>
  <form class="form-stack" @submit.prevent="emit('submit', totpCode)">
    <img
      data-testid="totp-qr"
      :src="qrCodeDataUri"
      alt="QR code para configurar a autenticação em duas etapas"
      class="auth-totp-qr is-block mx-auto"
    />
    <b-button v-if="!secretKeyShown" type="is-ghost" expanded @click="secretKeyShown = true">
      Não consigo ler o código
    </b-button>
    <div v-else class="has-text-centered">
      <p class="is-size-7 has-text-grey mb-1">Digite esta chave no aplicativo autenticador</p>
      <p class="is-family-monospace has-text-weight-bold mb-2" data-testid="totp-secret-key">
        <span v-for="(group, index) in secretKeyGroups" :key="index" class="is-inline-block mx-1">{{
          group
        }}</span>
      </p>
      <b-button size="is-small" icon-left="content-copy" @click="copySecretKey">
        Copiar chave
      </b-button>
    </div>
    <TotpCodeInput v-model="totpCode" :invalid="invalid" :disabled="submitting" />
    <b-button
      type="is-primary"
      expanded
      native-type="submit"
      :disabled="submitting"
      class="auth-submit"
    >
      {{ submitting ? 'Verificando…' : 'Confirmar' }}
    </b-button>
  </form>
</template>

<style scoped>
.auth-totp-qr {
  width: 200px;
  height: 200px;
  border-radius: 12px;
  border: 1px solid var(--border);
  background: var(--bulma-white);
  padding: 10px;
}
</style>
