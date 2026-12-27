import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import SortMenu from './SortMenu.vue'

function mountMenu(props: { activeKey: string; direction?: 'asc' | 'desc'; showWallet?: boolean }) {
  return mount(SortMenu, { props: { direction: 'desc', ...props } })
}

function trigger(wrapper: ReturnType<typeof mountMenu>) {
  return wrapper.get('[data-testid="sort-menu-trigger"]')
}

function itemLabels(wrapper: ReturnType<typeof mountMenu>) {
  return wrapper.findAll('[role="listitem"]').map((item) => item.text())
}

describe('SortMenu', () => {
  it.each([
    ['asc', 'mdi-chevron-up', 'crescente'],
    ['desc', 'mdi-chevron-down', 'decrescente'],
  ] as const)('shows the current key and the %s direction', (direction, icon, word) => {
    const wrapper = mountMenu({ activeKey: 'current', direction })

    expect(trigger(wrapper).text()).toBe('Valor atual')
    expect(trigger(wrapper).attributes('aria-label')).toBe('Ordenar por Valor atual')
    expect(trigger(wrapper).find(`.${icon}`).exists()).toBe(true)
    const active = wrapper.get('[data-testid="sort-current"]')
    expect(active.classes()).toContain('has-text-weight-bold')
    const directionText = active.get('[data-testid="sort-direction"]')
    expect(directionText.classes()).toContain('is-sr-only')
    expect(directionText.text()).toBe(`, ${word}`)
    expect(active.find(`.${icon}`).exists()).toBe(true)
  })

  it('offers the wallet key only when asked to', () => {
    expect(itemLabels(mountMenu({ activeKey: 'asset' }))).toHaveLength(4)
    expect(itemLabels(mountMenu({ activeKey: 'asset', showWallet: true }))[1]).toBe(
      'Carteira · tipo',
    )
  })

  it.each(['gainPct', 'asset'])(
    'emits %s whether or not it is already the active key',
    async (key) => {
      const wrapper = mountMenu({ activeKey: 'gainPct' })

      await wrapper.get(`[data-testid="sort-${key}"]`).trigger('click')

      expect(wrapper.emitted('sort')).toEqual([[key]])
    },
  )

  it.each(['invested', 'gain'])('is just "Ordenar" for the %s key, which has no item', (key) => {
    const wrapper = mountMenu({ activeKey: key })

    expect(trigger(wrapper).text()).toBe('Ordenar')
    expect(trigger(wrapper).attributes('aria-label')).toBe('Ordenar')
  })
})
