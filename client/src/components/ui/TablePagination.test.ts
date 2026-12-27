import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import TablePagination from './TablePagination.vue'

describe('TablePagination', () => {
  it('renders nothing when every row fits on one page', () => {
    const wrapper = mount(TablePagination, {
      props: { page: 0, pageSize: 20, totalElements: 20 },
    })

    expect(wrapper.find('[data-testid="table-foot"]').exists()).toBe(false)
  })

  it('renders the pager once the rows span more than one page', () => {
    const wrapper = mount(TablePagination, {
      props: { page: 0, pageSize: 20, totalElements: 21 },
    })

    expect(wrapper.find('[data-testid="table-foot"] nav').exists()).toBe(true)
  })

  it('emits the zero-based page the pager moved to', async () => {
    const wrapper = mount(TablePagination, {
      props: { page: 1, pageSize: 10, totalElements: 35 },
    })

    await wrapper.get('[aria-label="Próxima página"]').trigger('click')
    await wrapper.get('[aria-label="Página anterior"]').trigger('click')

    expect(wrapper.emitted('page-change')).toEqual([[2], [0]])
  })

  it('names the previous and next links', () => {
    const wrapper = mount(TablePagination, {
      props: { page: 1, pageSize: 10, totalElements: 35 },
    })

    expect(wrapper.get('.pagination-previous').attributes('aria-label')).toBe('Página anterior')
    expect(wrapper.get('.pagination-next').attributes('aria-label')).toBe('Próxima página')
  })
})
