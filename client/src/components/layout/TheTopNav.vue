<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { reloadWhenPortfolioChanges } from '@/stores/invalidatePortfolio'
import { useOverviewStore } from '@/stores/overview'
import { fmt } from '@/composables/useFormat'
import { useAuthStore } from '@/stores/auth'
import type { MdiIconName } from '@/components/ui/mdiIcons'

interface NavItem {
  name?: string
  activeFor?: string[]
  label: string
  icon: MdiIconName
  children?: NavItem[]
}

const overviewStore = useOverviewStore()
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

reloadWhenPortfolioChanges(overviewStore.loadSummary)

onMounted(() => {
  overviewStore.loadSummary()
})

const nav = computed<NavItem[]>(() => {
  const items: NavItem[] = [
    {
      label: 'Dashboards',
      icon: 'view-dashboard-outline',
      activeFor: ['income-entry'],
      children: [
        { name: 'overview', label: 'Visão geral', icon: 'piggy-bank-outline' },
        { name: 'overview-results', label: 'Resultados', icon: 'cash-multiple' },
        { name: 'overview-fixed-income', label: 'Renda fixa', icon: 'bank-outline' },
      ],
    },
    {
      name: 'wallets',
      activeFor: ['wallet-detail', 'cash-reconciliation'],
      label: 'Carteiras',
      icon: 'wallet-outline',
    },
    { name: 'investments', label: 'Investimentos', icon: 'layers-outline' },
    {
      name: 'strategies',
      activeFor: ['strategy-plan'],
      label: 'Estratégias',
      icon: 'bullseye-arrow',
    },
  ]
  if (auth.isAdmin) {
    items.push({
      label: 'Configurações',
      icon: 'cog-outline',
      children: [
        { name: 'settings-price-currencies', label: 'Preços e Moedas', icon: 'currency-usd' },
        { name: 'settings-users', label: 'Usuários', icon: 'account-group-outline' },
        { name: 'settings-types', label: 'Tipos', icon: 'shape-outline' },
        { name: 'settings-email', label: 'E-mail', icon: 'email-outline' },
      ],
    })
  }
  return items
})

function isActive(item: NavItem): boolean {
  if (item.name === route.name) return true
  if (item.activeFor?.includes(route.name as string)) return true
  return item.children?.some((child) => child.name === route.name) ?? false
}
</script>

<template>
  <nav class="topnav">
    <div class="topnav-inner">
      <div class="topnav-items">
        <template v-for="item in nav" :key="item.label">
          <b-dropdown v-if="item.children" aria-role="menu" append-to-body>
            <template #trigger>
              <button
                data-testid="nav-item"
                type="button"
                class="nav-item"
                :class="{ active: isActive(item) }"
                :title="item.label"
              >
                <span class="nav-icon"><b-icon :icon="item.icon" size="is-small" /></span>
                <span class="nav-label">{{ item.label }}</span>
              </button>
            </template>
            <b-dropdown-item
              v-for="child in item.children"
              :key="child.name"
              aria-role="menuitem"
              @click="router.push({ name: child.name })"
            >
              <b-icon :icon="child.icon" size="is-small" /> {{ child.label }}
            </b-dropdown-item>
          </b-dropdown>
          <button
            v-else
            data-testid="nav-item"
            class="nav-item"
            :class="{ active: isActive(item) }"
            :title="item.label"
            @click="router.push({ name: item.name })"
          >
            <span class="nav-icon"><b-icon :icon="item.icon" size="is-small" /></span>
            <span class="nav-label">{{ item.label }}</span>
          </button>
        </template>
      </div>
      <div class="topnav-total is-hidden-touch">
        <span class="tn-label">Patrimônio</span>
        <span class="tn-value">
          {{
            fmt.money(
              overviewStore.summary?.totalCurrentValue ?? 0,
              overviewStore.summary?.displayCurrency,
              { compact: true },
            )
          }}
        </span>
        <span class="tn-sub">· {{ overviewStore.summary?.displayCurrency ?? 'BRL' }}</span>
      </div>
    </div>
  </nav>
</template>

<style scoped>
.topnav {
  height: 54px;
  flex-shrink: 0;
  background: var(--surface);
  border-bottom: 1px solid var(--border);
  display: flex;
  align-items: center;
  position: sticky;
  top: 0;
  z-index: 19;
  overflow-x: auto;
  scrollbar-width: none;
}

.topnav::-webkit-scrollbar {
  display: none;
}

.topnav-inner {
  width: 100%;
  max-width: 1920px;
  margin: 0 auto;
  height: 100%;
  padding: 0 30px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.topnav-items {
  display: flex;
  align-items: stretch;
  gap: 2px;
  height: 100%;
}

.nav-item {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 100%;
  padding: 0 15px;
  border: none;
  background: none;
  color: var(--text-2);
  font-size: 14px;
  font-weight: 500;
  position: relative;
  transition: 0.13s;
  cursor: pointer;
  white-space: nowrap;
}

.nav-item:hover {
  color: var(--text);
}

.nav-item.active {
  color: var(--nav-active-text);
  font-weight: 600;
}

.nav-item.active::after {
  content: '';
  position: absolute;
  left: 13px;
  right: 13px;
  bottom: -1px;
  height: 2px;
  background: var(--primary);
  border-radius: 2px 2px 0 0;
}

.topnav-items > :first-child {
  margin-left: -15px;
}

.nav-icon {
  display: grid;
  place-items: center;
  flex-shrink: 0;
}

.topnav-items :deep(.dropdown),
.topnav-items :deep(.dropdown-trigger) {
  height: 100%;
  display: flex;
  align-items: stretch;
}

.topnav-total {
  display: flex;
  align-items: baseline;
  gap: 9px;
  white-space: nowrap;
  flex-shrink: 0;
}

.tn-label {
  font-size: 10.5px;
  font-weight: 700;
  letter-spacing: 0.09em;
  text-transform: uppercase;
  color: var(--text-muted);
}

.tn-value {
  font-size: 15px;
  font-weight: 800;
  letter-spacing: -0.02em;
}

.tn-sub {
  font-size: 11.5px;
  color: var(--text-muted);
}

@media (width <= 680px) {
  .topnav-inner {
    padding: 0 16px;
  }

  .topnav {
    padding: 0;
  }

  .nav-item .nav-label {
    font-size: 13px;
  }
}
</style>
