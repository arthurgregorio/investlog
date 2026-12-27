import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import FundAttributeFields from './FundAttributeFields.vue'
import { holdingsApi } from '@/api/holdings'

vi.mock('@/api/holdings', () => ({ holdingsApi: { getIssuers: vi.fn() } }))

let activeWrapper: VueWrapper | undefined

async function mountFields(issuer = '') {
  activeWrapper = mount(FundAttributeFields, {
    props: { issuer, liquidity: '' as const, fgcCoverage: '' as const },
    attachTo: document.body,
  })
  await flushPromises()
  return activeWrapper
}

function suggestionsOf(wrapper: VueWrapper) {
  return wrapper.findAll('a.dropdown-item').map((item) => item.text())
}

describe('FundAttributeFields', () => {
  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('suggests the known issuers that contain what was typed, ignoring case', async () => {
    vi.mocked(holdingsApi.getIssuers).mockResolvedValue(['Banco Aurora', 'Banco Serrano', 'Copasa'])

    const wrapper = await mountFields('banco')

    expect(suggestionsOf(wrapper)).toEqual(['Banco Aurora', 'Banco Serrano'])
  })

  it('leaves out an issuer that is already typed in full', async () => {
    vi.mocked(holdingsApi.getIssuers).mockResolvedValue(['Copasa'])

    const wrapper = await mountFields('Copasa')

    expect(suggestionsOf(wrapper)).toEqual([])
  })

  it('ties the issuer label to the input and stays usable when the list fails', async () => {
    vi.mocked(holdingsApi.getIssuers).mockRejectedValue(new Error('offline'))

    const wrapper = await mountFields()

    const issuerLabel = wrapper
      .findAll('label')
      .find((label) => label.text().startsWith('Emissor (opcional)'))!
    const target = document.getElementById(issuerLabel.attributes('for') ?? '')
    expect(target?.tagName).toBe('INPUT')
    expect(suggestionsOf(wrapper)).toEqual([])
  })
})
