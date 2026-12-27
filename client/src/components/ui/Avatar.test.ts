import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import Avatar from './Avatar.vue'

describe('Avatar', () => {
  it('renders the given initials', () => {
    const wrapper = mount(Avatar, { props: { initials: 'AG' } })

    expect(wrapper.text()).toBe('AG')
  })

  it('falls back to default initials', () => {
    const wrapper = mount(Avatar)

    expect(wrapper.text()).toBe('RT')
  })
})
