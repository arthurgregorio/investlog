import { describe, expect, it, beforeEach } from 'vitest'
import { mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia, type TestingPinia } from '@pinia/testing'
import { createRouter, createMemoryHistory } from 'vue-router'
import TheTopNav from './TheTopNav.vue'
import { useAuthStore } from '@/stores/auth'

function makeRouter() {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/overview', name: 'overview', component: { template: '<div />' } },
      {
        path: '/overview/resultados',
        name: 'overview-results',
        component: { template: '<div />' },
      },
      { path: '/wallets', name: 'wallets', component: { template: '<div />' } },
      { path: '/wallets/:id', name: 'wallet-detail', component: { template: '<div />' } },
      { path: '/investments', name: 'investments', component: { template: '<div />' } },
      {
        path: '/settings/price-currencies',
        name: 'settings-price-currencies',
        component: { template: '<div />' },
      },
      { path: '/settings/types', name: 'settings-types', component: { template: '<div />' } },
      { path: '/settings/users', name: 'settings-users', component: { template: '<div />' } },
      { path: '/settings/email', name: 'settings-email', component: { template: '<div />' } },
    ],
  })
}

function activeNavLabels(wrapper: VueWrapper) {
  return wrapper
    .findAll('[data-testid="nav-item"]')
    .filter((item) => item.classes().includes('active'))
    .map((item) => item.text())
}

describe('TheTopNav', () => {
  let router: ReturnType<typeof makeRouter>
  let pinia: TestingPinia

  beforeEach(() => {
    pinia = createTestingPinia()
    router = makeRouter()
  })

  it('does not show a Configurações item for a non-admin', async () => {
    const auth = useAuthStore()
    auth.session = {
      name: 'Usuário Comum',
      email: 'user@example.com',
      role: 'USER',
      status: 'APPROVED',
      authProvider: 'LOCAL',
      demoModeEnabled: false,
    }
    router.push('/overview')
    await router.isReady()

    const wrapper = mount(TheTopNav, { global: { plugins: [pinia, router] } })

    expect(wrapper.text()).not.toContain('Configurações')
  })

  it('shows a Configurações dropdown with four children for an admin', async () => {
    const auth = useAuthStore()
    auth.session = {
      name: 'Administrador',
      email: 'admin@admin.com',
      role: 'ADMIN',
      status: 'APPROVED',
      authProvider: 'LOCAL',
      demoModeEnabled: false,
    }
    router.push('/overview')
    await router.isReady()

    mount(TheTopNav, { global: { plugins: [pinia, router] }, attachTo: document.body })

    // append-to-body means the dropdown panel teleports out of the component tree.
    expect(document.body.textContent).toContain('Configurações')
    expect(document.body.textContent).toContain('Preços e Moedas')
    expect(document.body.textContent).toContain('Usuários')
    expect(document.body.textContent).toContain('Tipos')
    expect(document.body.textContent).toContain('E-mail')
    const settingsItems = Array.from(document.body.querySelectorAll('.dropdown-item'))
      .map((item) => item.textContent?.trim())
      .filter((label) => ['Preços e Moedas', 'Usuários', 'Tipos', 'E-mail'].includes(label ?? ''))
    expect(settingsItems).toEqual(['Preços e Moedas', 'Usuários', 'Tipos', 'E-mail'])
  })

  it('marks Configurações as active when on a child route', async () => {
    const auth = useAuthStore()
    auth.session = {
      name: 'Administrador',
      email: 'admin@admin.com',
      role: 'ADMIN',
      status: 'APPROVED',
      authProvider: 'LOCAL',
      demoModeEnabled: false,
    }
    router.push('/settings/types')
    await router.isReady()

    const wrapper = mount(TheTopNav, { global: { plugins: [pinia, router] } })

    expect(activeNavLabels(wrapper)).toEqual(['Configurações'])
  })

  it('keeps Carteiras active on the wallet detail route', async () => {
    router.push('/wallets/7')
    await router.isReady()

    const wrapper = mount(TheTopNav, { global: { plugins: [pinia, router] } })

    expect(activeNavLabels(wrapper)).toEqual(['Carteiras'])
  })

  it('navigates to the picked child route when a dropdown item is clicked', async () => {
    const auth = useAuthStore()
    auth.session = {
      name: 'Administrador',
      email: 'admin@admin.com',
      role: 'ADMIN',
      status: 'APPROVED',
      authProvider: 'LOCAL',
      demoModeEnabled: false,
    }
    router.push('/overview')
    await router.isReady()

    mount(TheTopNav, { global: { plugins: [pinia, router] }, attachTo: document.body })

    const usersItem = Array.from(document.body.querySelectorAll('.dropdown-item')).find((item) =>
      item.textContent?.includes('Usuários'),
    )
    usersItem?.dispatchEvent(new Event('click', { bubbles: true }))
    await flushPromises()

    expect(router.currentRoute.value.name).toBe('settings-users')
  })

  it('turns the first item into a Dashboards dropdown holding Visão geral, Resultados and Renda fixa', async () => {
    router.push('/wallets')
    await router.isReady()

    mount(TheTopNav, { global: { plugins: [pinia, router] }, attachTo: document.body })

    const labels = Array.from(document.body.querySelectorAll('.dropdown-item')).map((item) =>
      item.textContent?.trim(),
    )
    expect(labels).toEqual(['Visão geral', 'Resultados', 'Renda fixa'])
  })

  it.each(['/overview', '/overview/resultados'])(
    'marks Dashboards as active on %s',
    async (path) => {
      router.push(path)
      await router.isReady()

      const wrapper = mount(TheTopNav, { global: { plugins: [pinia, router] } })

      expect(activeNavLabels(wrapper)).toEqual(['Dashboards'])
    },
  )

  it('does not mark Dashboards as active on another page', async () => {
    router.push('/wallets')
    await router.isReady()

    const wrapper = mount(TheTopNav, { global: { plugins: [pinia, router] } })

    expect(activeNavLabels(wrapper)).toEqual(['Carteiras'])
  })

  it('navigates to the Resultados dashboard from the dropdown', async () => {
    router.push('/overview')
    await router.isReady()

    mount(TheTopNav, { global: { plugins: [pinia, router] }, attachTo: document.body })

    const resultsItem = Array.from(document.body.querySelectorAll('.dropdown-item')).find((item) =>
      item.textContent?.includes('Resultados'),
    )
    resultsItem?.dispatchEvent(new Event('click', { bubbles: true }))
    await flushPromises()

    expect(router.currentRoute.value.name).toBe('overview-results')
  })
})

function flushPromises() {
  return new Promise((resolve) => setTimeout(resolve, 0))
}
