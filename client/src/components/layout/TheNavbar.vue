<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { storeToRefs } from 'pinia'
import { useRouter } from 'vue-router'
import Avatar from '@/components/ui/Avatar.vue'
import LogoMark from '@/components/icons/LogoMark.vue'
import { useProfileStore } from '@/stores/profile'
import { useRatesStore } from '@/stores/rates'
import { useCurrencyStore } from '@/stores/currency'
import { invalidateConvertedAmounts } from '@/stores/invalidatePortfolio'
import { useAppearanceStore } from '@/stores/appearance'
import { useAuthStore } from '@/stores/auth'
import { useModals } from '@/composables/useModals'
import { APP_VERSION } from '@/utils/appVersion'
import type { AccentKey } from '@/types'

const ratesStore = useRatesStore()
const profileStore = useProfileStore()
const currencyStore = useCurrencyStore()
const appearance = useAppearanceStore()
const auth = useAuthStore()
const router = useRouter()
const { openPasswordChange, openTrustedDevices } = useModals()
const { dark } = storeToRefs(appearance)

const accents: AccentKey[] = ['blue', 'indigo', 'teal', 'yellow']

const profile = computed(() => profileStore.profile)

const demoModeEnabled = computed(() => auth.session?.demoModeEnabled === true)
const versionLabel = computed(() => `${APP_VERSION}${demoModeEnabled.value ? ' - demo' : ''}`)

const currencyOptions = computed(() =>
  ratesStore.currencyCodes.length > 0 ? ratesStore.currencyCodes : ['BRL', 'USD'],
)

async function applyProfile() {
  await profileStore.load()
  if (!profile.value) return
  currencyStore.hydrate(profile.value.preferredCurrency)
  await appearance.syncWithAccount(profile.value.accentColor)
}

onMounted(() => Promise.all([applyProfile(), ratesStore.load()]))

async function onCurrencyChange(currencyCode: string) {
  if (currencyCode === currencyStore.displayCurrency) return
  await currencyStore.setDisplayCurrency(currencyCode)
  invalidateConvertedAmounts()
}

function cycleCurrency() {
  const options = currencyOptions.value
  const currentIndex = options.indexOf(currencyStore.displayCurrency)
  const nextCurrency = options[(currentIndex + 1) % options.length]
  onCurrencyChange(nextCurrency)
}

function initials(name: string): string {
  return name
    .split(' ')
    .filter((word) => word.length > 0)
    .slice(0, 2)
    .map((word) => word[0].toUpperCase())
    .join('')
}

async function logout() {
  await auth.logout()
}
</script>

<template>
  <header class="app-header">
    <div class="app-header-inner">
      <RouterLink to="/" class="brand">
        <span class="brand-mark"><LogoMark :size="19" /></span>
        <span class="brand-name">Invest<b>Log</b></span>
      </RouterLink>
      <div class="app-header-spacer" />
      <button
        data-testid="currency-toggle"
        type="button"
        class="base-chip currency-toggle"
        :aria-label="`Moeda de exibição: ${currencyStore.displayCurrency}. Clique para alternar.`"
        @click="cycleCurrency"
      >
        <b-icon icon="repeat" size="is-small" />
        <b>{{ currencyStore.displayCurrency }}</b>
      </button>
      <b-dropdown position="is-bottom-left" aria-role="menu" append-to-body>
        <template #trigger>
          <div class="app-header-user" role="button" aria-label="Menu do usuário">
            <Avatar :initials="profile ? initials(profile.name) : '?'" />
            <div class="nu-meta">
              <div data-testid="user-menu-name" class="nu-name">{{ profile?.name ?? '...' }}</div>
              <div data-testid="user-menu-detail" class="nu-sub">{{ profile?.email ?? '' }}</div>
            </div>
            <b-icon icon="menu-down" size="is-small" />
          </div>
        </template>

        <b-dropdown-item custom aria-role="menuitem" class="accent-item">
          <div class="user-menu-label">Cor de destaque</div>
          <div class="accent-row">
            <button
              v-for="accentKey in accents"
              :key="accentKey"
              data-testid="accent-swatch"
              type="button"
              class="accent-swatch"
              :class="{ active: appearance.accent === accentKey }"
              :data-accent="accentKey"
              :aria-label="`Cor ${accentKey}`"
              @click="appearance.setAccent(accentKey)"
            >
              <b-icon
                v-if="appearance.accent === accentKey"
                icon="check"
                size="is-small"
                class="sw-check"
              />
            </button>
          </div>
        </b-dropdown-item>

        <hr class="dropdown-divider" />

        <b-dropdown-item
          aria-role="menuitem"
          class="currency-item"
          data-testid="currency-item"
          @click="cycleCurrency"
        >
          <b-icon icon="repeat" size="is-small" /> Moeda de exibição:
          {{ currencyStore.displayCurrency }}
        </b-dropdown-item>

        <b-dropdown-item aria-role="menuitem" @click="appearance.toggleDark()">
          <b-icon :icon="dark ? 'weather-sunny' : 'weather-night'" size="is-small" />
          {{ dark ? 'Modo claro' : 'Modo escuro' }}
        </b-dropdown-item>

        <hr class="dropdown-divider" />

        <b-dropdown-item aria-role="menuitem" @click="router.push({ name: 'notifications' })">
          <b-icon icon="bell-outline" size="is-small" /> Notificações
        </b-dropdown-item>

        <template v-if="auth.session?.authProvider === 'LOCAL'">
          <b-dropdown-item aria-role="menuitem" @click="openPasswordChange()">
            <b-icon icon="lock-reset" size="is-small" /> Alterar senha
          </b-dropdown-item>

          <b-dropdown-item aria-role="menuitem" @click="openTrustedDevices()">
            <b-icon icon="cellphone-key" size="is-small" /> Dispositivos confiáveis
          </b-dropdown-item>
        </template>

        <hr class="dropdown-divider" />

        <b-dropdown-item aria-role="menuitem" @click="logout">
          <b-icon icon="logout" size="is-small" /> Sair
        </b-dropdown-item>

        <hr class="dropdown-divider" />

        <b-dropdown-item custom aria-role="menuitem">
          <div data-testid="version-line" class="version-line">{{ versionLabel }}</div>
        </b-dropdown-item>
      </b-dropdown>
    </div>
  </header>
</template>
