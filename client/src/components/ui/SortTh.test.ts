import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import SortTh from './SortTh.vue'

function mountHeader(props: Record<string, unknown> = {}) {
  return mount(SortTh, {
    props: { sortKey: 'ticker', activeKey: null, direction: 'asc', ...props },
    slots: { default: 'Ticker' },
    attachTo: document.createElement('tbody').appendChild(document.createElement('tr')),
  })
}

describe('SortTh', () => {
  it('renders its slot label', () => {
    expect(mountHeader().text()).toContain('Ticker')
  })

  it('emits toggle with its sort key when clicked', async () => {
    const wrapper = mountHeader({ sortKey: 'quantity' })

    await wrapper.trigger('click')

    expect(wrapper.emitted('toggle')).toEqual([['quantity']])
  })

  it('marks the icon active and points up when sorted ascending on this column', () => {
    const wrapper = mountHeader({ activeKey: 'ticker', direction: 'asc' })

    const icon = wrapper.get('[data-testid="sort-icon"]')
    expect(icon.classes()).toContain('sort-icon-active')
    expect(icon.find('.mdi-chevron-up').exists()).toBe(true)
  })

  it('marks the icon active and points down when sorted descending on this column', () => {
    const wrapper = mountHeader({ activeKey: 'ticker', direction: 'desc' })

    const icon = wrapper.get('[data-testid="sort-icon"]')
    expect(icon.classes()).toContain('sort-icon-active')
    expect(icon.find('.mdi-chevron-down').exists()).toBe(true)
  })

  it('shows an idle icon when another column is the active one', () => {
    const wrapper = mountHeader({ activeKey: 'quantity', direction: 'asc' })

    const icon = wrapper.get('[data-testid="sort-icon"]')
    expect(icon.classes()).toContain('sort-icon-idle')
    expect(icon.classes()).not.toContain('sort-icon-active')
    expect(icon.find('.mdi-chevron-down').exists()).toBe(true)
  })

  it('right-aligns numerically by default and left-aligns on request', () => {
    expect(mountHeader().classes()).toContain('c-num')
    expect(mountHeader({ align: 'left' }).classes()).not.toContain('c-num')
  })

  it('offers a button for the keyboard and announces the sorted column', () => {
    const sorted = mountHeader({ activeKey: 'ticker', direction: 'desc' })
    const idle = mountHeader({ activeKey: 'quantity' })

    expect(sorted.get('button').text()).toContain('Ticker')
    expect(sorted.attributes('aria-sort')).toBe('descending')
    expect(mountHeader({ activeKey: 'ticker' }).attributes('aria-sort')).toBe('ascending')
    expect(idle.attributes('aria-sort')).toBeUndefined()
  })

  it('toggles once when the button is activated', async () => {
    const wrapper = mountHeader()

    await wrapper.get('button').trigger('click')

    expect(wrapper.emitted('toggle')).toEqual([['ticker']])
  })
})
