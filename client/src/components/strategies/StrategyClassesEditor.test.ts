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

function inputValue(wrapper: VueWrapper, testId: string, index = 0) {
  const input = wrapper.findAll(`input[data-testid="${testId}"]`)[index]!
  return (input.element as HTMLInputElement).value
}

function saveButton(wrapper: VueWrapper) {
  return wrapper.find('[data-testid="save-classes"]')
}

function targetInputs(wrapper: VueWrapper) {
  return wrapper.findAll('input[data-testid="class-target"]')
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
    expect((targetInputs(wrapper)[0].element as HTMLInputElement).value).toBe('60,00')
    expect(rows[0].text()).toContain('1 com meta · 2 dividem 70,00% (35,00% cada)')
    expect(rows[1].text()).toContain('Todos dividem igualmente · 100,00% cada')
    expect(wrapper.find('[data-testid="classes-sum"]').text()).toBe('Soma das metas: 100,00%')
    expect(wrapper.find('[data-testid="classes-sum-error"]').exists()).toBe(false)
    expect(saveButton(wrapper).attributes('disabled')).toBeDefined()
  })

  it('blocks saving while the targets miss 100% and shows the gap', async () => {
    const wrapper = mountEditor()

    await wrapper.find('[data-testid="add-class"]').trigger('click')
    await wrapper.findAll('input[data-testid="class-name"]')[2].setValue('Renda fixa')
    await targetInputs(wrapper)[0].setValue('50,00')

    expect(wrapper.find('[data-testid="classes-sum"]').text()).toBe(
      'Soma das metas: 90,00% · faltam 10,00 pp',
    )
    expect(wrapper.find('[data-testid="classes-sum-error"]').exists()).toBe(true)
    expect(wrapper.findAll('[data-testid="class-row"]')[2].text()).toContain(
      'Salve para adicionar investimentos',
    )
    expect(saveButton(wrapper).attributes('disabled')).toBeDefined()

    await targetInputs(wrapper)[2].setValue('10,00')
    expect(saveButton(wrapper).attributes('disabled')).toBeUndefined()
  })

  it('blocks saving a target above 100%', async () => {
    const wrapper = mountEditor()

    await wrapper.findAll('[data-testid="remove-class"]')[1].trigger('click')
    await targetInputs(wrapper)[0].setValue('100,01')

    expect(wrapper.find('[data-testid="classes-sum-error"]').exists()).toBe(true)
    expect(saveButton(wrapper).attributes('disabled')).toBeDefined()
  })

  it('saves the renamed strategy and the class list in order', async () => {
    const wrapper = mountEditor()
    const store = useStrategiesStore()

    await wrapper.find('input[data-testid="strategy-name"]').setValue('Longo prazo 2')
    await wrapper.findAll('[data-testid="remove-class"]')[1].trigger('click')
    await targetInputs(wrapper)[0].setValue('100,00')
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

    await targetInputs(wrapper)[0].setValue('70,00')
    await targetInputs(wrapper)[1].setValue('30,00')
    await saveButton(wrapper).trigger('click')
    await flushPromises()
    expect(store.rename).not.toHaveBeenCalled()

    await targetInputs(wrapper)[0].setValue('10,00')
    await wrapper.find('[data-testid="discard-classes"]').trigger('click')
    expect((targetInputs(wrapper)[0].element as HTMLInputElement).value).toBe('60,00')
  })

  it('needs every class named before saving', async () => {
    const wrapper = mountEditor()

    await wrapper.findAll('input[data-testid="class-name"]')[0].setValue(' ')
    expect(saveButton(wrapper).attributes('disabled')).toBeDefined()
  })

  it('expands and collapses a saved class and asks the parent to delete the strategy', async () => {
    const wrapper = mountEditor()

    await wrapper.findAll('[data-testid="expand-class"]')[0].trigger('click')
    expect(wrapper.emitted('update:expandedClassId')).toEqual([['class-brazil']])
    expect(wrapper.findAll('[data-testid="class-row"]')[0].classes()).toContain('is-current')

    await wrapper.findAll('[data-testid="expand-class"]')[0].trigger('click')
    expect(wrapper.emitted('update:expandedClassId')?.[1]).toEqual([null])

    await wrapper.find('[data-testid="delete-strategy"]').trigger('click')
    expect(wrapper.emitted('delete')).toHaveLength(1)
  })

  it('expands a saved class from anywhere on its row except its fields', async () => {
    const wrapper = mountEditor()

    await wrapper.findAll('[data-testid="class-row"] td')[2].trigger('click')
    expect(wrapper.emitted('update:expandedClassId')).toEqual([['class-brazil']])

    await wrapper.findAll('input[data-testid="class-name"]')[1].trigger('click')
    await targetInputs(wrapper)[1].trigger('click')
    await wrapper.findAll('[data-testid="remove-class"]')[1].trigger('click')
    expect(wrapper.emitted('update:expandedClassId')).toHaveLength(1)

    await wrapper.find('[data-testid="add-class"]').trigger('click')
    const newRow = wrapper.findAll('[data-testid="class-row"]')[1]
    expect(newRow.classes()).not.toContain('is-clickable')
    await newRow.findAll('td')[2].trigger('click')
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
    await wrapper.findAll('input[data-testid="class-name"]')[0].setValue('Ações do Brasil')
    await targetInputs(wrapper)[0].setValue('70,00')
    await targetInputs(wrapper)[1].setValue('30,00')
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
    await wrapper.findAll('input[data-testid="class-name"]')[0].setValue('Ações do Brasil')
    await saveButton(wrapper).trigger('click')
    await flushPromises()

    expect(inputValue(wrapper, 'class-name')).toBe('Ações do Brasil')
    expect(saveButton(wrapper).attributes('disabled')).toBeUndefined()
    expect(onError).toHaveBeenCalled()
  })

  it('keeps pending class edits when holding targets are saved', async () => {
    vi.mocked(strategiesApi.updateTargets).mockResolvedValue([])
    const { wrapper, store } = await mountWithRealStore()

    await wrapper.findAll('input[data-testid="class-name"]')[0].setValue('Ações do Brasil')
    await store.saveTargets('class-brazil', [])
    await flushPromises()

    expect(inputValue(wrapper, 'class-name')).toBe('Ações do Brasil')
  })

  it('follows a refreshed strategy while nothing was edited', async () => {
    const wrapper = mountEditor()
    const [first, ...others] = strategy().classes

    await wrapper.setProps({
      strategy: strategy({ classes: [{ ...first!, name: 'Ações do Brasil' }, ...others] }),
    })

    expect(inputValue(wrapper, 'class-name')).toBe('Ações do Brasil')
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
    await targetInputs(wrapper)[0].setValue('100,00')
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
    expect(targetInputs(wrapper)).toHaveLength(2)

    await wrapper.findAll('[data-testid="expand-class"]')[0].trigger('click')

    expect(wrapper.emitted('update:expandedClassId')).toEqual([['class-brazil']])
  })

  it('counts no investments for a class not yet saved', async () => {
    setPhoneViewport(true)
    const wrapper = mountEditor()

    await wrapper.get('[data-testid="add-class"]').trigger('click')

    const counts = wrapper.findAll('[data-testid="class-holding-count"]')
    expect(counts[counts.length - 1].text()).toBe('0 investimentos')
  })
})
