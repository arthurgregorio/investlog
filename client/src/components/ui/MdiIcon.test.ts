import { afterEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { mdiCash } from '@mdi/js'
import MdiIcon from './MdiIcon.vue'

function mountThroughBuefy(template: string) {
  return mount({ template })
}

describe('MdiIcon', () => {
  afterEach(() => {
    vi.unstubAllEnvs()
  })

  it('draws what b-icon asks for, with the classes of the icon font', () => {
    const wrapper = mountThroughBuefy('<b-icon icon="cash" />')
    const icon = wrapper.get('i')

    expect(icon.classes()).toEqual(expect.arrayContaining(['mdi', 'mdi-cash', 'mdi-24px']))
    expect(icon.attributes('aria-hidden')).toBe('true')
    expect(icon.get('svg').attributes('viewBox')).toBe('0 0 24 24')
    expect(icon.get('path').attributes('d')).toBe(mdiCash)
  })

  it.each([
    ['is-medium', 'mdi-36px'],
    ['is-large', 'mdi-48px'],
  ])('sizes b-icon %s as %s', (size, sizeClass) => {
    const wrapper = mountThroughBuefy(`<b-icon icon="cash" size="${size}" />`)

    expect(wrapper.get('i').classes()).toContain(sizeClass)
  })

  it('leaves a small icon at the size of its text and keeps the custom class', () => {
    const wrapper = mountThroughBuefy(
      '<b-icon icon="loading" size="is-small" custom-class="mdi-spin" />',
    )
    const icon = wrapper.get('i')

    expect(icon.classes()).toContain('mdi-spin')
    expect(icon.classes().some((name) => name.endsWith('px'))).toBe(false)
  })

  it('fails on a name that is not in the map', () => {
    expect(() => mount(MdiIcon, { props: { icon: ['mdi', 'mdi-unknown'] } })).toThrow(
      'Icon "unknown" is missing from mdiIcons.ts',
    )
  })

  it('leaves the box empty instead of failing in production', () => {
    vi.stubEnv('DEV', false)

    const wrapper = mount(MdiIcon, { props: { icon: ['mdi', 'mdi-unknown'] } })

    expect(wrapper.get('path').attributes('d')).toBeUndefined()
  })
})
