<script setup lang="ts">
import { computed, provide, ref, watchEffect } from 'vue'
import { storeToRefs } from 'pinia'
import { useRoute } from 'vue-router'
import TheNavbar from '@/components/layout/TheNavbar.vue'
import TheTopNav from '@/components/layout/TheTopNav.vue'
import CreateWalletModal from '@/components/forms/CreateWalletModal.vue'
import AddInvestmentModal from '@/components/forms/AddInvestmentModal.vue'
import PasswordChangeModal from '@/components/forms/PasswordChangeModal.vue'
import TrustedDevicesModal from '@/components/forms/TrustedDevicesModal.vue'
import { useAppearanceStore } from '@/stores/appearance'
import { useAuthStore } from '@/stores/auth'
import { ModalKey } from '@/composables/useModals'
import { useInactivityLogout } from '@/composables/useInactivityLogout'
import { isPublicRoute } from '@/router/publicRoutes'
import type { WalletKind } from '@/types'

const appearance = useAppearanceStore()
const auth = useAuthStore()
const { dark, accent } = storeToRefs(appearance)
const theme = computed(() => (dark.value ? 'dark' : 'light'))
const route = useRoute()
const showAppShell = computed(
  () =>
    auth.session?.status === 'APPROVED' && route.matched.length > 0 && !isPublicRoute(route.name),
)

useInactivityLogout()

watchEffect(() => {
  document.documentElement.setAttribute('data-theme', theme.value)
  document.documentElement.setAttribute('data-accent', accent.value)
})

const addModal = ref<{ kind: WalletKind; walletId?: string } | null>(null)
const walletModal = ref<{ type: WalletKind } | null>(null)
const showPasswordChangeModal = ref(false)
const showTrustedDevicesModal = ref(false)

function openAddInvestment(kind: WalletKind = 'STOCKS', walletId?: string) {
  addModal.value = { kind, walletId }
}
function openCreateWallet(type: WalletKind = 'STOCKS') {
  walletModal.value = { type }
}
function openPasswordChange() {
  showPasswordChangeModal.value = true
}
function openTrustedDevices() {
  showTrustedDevicesModal.value = true
}
provide(ModalKey, {
  openAddInvestment,
  openCreateWallet,
  openPasswordChange,
  openTrustedDevices,
})
</script>

<template>
  <div data-testid="app-root" class="app-root" :data-theme="theme" :data-accent="accent">
    <Transition name="page" mode="out-in">
      <div v-if="showAppShell" data-testid="app-main" class="main">
        <TheNavbar />
        <TheTopNav />
        <div data-testid="app-content" class="app-content">
          <RouterView v-slot="{ Component, route: currentRoute }">
            <Transition name="page" mode="out-in">
              <component :is="Component" :key="currentRoute.matched[0]?.path" />
            </Transition>
          </RouterView>
        </div>
      </div>
      <RouterView v-else v-slot="{ Component, route: currentRoute }">
        <Transition name="page" mode="out-in">
          <component :is="Component" :key="currentRoute.matched[0]?.path" />
        </Transition>
      </RouterView>
    </Transition>

    <CreateWalletModal
      v-if="walletModal"
      :initial-type="walletModal.type"
      @close="walletModal = null"
    />
    <AddInvestmentModal
      v-if="addModal"
      :initial-kind="addModal.kind"
      :initial-wallet-id="addModal.walletId"
      @close="addModal = null"
      @create-wallet="
        (type: WalletKind) => {
          addModal = null
          openCreateWallet(type)
        }
      "
    />
    <PasswordChangeModal v-if="showPasswordChangeModal" @close="showPasswordChangeModal = false" />
    <TrustedDevicesModal v-if="showTrustedDevicesModal" @close="showTrustedDevicesModal = false" />
  </div>
</template>
