import { invalidateConvertedAmounts, invalidatePortfolio } from '@/stores/invalidatePortfolio'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import StrategiesView from './StrategiesView.vue'
import { strategiesApi } from '@/api/strategies'
import { useGoalsStore } from '@/stores/goals'
import { useStrategiesStore } from '@/stores/strategies'
import {
  classHolding,
  defaultStrategy,
  strategy,
  strategyAllocation,
} from '@/test/strategyFixtures'
import type { Strategy, StrategyAllocation } from '@/types'

vi.mock('@/api/strategies', () => ({
  strategiesApi: { findClassHoldings: vi.fn(), findAllocation: vi.fn() },
}))

let activeWrapper: VueWrapper | undefined
let router: Router

async function mountView(
  strategies: Strategy[] = [strategy(), defaultStrategy()],
  query: Record<string, string> = {},
) {
  router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/strategies', name: 'strategies', component: StrategiesView },
      { path: '/strategies/:id/plan', name: 'strategy-plan', component: { template: '<div />' } },
    ],
  })
  await router.push({ name: 'strategies', query })
  const pinia = createTestingPinia({ initialState: { strategies: { strategies } } })
  activeWrapper = mount(StrategiesView, {
    global: { plugins: [pinia, router] },
    attachTo: document.body,
  })
  await flushPromises()
  return activeWrapper
}

function railOption(wrapper: VueWrapper, strategyId: string) {
  return wrapper.find(`[data-testid="strategy-${strategyId}"]`)
}

function oneClassAllocation(strategyId: string) {
  const allocation = strategyAllocation({ strategyId })
  return { ...allocation, classes: allocation.classes.slice(0, 1) }
}

function tabItem(wrapper: VueWrapper, label: string) {
  return wrapper.findAll('[role="presentation"]').find((item) => item.text().includes(label))!
}

async function openClassesTab(wrapper: VueWrapper) {
  const tab = wrapper
    .findAll('[role="tab"]')
    .find((link) => link.text().includes('Classes e metas'))
  await tab!.trigger('click')
  await flushPromises()
}

beforeEach(() => {
  vi.mocked(strategiesApi.findClassHoldings).mockResolvedValue([classHolding()])
  vi.mocked(strategiesApi.findAllocation).mockResolvedValue(strategyAllocation())
})

afterEach(() => {
  activeWrapper?.unmount()
  activeWrapper = undefined
})

describe('StrategiesView', () => {
  it('opens the goal tab asked for in the address, only the first time', async () => {
    const other = strategy({ id: 'strategy-short', name: 'Curto prazo' })
    const wrapper = await mountView([strategy(), other, defaultStrategy()], {
      strategy: 'strategy-long',
      tab: 'goal',
    })

    expect(tabItem(wrapper, 'Objetivo').text()).toBe('Objetivo')
    expect(tabItem(wrapper, 'Objetivo').classes()).toContain('is-active')
    expect(useGoalsStore().load).toHaveBeenCalledWith('strategy-long')
    expect(wrapper.find('[data-testid="kpi-largest-drift"]').exists()).toBe(false)

    await railOption(wrapper, 'strategy-short').trigger('change')
    await flushPromises()
    await railOption(wrapper, 'strategy-long').trigger('change')
    await flushPromises()

    expect(tabItem(wrapper, 'Alocação').text()).toBe('Alocação')
    expect(tabItem(wrapper, 'Alocação').classes()).toContain('is-active')
  })

  it('reloads the rail goals when the holdings change, on any tab', async () => {
    const wrapper = await mountView()
    expect(useGoalsStore().loadList).toHaveBeenCalledTimes(1)

    useStrategiesStore().strategies = [strategy({ holdingCount: 9 }), defaultStrategy()]
    await flushPromises()

    expect(tabItem(wrapper, 'Alocação').text()).toBe('Alocação')
    expect(tabItem(wrapper, 'Alocação').classes()).toContain('is-active')
    expect(useGoalsStore().loadList).toHaveBeenCalledTimes(2)
  })

  it('has no goal tab to open on the default strategy', async () => {
    const wrapper = await mountView([strategy(), defaultStrategy()], {
      strategy: defaultStrategy().id,
      tab: 'goal',
    })

    expect(tabItem(wrapper, 'Classes e metas').classes()).toContain('is-active')
    const goalTab = tabItem(wrapper, 'Objetivo')
    expect(goalTab.classes()).toContain('is-disabled')
    expect(goalTab.find('[title="Sem objetivo"]').exists()).toBe(true)
    expect(useGoalsStore().load).not.toHaveBeenCalled()
  })

  it('opens on the first strategy with its allocation, KPIs and Não definida notice', async () => {
    const wrapper = await mountView()

    expect(useStrategiesStore().revalidate).toHaveBeenCalled()
    expect(strategiesApi.findAllocation).toHaveBeenCalledWith('strategy-long')
    expect(wrapper.find('[data-testid="page-description"]').text()).toBe(
      'Longo prazo · 4 investimentos',
    )
    expect(tabItem(wrapper, 'Alocação').classes()).toContain('is-active')
    expect(wrapper.findAll('[data-testid="allocation-class-row"]')).toHaveLength(2)
    expect(wrapper.find('[data-testid="unassigned-notice"]').text()).toContain(
      '2 investimentos ainda estão em Sem estratégia · Não definida',
    )
    expect(wrapper.find('[data-testid="kpi-largest-drift"]').text()).toBe('−10,0 pp')
  })

  it('opens a class detail below the tabs from the allocation table', async () => {
    const wrapper = await mountView()

    await wrapper.get('[aria-label="Investimentos de Ações Brasil"]').trigger('click')

    expect(wrapper.find('[data-testid="class-allocation-detail"]').exists()).toBe(true)
    expect(wrapper.findAll('[data-testid="allocation-holding-row"]')).toHaveLength(3)
  })

  it('opens the Não definida distribution from the allocation notice', async () => {
    const wrapper = await mountView()

    await wrapper.find('[data-testid="notice-distribute"]').trigger('click')
    await flushPromises()

    expect(
      document.querySelector<HTMLSelectElement>('select[data-testid="origin-class"]')?.value,
    ).toBe('class-undefined')

    const cancel = [
      ...document.querySelectorAll<HTMLButtonElement>('[data-testid="modal-card"] button'),
    ].find((button) => button.textContent?.trim() === 'Cancelar')
    cancel!.click()
    await flushPromises()
    expect(document.querySelector('select[data-testid="origin-class"]')).toBeNull()
  })

  it('opens the holding targets of an expanded class on the Classes e metas tab', async () => {
    const wrapper = await mountView()

    await openClassesTab(wrapper)
    await wrapper.get('[aria-label="Metas dos investimentos de Ações Brasil"]').trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-testid="class-holding-targets"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="unassigned-notice"]').exists()).toBe(false)
    expect(strategiesApi.findClassHoldings).toHaveBeenCalledWith('class-brazil', {
      inlineErrorStatuses: 'any',
    })
  })

  it('goes to the planner of the selected strategy', async () => {
    const wrapper = await mountView()

    await wrapper.find('[data-testid="plan-contribution"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.name).toBe('strategy-plan')
    expect(router.currentRoute.value.params.id).toBe('strategy-long')
  })

  it('selects the strategy named in the query', async () => {
    vi.mocked(strategiesApi.findAllocation).mockResolvedValue(
      strategyAllocation({ strategyId: 'strategy-retirement' }),
    )
    const wrapper = await mountView(
      [
        strategy(),
        strategy({ id: 'strategy-retirement', name: 'Aposentadoria' }),
        defaultStrategy(),
      ],
      { strategy: 'strategy-retirement' },
    )

    expect(wrapper.find('[data-testid="page-description"]').text()).toBe(
      'Aposentadoria · 4 investimentos',
    )
    expect(wrapper.findAll('[data-testid="allocation-class-row"]')).toHaveLength(2)
  })

  it('shows the locked default strategy with Não definida and no allocation', async () => {
    const wrapper = await mountView()

    await railOption(wrapper, 'strategy-default').trigger('change')
    await flushPromises()

    expect(wrapper.find('[data-testid="default-strategy-notice"]').exists()).toBe(true)
    expect(tabItem(wrapper, 'Alocação').classes()).toContain('is-disabled')
    expect(tabItem(wrapper, 'Classes e metas').classes()).toContain('is-active')
    expect(wrapper.find('[data-testid="plan-contribution"]').attributes('disabled')).toBeDefined()
    expect(wrapper.findAll('[data-testid="undefined-holding"]')).toHaveLength(1)

    await wrapper.find('[data-testid="distribute-holdings"]').trigger('click')
    await flushPromises()
    expect(document.querySelector('select[data-testid="origin-class"]')).not.toBeNull()
  })

  it('ignores an allocation that arrives after the selection moved on', async () => {
    let answerFirst: (allocation: StrategyAllocation) => void = () => {}
    vi.mocked(strategiesApi.findAllocation)
      .mockReturnValueOnce(new Promise((resolve) => (answerFirst = resolve)))
      .mockResolvedValue(oneClassAllocation('strategy-other'))
    const wrapper = await mountView([strategy(), strategy({ id: 'strategy-other' })])

    await railOption(wrapper, 'strategy-other').trigger('click')
    await flushPromises()
    answerFirst(strategyAllocation())
    await flushPromises()

    expect(wrapper.findAll('[data-testid="allocation-class-row"]')).toHaveLength(1)
  })

  it('ignores an older failure that arrives after a newer answer', async () => {
    const wrapper = await mountView()
    useStrategiesStore().loaded = true
    let failOlder: (reason: Error) => void = () => {}
    vi.mocked(strategiesApi.findAllocation)
      .mockReturnValueOnce(new Promise((_resolve, reject) => (failOlder = reject)))
      .mockResolvedValueOnce(oneClassAllocation('strategy-long'))

    invalidateConvertedAmounts()
    invalidateConvertedAmounts()
    await flushPromises()
    failOlder(new Error('500'))
    await flushPromises()

    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(false)
    expect(wrapper.findAll('[data-testid="allocation-class-row"]')).toHaveLength(1)
  })

  it('keeps the newest allocation when an older answer arrives last', async () => {
    const wrapper = await mountView()
    useStrategiesStore().loaded = true
    let answerOlder: (allocation: StrategyAllocation) => void = () => {}
    vi.mocked(strategiesApi.findAllocation)
      .mockReturnValueOnce(new Promise((resolve) => (answerOlder = resolve)))
      .mockResolvedValueOnce(oneClassAllocation('strategy-long'))

    invalidateConvertedAmounts()
    invalidateConvertedAmounts()
    await flushPromises()
    answerOlder(strategyAllocation())
    await flushPromises()

    expect(wrapper.findAll('[data-testid="allocation-class-row"]')).toHaveLength(1)
  })

  it('creates a strategy and selects it', async () => {
    const wrapper = await mountView()
    const store = useStrategiesStore()
    const created = strategy({
      id: 'strategy-new',
      name: 'Aposentadoria',
      holdingCount: 0,
      classes: [],
    })
    vi.mocked(store.create).mockImplementation(async () => {
      store.strategies = [store.strategies[0], created, store.strategies[1]]
      return created
    })

    await wrapper.find('[data-testid="new-strategy"]').trigger('click')
    const input = document.querySelector<HTMLInputElement>(
      'input[data-testid="new-strategy-name"]',
    )!
    input.value = 'Aposentadoria'
    input.dispatchEvent(new Event('input'))
    await flushPromises()
    document.querySelector<HTMLButtonElement>('[data-testid="create-strategy"]')!.click()
    await flushPromises()

    expect(wrapper.find('[data-testid="page-description"]').text()).toBe(
      'Aposentadoria · 0 investimentos',
    )
  })

  it('confirms before deleting a strategy and falls back to the next one', async () => {
    const wrapper = await mountView()
    const store = useStrategiesStore()
    vi.mocked(store.remove).mockImplementation(async () => {
      store.strategies = [defaultStrategy()]
    })

    await openClassesTab(wrapper)
    await wrapper.find('[data-testid="delete-strategy"]').trigger('click')
    await flushPromises()
    expect(document.body.textContent).toContain('voltam para Sem estratégia · Não definida')

    const confirmButton = [...document.querySelectorAll<HTMLButtonElement>('.dialog button')].find(
      (button) => button.textContent?.trim() === 'Excluir estratégia',
    )
    confirmButton!.click()
    await flushPromises()

    expect(store.remove).toHaveBeenCalledWith('strategy-long')
    expect(wrapper.find('[data-testid="page-description"]').text()).toBe(
      'Sem estratégia · 2 investimentos',
    )
  })

  it('names a single holding in the singular', async () => {
    const wrapper = await mountView([strategy({ holdingCount: 1 }), defaultStrategy()])

    expect(wrapper.find('[data-testid="page-description"]').text()).toBe(
      'Longo prazo · 1 investimento',
    )
    await openClassesTab(wrapper)
    await wrapper.find('[data-testid="delete-strategy"]').trigger('click')
    await flushPromises()
    expect(document.body.textContent).toContain('1 investimento dela volta para Sem estratégia')
  })

  it('shows nothing to select before any strategy loads', async () => {
    const wrapper = await mountView([])

    expect(wrapper.find('[data-testid="page-description"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="investments-main"]').exists()).toBe(false)
  })

  it('reloads only the allocation when the strategies are still current', async () => {
    await mountView()
    useStrategiesStore().loaded = true
    vi.mocked(strategiesApi.findAllocation).mockClear()

    invalidatePortfolio()
    await flushPromises()

    expect(strategiesApi.findAllocation).toHaveBeenCalledExactlyOnceWith('strategy-long')
    expect(useStrategiesStore().load).not.toHaveBeenCalled()
  })

  it('reloads the strategies after a change to the portfolio', async () => {
    await mountView()

    invalidatePortfolio()
    await flushPromises()

    expect(useStrategiesStore().load).toHaveBeenCalledOnce()
  })
})

describe('StrategiesView load failure', () => {
  it('shows the error in place of the strategies and retries', async () => {
    const wrapper = await mountView([])
    const strategiesStore = useStrategiesStore()
    strategiesStore.error = new Error('500')
    await flushPromises()
    vi.mocked(strategiesStore.load).mockClear()

    expect(wrapper.find('[data-testid="investments-body"]').exists()).toBe(false)
    await wrapper.get('[data-testid="load-error"] button').trigger('click')

    expect(strategiesStore.load).toHaveBeenCalledOnce()
  })

  it('keeps what is typed in the classes when a later reload of the strategies fails', async () => {
    const wrapper = await mountView()
    await openClassesTab(wrapper)
    const name = () => wrapper.get<HTMLInputElement>('input[data-testid="strategy-name"]')
    await name().setValue('Meu nome novo')

    useStrategiesStore().error = new Error('500')
    await flushPromises()

    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(true)
    expect(name().element.value).toBe('Meu nome novo')
  })

  it('shows the error in place of the spinner when the allocation fails, and retries', async () => {
    vi.mocked(strategiesApi.findAllocation).mockReset()
    vi.mocked(strategiesApi.findAllocation).mockRejectedValue(new Error('500'))
    const wrapper = await mountView()
    const strategiesStore = useStrategiesStore()
    strategiesStore.strategies = [strategy(), defaultStrategy()]
    await flushPromises()

    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(true)
    vi.mocked(strategiesApi.findAllocation).mockClear()
    await wrapper.get('[data-testid="load-error"] button').trigger('click')
    await flushPromises()

    expect(strategiesApi.findAllocation).toHaveBeenCalledOnce()
    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(true)
  })
})
