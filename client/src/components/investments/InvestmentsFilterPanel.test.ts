import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import InvestmentsFilterPanel from './InvestmentsFilterPanel.vue'

function mountPanel() {
  return mount(InvestmentsFilterPanel, {
    props: { resultCount: '3 investimentos' },
    slots: { default: '<button type="button" data-filters-close>x</button>' },
    attachTo: document.body,
  })
}

function element(testId: string) {
  return document.body.querySelector<HTMLElement>(`[data-testid="${testId}"]`)!
}

describe('InvestmentsFilterPanel', () => {
  it('is a labelled dialog with the content, a count button and focus on the close button', () => {
    mountPanel()

    const dialog = element('filter-panel')
    expect(dialog.getAttribute('role')).toBe('dialog')
    expect(dialog.getAttribute('aria-label')).toBe('Filtros')
    expect(element('filter-panel-done').textContent).toContain('Ver 3 investimentos')
    expect(document.activeElement).toBe(dialog.querySelector('[data-filters-close]'))
  })

  it('asks to close from the footer button, the backdrop and Buefy', async () => {
    const wrapper = mountPanel()

    element('filter-panel-done').click()
    element('filter-panel').click()
    document.body.querySelector<HTMLElement>('.sidebar-background')!.click()
    wrapper.getComponent({ name: 'BSidebar' }).vm.$emit('close')

    expect(wrapper.emitted('close')).toHaveLength(3)
  })
})
