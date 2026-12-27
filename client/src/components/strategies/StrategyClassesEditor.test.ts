import { afterEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h } from 'vue'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import StrategyClassesEditor from './StrategyClassesEditor.vue'
import { strategiesApi } from '@/api/strategies'
import { useStrategiesStore } from '@/stores/strategies'
import { strategy } from '@/test/strategyFixtures'
import type { Strategy } from '@/types'
import { setPhoneViewport } from '@/test/viewport'

vi.mock('@/api/strategies', () => ({
  strategiesApi: {
    findAll: vi.fn(),
    rename: vi.fn(),
    replaceClasses: vi.fn(),
    updateTargets: vi.fn(),
  },
}))

let activeWrapper: VueWrapper | undefined

function mountEditor(subject: Strategy = strategy(), expandedClassId: string | null = null) {
  const pinia = createTestingPinia()
  activeWrapper = mount(StrategyClassesEditor, {
    props: {
      strategy: subject,
      expandedClassId,
      'onUpdate:expandedClassId': (value: string | null) =>
        activeWrapper?.setProps({ expandedClassId: value }),
    },
    global: { plugins: [pinia] },
    attachTo: document.body,
  })
  return activeWrapper
}

async function mountWithRealStore(errorHandler?: () => void) {
  const pinia = createTestingPinia({ stubActions: false })
  vi.mocked(strategiesApi.findAll).mockImplementation(async () => [strategy()])
  const store = useStrategiesStore()
  await store.load()
  const Host = defineComponent(
    () => () =>
      h(StrategyClassesEditor, {
        strategy: store.strategyById('strategy-long')!,
        expandedClassId: null,
      }),
  )
  activeWrapper = mount(Host, {
    global: { plugins: [pinia], config: { errorHandler } },
    attachTo: document.body,
  })
  return { wrapper: activeWrapper, store }
}

function nameOf(row: ReturnType<VueWrapper['get']>) {
  return (row.get('input[data-testid="class-name"]').element as HTMLInputElement).value
}

function classNames(wrapper: VueWrapper) {
  return wrapper.findAll('[data-testid="class-row"]').map(nameOf)
}

function classRow(wrapper: VueWrapper, name: string) {
  return wrapper.findAll('[data-testid="class-row"]').find((row) => nameOf(row) === name)!
}

function nameInput(wrapper: VueWrapper, name: string) {
  return classRow(wrapper, name).get('input[data-testid="class-name"]')
}

function targetInput(wrapper: VueWrapper, name: string) {
  return classRow(wrapper, name).get('input[data-testid="class-target"]')
}

function removeButton(wrapper: VueWrapper, name: string) {
  return wrapper.get(`[aria-label="Remover ${name}"]`)
}

function expandButton(wrapper: VueWrapper, name: string) {
  return wrapper.get(`[aria-label="Metas dos investimentos de ${name}"]`)
}

function saveButton(wrapper: VueWrapper) {
  return wrapper.find('[data-testid="save-classes"]')
}

afterEach(() => {
  activeWrapper?.unmount()
  activeWrapper = undefined
  vi.clearAllMocks()
})

describe('StrategyClassesEditor', () => {
  it('shows each class with its target, holding count and how its holdings split', () => {
    const wrapper = mountEditor()

    const rows = wrapper.findAll('[data-testid="class-row"]')
    expect(rows).toHaveLength(2)
    expect((targetInput(wrapper, 'Ações Brasil').element as HTMLInputElement).value).toBe('60,00')
    expect(classRow(wrapper, 'Ações Brasil').text()).toContain(
      '1 com meta · 2 dividem 70,00% (35,00% cada)',
    )
    expect(classRow(wrapper, 'Exterior').text()).toContain(
      'Todos dividem igualmente · 100,00% cada',
    )
    expect(wrapper.find('[data-testid="classes-sum"]').text()).toBe('Soma das metas: 100,00%')
    expect(wrapper.find('[data-testid="classes-sum-error"]').exists()).toBe(false)
    expect(saveButton(wrapper).attributes('disabled')).toBeDefined()
  })

  it('blocks saving while the targets miss 100% and shows the gap', async () => {
    const wrapper = mountEditor()

    await wrapper.find('[data-testid="add-class"]').trigger('click')
    await nameInput(wrapper, '').setValue('Renda fixa')
    await targetInput(wrapper, 'Ações Brasil').setValue('50,00')

    expect(wrapper.find('[data-testid="classes-sum"]').text()).toBe(
      'Soma das metas: 90,00% · faltam 10,00 pp',
    )
    expect(wrapper.find('[data-testid="classes-sum-error"]').exists()).toBe(true)
    expect(classRow(wrapper, 'Renda fixa').text()).toContain('Salve para adicionar investimentos')
    expect(saveButton(wrapper).attributes('disabled')).toBeDefined()

    await targetInput(wrapper, 'Renda fixa').setValue('10,00')
    expect(saveButton(wrapper).attributes('disabled')).toBeUndefined()
  })

  it('blocks saving a target above 100%', async () => {
    const wrapper = mountEditor()

    await removeButton(wrapper, 'Exterior').trigger('click')
    await targetInput(wrapper, 'Ações Brasil').setValue('100,01')

    expect(wrapper.find('[data-testid="classes-sum-error"]').exists()).toBe(true)
    expect(saveButton(wrapper).attributes('disabled')).toBeDefined()
  })

  it('saves the renamed strategy and the class list in order', async () => {
    const wrapper = mountEditor()
    const store = useStrategiesStore()

    await wrapper.find('input[data-testid="strategy-name"]').setValue('Longo prazo 2')
    await removeButton(wrapper, 'Exterior').trigger('click')
    await targetInput(wrapper, 'Ações Brasil').setValue('100,00')
    await saveButton(wrapper).trigger('click')
    await flushPromises()

    expect(store.rename).toHaveBeenCalledWith('strategy-long', 'Longo prazo 2')
    expect(store.saveClasses).toHaveBeenCalledWith('strategy-long', [
      { id: 'class-brazil', name: 'Ações Brasil', targetPercentage: 100 },
    ])
  })

  it('discards the draft and leaves the name alone when only classes change', async () => {
    const wrapper = mountEditor()
    const store = useStrategiesStore()

    await targetInput(wrapper, 'Ações Brasil').setValue('70,00')
    await targetInput(wrapper, 'Exterior').setValue('30,00')
    await saveButton(wrapper).trigger('click')
    await flushPromises()
    expect(store.rename).not.toHaveBeenCalled()

    await targetInput(wrapper, 'Ações Brasil').setValue('10,00')
    await wrapper.find('[data-testid="discard-classes"]').trigger('click')
    expect((targetInput(wrapper, 'Ações Brasil').element as HTMLInputElement).value).toBe('60,00')
  })

  it('needs every class named before saving', async () => {
    const wrapper = mountEditor()

    await nameInput(wrapper, 'Ações Brasil').setValue(' ')
    expect(saveButton(wrapper).attributes('disabled')).toBeDefined()
  })

  it('expands and collapses a saved class and asks the parent to delete the strategy', async () => {
    const wrapper = mountEditor()

    await expandButton(wrapper, 'Ações Brasil').trigger('click')
    expect(wrapper.emitted('update:expandedClassId')).toEqual([['class-brazil']])
    expect(classRow(wrapper, 'Ações Brasil').classes()).toContain('is-current')

    await expandButton(wrapper, 'Ações Brasil').trigger('click')
    expect(wrapper.emitted('update:expandedClassId')?.[1]).toEqual([null])

    await wrapper.find('[data-testid="delete-strategy"]').trigger('click')
    expect(wrapper.emitted('delete')).toHaveLength(1)
  })

  it('expands a saved class from anywhere on its row except its fields', async () => {
    const wrapper = mountEditor()

    await classRow(wrapper, 'Ações Brasil')
      .get('[data-testid="class-holding-count"]')
      .trigger('click')
    expect(wrapper.emitted('update:expandedClassId')).toEqual([['class-brazil']])

    await nameInput(wrapper, 'Exterior').trigger('click')
    await targetInput(wrapper, 'Exterior').trigger('click')
    await removeButton(wrapper, 'Exterior').trigger('click')
    expect(wrapper.emitted('update:expandedClassId')).toHaveLength(1)

    await wrapper.find('[data-testid="add-class"]').trigger('click')
    const newRow = classRow(wrapper, '')
    expect(newRow.classes()).not.toContain('is-clickable')
    await newRow.get('[data-testid="class-holding-count"]').trigger('click')
    expect(wrapper.emitted('update:expandedClassId')).toHaveLength(1)
  })

  it('reloads the draft when the strategy changes', async () => {
    const wrapper = mountEditor()

    await wrapper.setProps({
      strategy: strategy({ id: 'strategy-other', name: 'Outra', classes: [] }),
    })

    expect(
      (wrapper.find('input[data-testid="strategy-name"]').element as HTMLInputElement).value,
    ).toBe('Outra')
  })

  it('saves the class edits together with a new strategy name', async () => {
    const renamed = strategy({ name: 'Longo prazo 2' })
    vi.mocked(strategiesApi.rename).mockResolvedValue(renamed)
    vi.mocked(strategiesApi.replaceClasses).mockResolvedValue(renamed)
    const { wrapper } = await mountWithRealStore()

    await wrapper.find('input[data-testid="strategy-name"]').setValue('Longo prazo 2')
    await nameInput(wrapper, 'Ações Brasil').setValue('Ações do Brasil')
    await targetInput(wrapper, 'Ações do Brasil').setValue('70,00')
    await targetInput(wrapper, 'Exterior').setValue('30,00')
    await saveButton(wrapper).trigger('click')
    await flushPromises()

    expect(vi.mocked(strategiesApi.replaceClasses).mock.calls[0]![1]).toEqual([
      expect.objectContaining({ name: 'Ações do Brasil', targetPercentage: 70 }),
      expect.objectContaining({ targetPercentage: 30 }),
    ])
  })

  it('keeps the class edits on screen when the rename works and the classes fail', async () => {
    vi.mocked(strategiesApi.rename).mockResolvedValue(strategy({ name: 'Longo prazo 2' }))
    vi.mocked(strategiesApi.replaceClasses).mockRejectedValue(new Error('refused'))
    const onError = vi.fn()
    const { wrapper } = await mountWithRealStore(onError)

    await wrapper.find('input[data-testid="strategy-name"]').setValue('Longo prazo 2')
    await nameInput(wrapper, 'Ações Brasil').setValue('Ações do Brasil')
    await saveButton(wrapper).trigger('click')
    await flushPromises()

    expect(classNames(wrapper)).toEqual(['Ações do Brasil', 'Exterior'])
    expect(saveButton(wrapper).attributes('disabled')).toBeUndefined()
    expect(onError).toHaveBeenCalled()
  })

  it('keeps pending class edits when holding targets are saved', async () => {
    vi.mocked(strategiesApi.updateTargets).mockResolvedValue([])
    const { wrapper, store } = await mountWithRealStore()

    await nameInput(wrapper, 'Ações Brasil').setValue('Ações do Brasil')
    await store.saveTargets('class-brazil', [])
    await flushPromises()

    expect(classNames(wrapper)).toEqual(['Ações do Brasil', 'Exterior'])
  })

  it('follows a refreshed strategy while nothing was edited', async () => {
    const wrapper = mountEditor()
    const [first, ...others] = strategy().classes

    await wrapper.setProps({
      strategy: strategy({ classes: [{ ...first!, name: 'Ações do Brasil' }, ...others] }),
    })

    expect(classNames(wrapper)).toEqual(['Ações do Brasil', 'Exterior'])
    expect(saveButton(wrapper).attributes('disabled')).toBeDefined()
  })

  it('starts a strategy without classes with one empty row to fill in', async () => {
    const wrapper = mountEditor(strategy({ classes: [] }))
    const store = useStrategiesStore()

    expect(wrapper.findAll('[data-testid="class-row"]')).toHaveLength(1)
    expect(wrapper.find('[data-testid="discard-classes"]').attributes('disabled')).toBeDefined()
    expect(wrapper.find('[data-testid="classes-sum-error"]').text()).toBe(
      'As metas das classes precisam somar 100% para salvar.',
    )

    await wrapper.find('input[data-testid="class-name"]').setValue('Renda fixa')
    await targetInput(wrapper, 'Renda fixa').setValue('100,00')
    expect(wrapper.find('[data-testid="discard-classes"]').attributes('disabled')).toBeUndefined()
    expect(wrapper.find('[data-testid="classes-sum-error"]').exists()).toBe(false)

    await saveButton(wrapper).trigger('click')
    await flushPromises()
    expect(store.saveClasses).toHaveBeenCalledWith('strategy-long', [
      { id: undefined, name: 'Renda fixa', targetPercentage: 100 },
    ])
  })
})

describe('StrategyClassesEditor on a phone', () => {
  it('drops the header, names the count and keeps every control', async () => {
    setPhoneViewport(true)
    const wrapper = mountEditor()

    expect(wrapper.find('thead').exists()).toBe(false)
    expect(wrapper.get('table').classes()).toContain('classes-grid')
    const counts = wrapper.findAll('[data-testid="class-holding-count"]')
    expect(counts.map((count) => count.text())).toEqual(['3 investimentos', '1 investimento'])
    expect(wrapper.findAll('input[data-testid="class-target"]')).toHaveLength(2)

    await expandButton(wrapper, 'Ações Brasil').trigger('click')

    expect(wrapper.emitted('update:expandedClassId')).toEqual([['class-brazil']])
  })

  it('counts no investments for a class not yet saved', async () => {
    setPhoneViewport(true)
    const wrapper = mountEditor()

    await wrapper.get('[data-testid="add-class"]').trigger('click')

    expect(classRow(wrapper, '').get('[data-testid="class-holding-count"]').text()).toBe(
      '0 investimentos',
    )
  })
})
