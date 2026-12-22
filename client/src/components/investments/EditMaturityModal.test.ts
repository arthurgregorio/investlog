import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import EditMaturityModal from './EditMaturityModal.vue'
import DateInput from '@/components/ui/DateInput.vue'
import { holdingsApi } from '@/api/holdings'

vi.mock('@/api/holdings', () => ({
  holdingsApi: { updateFundMaturityDate: vi.fn() },
}))

const toastOpen = vi.fn()

vi.mock('buefy', async (importOriginal) => ({
  ...(await importOriginal<typeof import('buefy')>()),
  useToast: () => ({ open: toastOpen }),
}))

let activeWrapper: VueWrapper | undefined

function mountModal(initialMaturityDate: string | null) {
  activeWrapper = mount(EditMaturityModal, {
    props: {
      holdingId: 'holding-2',
      walletId: 'wallet-2',
      holdingName: 'LCA 96% CDI',
      walletName: 'Renda Fixa',
      initialMaturityDate,
    },
    attachTo: document.body,
  })
  return activeWrapper
}

function submitButton(wrapper: VueWrapper) {
  return wrapper.get('[data-testid="edit-maturity-submit"]')
}

function removeButton(wrapper: VueWrapper) {
  return wrapper.get('[data-testid="edit-maturity-remove"]')
}

async function pick(wrapper: VueWrapper, date: Date) {
  wrapper.findComponent(DateInput).vm.$emit('update:modelValue', date)
  await flushPromises()
}

describe('EditMaturityModal', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('opens on the current date with nothing to save', () => {
    const wrapper = mountModal('2027-01-15')

    expect(wrapper.text()).toContain('LCA 96% CDI · Renda Fixa')
    expect(wrapper.get('input').element.value).toBe('15/01/2027')
    expect(submitButton(wrapper).attributes('disabled')).toBeDefined()
    expect(wrapper.find('.help').exists()).toBe(false)
  })

  it('only empties the field on Remover data and explains what that means', async () => {
    const wrapper = mountModal('2027-01-15')

    await removeButton(wrapper).trigger('click')

    expect(wrapper.get('input').element.value).toBe('')
    expect(wrapper.get('.help').text()).toContain('Sem vencimento')
    expect(submitButton(wrapper).attributes('disabled')).toBeUndefined()
    expect(holdingsApi.updateFundMaturityDate).not.toHaveBeenCalled()
  })

  it('has nothing to remove or save on a fund without a date', () => {
    const wrapper = mountModal(null)

    expect(removeButton(wrapper).attributes('disabled')).toBeDefined()
    expect(submitButton(wrapper).attributes('disabled')).toBeDefined()
  })

  it('saves a new date and closes', async () => {
    vi.mocked(holdingsApi.updateFundMaturityDate).mockResolvedValue({} as never)
    const wrapper = mountModal(null)

    await pick(wrapper, new Date(2029, 4, 18))
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    expect(holdingsApi.updateFundMaturityDate).toHaveBeenCalledWith(
      'wallet-2',
      'holding-2',
      '2029-05-18',
    )
    expect(wrapper.emitted('updated')).toHaveLength(1)
    expect(wrapper.emitted('close')).toHaveLength(1)
    expect(toastOpen).toHaveBeenCalledWith(expect.objectContaining({ type: 'is-success' }))
  })

  it('stays open when the save fails', async () => {
    vi.mocked(holdingsApi.updateFundMaturityDate).mockRejectedValue(new Error('offline'))
    const wrapper = mountModal(null)
    wrapper.vm.$.appContext.config.errorHandler = () => {}

    await pick(wrapper, new Date(2029, 4, 18))
    await submitButton(wrapper).trigger('click')
    await flushPromises()

    expect(wrapper.emitted('close')).toBeUndefined()
    expect(submitButton(wrapper).attributes('disabled')).toBeUndefined()
  })
})
