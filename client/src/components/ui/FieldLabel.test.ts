import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import FieldLabel from './FieldLabel.vue'

describe('FieldLabel', () => {
  it('shows the label text with its help text behind an info icon', () => {
    const wrapper = mount(FieldLabel, {
      props: { text: 'Preço atual (opcional)', tip: 'Preencha para acompanhar lucro/prejuízo.' },
    })

    expect(wrapper.text()).toContain('Preço atual (opcional)')
    expect(wrapper.find('.tooltip-content').text()).toBe('Preencha para acompanhar lucro/prejuízo.')
    expect(wrapper.find('.mdi-information-outline').exists()).toBe(true)
  })

  it('keeps a click on the info icon from activating the labelled field', () => {
    const wrapper = mount(FieldLabel, { props: { text: 'Moeda', tip: 'Ajuda' } })
    const click = new MouseEvent('click', { bubbles: true, cancelable: true })

    wrapper.get('.mdi-information-outline').element.dispatchEvent(click)

    expect(click.defaultPrevented).toBe(true)
  })
})
