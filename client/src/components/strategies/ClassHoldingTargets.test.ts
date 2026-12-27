import { invalidatePortfolio } from '@/stores/invalidatePortfolio'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import ClassHoldingTargets from './ClassHoldingTargets.vue'
import { strategiesApi } from '@/api/strategies'
import { useStrategiesStore } from '@/stores/strategies'
import { classHolding, strategyClass } from '@/test/strategyFixtures'
import { setPhoneViewport } from '@/test/viewport'

vi.mock('@/api/strategies', () => ({ strategiesApi: { findClassHoldings: vi.fn() } }))

const HOLDINGS = [
  classHolding(),
  classHolding({
    id: 'holding-vale3',
    ticker: 'VALE3',
    name: 'Vale ON',
    targetPercentage: null,
    effectiveTargetPercentage: 35,
  }),
  classHolding({
    id: 'holding-fund',
    kind: 'FUNDS',
    ticker: null,
    name: 'BB Renda Fixa',
    segmentLabel: null,
    typeLabel: 'Fundo de Renda Fixa',
    frozen: true,
    targetPercentage: null,
    effectiveTargetPercentage: 35,
  }),
]

let activeWrapper: VueWrapper | undefined

async function mountTargets() {
  const pinia = createTestingPinia()
  activeWrapper = mount(ClassHoldingTargets, {
    props: { strategyClass: strategyClass() },
    global: { plugins: [pinia] },
    attachTo: document.body,
  })
  await flushPromises()
  return activeWrapper
}

function targetInputs(wrapper: VueWrapper) {
  return wrapper.findAll('input[data-testid="holding-target"]')
}

function rows(wrapper: VueWrapper) {
  return wrapper.findAll('[data-testid="holding-target-row"]')
}

function saveButton(wrapper: VueWrapper) {
  return wrapper.find('[data-testid="save-targets"]')
}

beforeEach(() => {
  vi.mocked(strategiesApi.findClassHoldings).mockResolvedValue(HOLDINGS)
})

afterEach(() => {
  activeWrapper?.unmount()
  activeWrapper = undefined
})

describe('ClassHoldingTargets', () => {
  it('shows typed targets, the blank share as placeholder and each target in the strategy', async () => {
    const wrapper = await mountTargets()

    expect(strategiesApi.findClassHoldings).toHaveBeenCalledWith('class-brazil', {
      inlineErrorStatuses: 'any',
    })
    expect(wrapper.text()).toContain('Metas dos investimentos · Ações Brasil')
    expect(wrapper.text()).toContain(
      'Meta da classe: 60,00% da estratégia · 1 de 3 com meta digitada',
    )
    expect(wrapper.find('[data-testid="holding-targets-sum"]').text()).toBe(
      'Digitado: 30,00% · 2 em branco dividem 70,00%',
    )
    expect((targetInputs(wrapper)[0].element as HTMLInputElement).value).toBe('30,00')
    expect(targetInputs(wrapper)[1].attributes('placeholder')).toBe('35,00')
    expect(rows(wrapper)[0].text()).toContain('18,00%')
    expect(rows(wrapper)[1].text()).toContain('do restante')
    expect(rows(wrapper)[1].text()).toContain('21,00%')
    expect(rows(wrapper)[2].classes()).toContain('is-frozen')
    expect(rows(wrapper)[2].text()).toContain('Fundo de investimento')
    expect(rows(wrapper)[2].text()).toContain('Fundo de Renda Fixa')
    expect(saveButton(wrapper).attributes('disabled')).toBeDefined()
  })

  it('blocks saving when the typed targets pass 100%', async () => {
    const wrapper = await mountTargets()

    await targetInputs(wrapper)[1].setValue('80,00')

    expect(wrapper.find('[data-testid="holding-targets-sum"]').text()).toBe(
      'Digitado: 110,00% · passa 10,00%',
    )
    expect(wrapper.find('[data-testid="holding-targets-error"]').text()).toBe(
      'As metas digitadas passam de 100% da classe.',
    )
    expect(saveButton(wrapper).attributes('disabled')).toBeDefined()
  })

  it('needs a fully typed class to add up to 100%', async () => {
    const wrapper = await mountTargets()

    await targetInputs(wrapper)[1].setValue('30,00')
    await targetInputs(wrapper)[2].setValue('30,00')

    expect(wrapper.find('[data-testid="holding-targets-sum"]').text()).toBe('Digitado: 90,00%')
    expect(wrapper.find('[data-testid="holding-targets-error"]').text()).toContain(
      'precisam somar 100% da classe',
    )

    await targetInputs(wrapper)[2].setValue('40,00')
    expect(saveButton(wrapper).attributes('disabled')).toBeUndefined()
  })

  it('saves every holding with its typed target or none, and discards a draft', async () => {
    const wrapper = await mountTargets()
    const store = useStrategiesStore()
    vi.mocked(store.saveTargets).mockResolvedValue(HOLDINGS)

    await targetInputs(wrapper)[0].setValue('')
    await wrapper.find('[data-testid="discard-targets"]').trigger('click')
    expect((targetInputs(wrapper)[0].element as HTMLInputElement).value).toBe('30,00')

    await targetInputs(wrapper)[1].setValue('20,00')
    await saveButton(wrapper).trigger('click')
    await flushPromises()

    expect(store.saveTargets).toHaveBeenCalledWith('class-brazil', [
      { kind: 'STOCKS', holdingId: 'holding-petr4', targetPercentage: 30 },
      { kind: 'STOCKS', holdingId: 'holding-vale3', targetPercentage: 20 },
      { kind: 'FUNDS', holdingId: 'holding-fund', targetPercentage: null },
    ])
    expect(saveButton(wrapper).attributes('disabled')).toBeDefined()
  })

  it('shows a compact card with no checks or buttons for an empty class, and reloads for another class', async () => {
    vi.mocked(strategiesApi.findClassHoldings).mockResolvedValue([])
    const wrapper = await mountTargets()

    expect(wrapper.find('[data-testid="class-holdings-empty"]').exists()).toBe(true)
    expect(wrapper.find('.sub-caption').text()).toBe('Meta da classe: 60,00% da estratégia')
    expect(wrapper.find('[data-testid="holding-targets-sum"]').exists()).toBe(false)
    expect(wrapper.find('progress').exists()).toBe(false)
    expect(wrapper.find('[data-testid="holding-targets-error"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="save-targets"]').exists()).toBe(false)
    expect(wrapper.find('.inv-table').exists()).toBe(false)

    await wrapper.setProps({
      strategyClass: strategyClass({ id: 'class-abroad', targetPercentage: null }),
    })
    await flushPromises()
    expect(strategiesApi.findClassHoldings).toHaveBeenLastCalledWith('class-abroad', {
      inlineErrorStatuses: 'any',
    })
    expect(wrapper.text()).toContain('Meta da classe: 0,00% da estratégia')
  })

  it('reloads its holdings after a change to the portfolio, unless a target is being typed', async () => {
    const wrapper = await mountTargets()
    vi.mocked(strategiesApi.findClassHoldings).mockClear()

    invalidatePortfolio()
    await flushPromises()
    expect(strategiesApi.findClassHoldings).toHaveBeenCalledExactlyOnceWith('class-brazil', {
      inlineErrorStatuses: 'any',
    })

    await targetInputs(wrapper)[1].setValue('10')
    invalidatePortfolio()
    await flushPromises()

    expect(strategiesApi.findClassHoldings).toHaveBeenCalledOnce()
    expect((targetInputs(wrapper)[1].element as HTMLInputElement).value).toContain('10')
  })
})

describe('ClassHoldingTargets load failure', () => {
  it('keeps the holdings and what is typed through a failed reload and its retry', async () => {
    vi.mocked(strategiesApi.findClassHoldings).mockReset()
    vi.mocked(strategiesApi.findClassHoldings)
      .mockResolvedValueOnce(HOLDINGS)
      .mockRejectedValueOnce(new Error('500'))
      .mockResolvedValue([{ ...HOLDINGS[0]!, targetPercentage: 40 }, ...HOLDINGS.slice(1)])
    const wrapper = await mountTargets()
    const typed = (index: number) =>
      (targetInputs(wrapper)[index]!.element as HTMLInputElement).value

    invalidatePortfolio()
    await flushPromises()

    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(true)
    expect(rows(wrapper)).toHaveLength(3)

    await targetInputs(wrapper)[1]!.setValue('12,00')
    await wrapper.get('[data-testid="load-error"] button').trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(false)
    expect(typed(0)).toBe('40,00')
    expect(typed(1)).toBe('12,00')
  })

  it('shows the error in place of the empty note and retries', async () => {
    vi.mocked(strategiesApi.findClassHoldings).mockReset()
    vi.mocked(strategiesApi.findClassHoldings)
      .mockRejectedValueOnce(new Error('500'))
      .mockResolvedValue([])
    const wrapper = await mountTargets()

    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="class-holdings-empty"]').exists()).toBe(false)
    await wrapper.get('[data-testid="load-error"] button').trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-testid="class-holdings-empty"]').exists()).toBe(true)
  })
})

describe('ClassHoldingTargets on a phone', () => {
  it('stacks each holding beside its target field', async () => {
    setPhoneViewport(true)
    const wrapper = await mountTargets()

    expect(wrapper.find('thead').exists()).toBe(false)
    const [typed, blank] = rows(wrapper)
    expect(typed.findAll('td')).toHaveLength(2)
    expect(typed.text()).toContain('Na classe 30,00%')
    expect(typed.text()).not.toContain('do restante')
    expect(typed.text()).toContain('Na estratégia 18,00%')
    expect(typed.text()).toContain('Meta digitada')
    expect(blank.text()).toContain('Na classe 35,00%')
    expect(blank.text()).toContain('do restante')

    await targetInputs(wrapper)[1].setValue('5000')

    expect(rows(wrapper)[1].text()).toContain('Na classe 50,00%')
    expect(rows(wrapper)[1].text()).not.toContain('do restante')
    expect(saveButton(wrapper).attributes('disabled')).toBeUndefined()
  })
})
