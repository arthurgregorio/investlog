import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import AssetTypeTable from './AssetTypeTable.vue'
import type { AssetType } from '@/types'

const types: AssetType[] = [
  { id: 'type-1', name: 'Ordinária', usageCount: 0 },
  { id: 'type-2', name: 'Preferencial', usageCount: 3 },
]

function mountTable(editable = true) {
  return mount(AssetTypeTable, { props: { types, noun: 'tipo', editable } })
}

describe('AssetTypeTable', () => {
  it('lists every type with its usage count', () => {
    const wrapper = mountTable()

    expect(wrapper.findAll('tbody [data-testid="type-name"]').map((cell) => cell.text())).toEqual([
      'Ordinária',
      'Preferencial',
    ])
    expect(
      wrapper.findAll('tbody [data-testid="numeric-cell"]').map((cell) => cell.text()),
    ).toEqual(['0', '3'])
  })

  it('has no actions column when it is not editable', () => {
    const wrapper = mountTable(false)

    expect(wrapper.findAll('thead th').map((cell) => cell.text())).toEqual([
      'Nome',
      'Investimentos',
    ])
    expect(wrapper.find('button').exists()).toBe(false)
  })

  it('emits rename and remove with the row type', async () => {
    const wrapper = mountTable()
    const renameButton = wrapper.get('button[aria-label="Renomear Ordinária"]')
    const removeButton = wrapper.get('button[aria-label="Remover Ordinária"]')

    await renameButton.trigger('click')
    await removeButton.trigger('click')

    expect(wrapper.emitted('rename')).toEqual([[types[0]]])
    expect(wrapper.emitted('remove')).toEqual([[types[0]]])
  })

  it('disables removing a type in use', async () => {
    const wrapper = mountTable()
    const removeButton = wrapper.get('button[aria-label="Remover Preferencial"]')

    expect(removeButton.attributes('disabled')).toBeDefined()

    await removeButton.trigger('click')

    expect(wrapper.emitted('remove')).toBeUndefined()
  })

  it('names the icon buttons after the type they act on', () => {
    const labels = mountTable()
      .findAll('tbody button')
      .map((button) => button.attributes('aria-label'))

    expect(labels).toEqual([
      'Renomear Ordinária',
      'Remover Ordinária',
      'Renomear Preferencial',
      'Remover Preferencial',
    ])
  })
})
