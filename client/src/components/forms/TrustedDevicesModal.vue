<script setup lang="ts">
import { onMounted } from 'vue'
import { useToast } from 'buefy'
import AppModal from '@/components/ui/AppModal.vue'
import { fmt } from '@/composables/useFormat'
import { useTrustedDevicesStore } from '@/stores/trustedDevices'
import { safeHtml, useConfirmDialog } from '@/composables/useConfirmDialog'
import LoadError from '@/components/ui/LoadError.vue'

const emit = defineEmits<{ close: [] }>()

const toast = useToast()
const { confirm } = useConfirmDialog()
const trustedDevicesStore = useTrustedDevicesStore()

onMounted(() => {
  trustedDevicesStore.load()
})

function confirmRevoke(id: string, label: string) {
  confirm({
    title: 'Revogar dispositivo confiável',
    message: safeHtml`Revogar <strong>${label}</strong>? Será necessário confirmar o código de autenticação no próximo login nesse dispositivo.`,
    confirmText: 'Revogar',
    onConfirm: async () => {
      await trustedDevicesStore.revoke(id)
      toast.open({ message: 'Dispositivo revogado.', type: 'is-success' })
    },
  })
}
</script>

<template>
  <AppModal
    title="Dispositivos confiáveis"
    subtitle="Dispositivos que não pedem código de autenticação por 30 dias."
    @close="emit('close')"
  >
    <b-loading :is-full-page="false" :model-value="trustedDevicesStore.loading" />
    <LoadError v-if="trustedDevicesStore.error" @retry="trustedDevicesStore.load()" />
    <p
      v-else-if="!trustedDevicesStore.loading && trustedDevicesStore.devices.length === 0"
      class="has-text-muted"
    >
      Nenhum dispositivo confiável no momento.
    </p>
    <div v-else>
      <div
        v-for="device in trustedDevicesStore.devices"
        :key="device.id"
        class="trusted-device-row"
        data-testid="trusted-device"
      >
        <div>
          <div class="trusted-device-label">{{ device.label }}</div>
          <div class="trusted-device-meta">
            Último uso em
            <span class="trusted-device-date">{{ fmt.dateTime(device.lastUsedAt) }}</span> · Expira
            em <span class="trusted-device-date">{{ fmt.dateTime(device.expiresAt) }}</span>
          </div>
        </div>
        <b-button
          type="is-danger"
          outlined
          icon-left="delete-outline"
          aria-label="Revogar dispositivo"
          @click="confirmRevoke(device.id, device.label)"
        />
      </div>
    </div>
    <template #footer>
      <b-button type="is-primary" @click="emit('close')">Fechar</b-button>
    </template>
  </AppModal>
</template>

<style scoped>
.trusted-device-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  padding: 0.75rem 0;
  border-bottom: 1px solid var(--border);
}

.trusted-device-row:last-child {
  border-bottom: none;
}

.trusted-device-label {
  font-weight: 600;
}

.trusted-device-date {
  white-space: nowrap;
}

.trusted-device-meta {
  color: var(--text-muted);
  font-size: 0.85rem;
}
</style>
