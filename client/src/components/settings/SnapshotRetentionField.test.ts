import { afterEach, describe, expect, it, vi } from 'vitest'
import { mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import SnapshotRetentionField from './SnapshotRetentionField.vue'
import { useConfigurationsStore } from '@/stores/configurations'

let activeWrapper: VueWrapper | undefined

function flushPromises() {
  return new Promise((resolve) => setTimeout(resolve, 0))
}

async function mountField(storedValue?: string, disabled = false) {
  const wrapper = mount(SnapshotRetentionField, {
    props: { disabled },
    global: { plugins: [createTestingPinia()] },
    attachTo: document.body,
  })
  activeWrapper = wrapper
  const configurationsStore = useConfigurationsStore()
  configurationsStore.values = storedValue ? { snapshot_retention: storedValue } : {}
  await flushPromises()
  return { wrapper, configurationsStore }
}

function select(wrapper: VueWrapper) {
  return wrapper.get<HTMLSelectElement>('select')
}

async function choose(wrapper: VueWrapper, value: string) {
  await select(wrapper).setValue(value)
  await flushPromises()
}

function dialog() {
  return document.body.querySelector('.dialog')
}

async function answerDialog(label: string) {
  Array.from(document.body.querySelectorAll<HTMLButtonElement>('.dialog button'))
    .find((button) => button.textContent?.trim() === label)!
    .click()
  await flushPromises()
}

describe('SnapshotRetentionField', () => {
  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('offers the four limits and explains what is deleted', async () => {
    const { wrapper } = await mountField('FOREVER')

    expect(wrapper.findAll('option').map((option) => option.text())).toEqual([
      '2 meses',
      '6 meses',
      '1 ano',
      'Para sempre',
    ])
    expect(wrapper.text()).toContain('Manter o histórico diário por')
    expect(wrapper.text()).toContain(
      'Todo mês, os registros diários mais antigos são apagados. O último valor de cada mês é mantido.',
    )
  })

  it.each(['TWO_MONTHS', 'SIX_MONTHS', 'ONE_YEAR', 'FOREVER'])(
    'shows the stored limit %s',
    async (storedValue) => {
      const { wrapper } = await mountField(storedValue)

      expect(select(wrapper).element.value).toBe(storedValue)
    },
  )

  it.each([undefined, 'ONE_WEEK'])(
    'shows "Para sempre" when the stored value is %s, as the server reads it',
    async (storedValue) => {
      const { wrapper } = await mountField(storedValue)

      expect(select(wrapper).element.value).toBe('FOREVER')
    },
  )

  it.each([
    ['TWO_MONTHS', 'SIX_MONTHS'],
    ['SIX_MONTHS', 'ONE_YEAR'],
    ['ONE_YEAR', 'FOREVER'],
  ])('saves the longer limit from %s to %s without asking', async (storedValue, chosenValue) => {
    const { wrapper, configurationsStore } = await mountField(storedValue)

    await choose(wrapper, chosenValue)

    expect(dialog()).toBeNull()
    expect(configurationsStore.updateConfiguration).toHaveBeenCalledExactlyOnceWith(
      'snapshot_retention',
      chosenValue,
    )
    expect(document.body.textContent).toContain('Histórico diário atualizado.')
  })

  it.each([
    ['FOREVER', 'ONE_YEAR', '1 ano'],
    ['ONE_YEAR', 'SIX_MONTHS', '6 meses'],
    ['SIX_MONTHS', 'TWO_MONTHS', '2 meses'],
  ])(
    'asks before shortening from %s to %s, and saves only once confirmed',
    async (storedValue, chosenValue, label) => {
      const { wrapper, configurationsStore } = await mountField(storedValue)

      await choose(wrapper, chosenValue)

      expect(dialog()?.textContent).toContain(
        `Os registros diários com mais de ${label} serão apagados no dia 1º do próximo mês e não poderão ser recuperados.`,
      )
      expect(configurationsStore.updateConfiguration).not.toHaveBeenCalled()

      await answerDialog('Reduzir')

      expect(configurationsStore.updateConfiguration).toHaveBeenCalledExactlyOnceWith(
        'snapshot_retention',
        chosenValue,
      )
    },
  )

  it('goes back to the stored limit when the confirmation is cancelled', async () => {
    const { wrapper, configurationsStore } = await mountField('ONE_YEAR')

    await choose(wrapper, 'TWO_MONTHS')
    await answerDialog('Cancelar')

    expect(select(wrapper).element.value).toBe('ONE_YEAR')
    expect(configurationsStore.updateConfiguration).not.toHaveBeenCalled()
  })

  it('goes back to the stored limit when saving fails', async () => {
    const { wrapper, configurationsStore } = await mountField('ONE_YEAR')
    vi.mocked(configurationsStore.updateConfiguration).mockRejectedValue(new Error('500'))

    await choose(wrapper, 'FOREVER')

    expect(select(wrapper).element.value).toBe('ONE_YEAR')
    expect(document.body.textContent).not.toContain('Histórico diário atualizado.')
  })

  it('is disabled when asked to be', async () => {
    const { wrapper } = await mountField('SIX_MONTHS', true)

    expect(select(wrapper).element.disabled).toBe(true)
  })
})
