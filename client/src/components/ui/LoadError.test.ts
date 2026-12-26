import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import LoadError from '@/components/ui/LoadError.vue'

describe('LoadError', () => {
  it('says the content could not be loaded and asks for a retry on click', async () => {
    const wrapper = mount(LoadError)

    expect(wrapper.text()).toContain('Não foi possível carregar')
    await wrapper.get('button').trigger('click')

    expect(wrapper.emitted('retry')).toHaveLength(1)
  })
})
