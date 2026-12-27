import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import TotpEnrollStep from './TotpEnrollStep.vue'

const toastOpen = vi.hoisted(() => vi.fn())
vi.mock('buefy', async (importOriginal) => ({
  ...(await importOriginal<typeof import('buefy')>()),
  useToast: () => ({ open: toastOpen }),
}))

const SECRET_KEY = 'JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP'

function mountStep(props: { submitting?: boolean; invalid?: boolean } = {}) {
  return mount(TotpEnrollStep, {
    props: {
      submitting: false,
      qrCodeDataUri: 'data:image/png;base64,abc',
      secretKey: SECRET_KEY,
      ...props,
    },
  })
}

function buttonByText(wrapper: ReturnType<typeof mountStep>, text: string) {
  return wrapper.findAll('button').find((button) => button.text() === text)!
}

async function revealSecretKey(wrapper: ReturnType<typeof mountStep>) {
  await buttonByText(wrapper, 'Não consigo ler o código').trigger('click')
}

afterEach(() => {
  vi.unstubAllGlobals()
  toastOpen.mockClear()
})

describe('TotpEnrollStep', () => {
  it('renders the enrollment QR code it is given', () => {
    const wrapper = mountStep()

    const qrImage = wrapper.find('img[data-testid="totp-qr"]')
    expect(qrImage.exists()).toBe(true)
    expect(qrImage.attributes('src')).toBe('data:image/png;base64,abc')
  })

  it('submits nothing when the sixth digit is entered', async () => {
    const wrapper = mountStep()

    await wrapper.find('input[maxlength="6"]').setValue('123456')

    expect(wrapper.emitted('submit')).toBeUndefined()
  })

  it('emits the typed code when the button is clicked', async () => {
    const wrapper = mountStep()

    await wrapper.find('input[maxlength="6"]').setValue('123456')
    await wrapper.find('form').trigger('submit.prevent')

    expect(wrapper.emitted('submit')?.slice(-1)[0]).toEqual(['123456'])
  })

  it('shows "Verificando…" and disables the code while submitting', () => {
    const wrapper = mountStep({ submitting: true })

    expect(wrapper.find('button[type="submit"]').text()).toBe('Verificando…')
    expect(wrapper.find('input[maxlength="6"]').attributes('disabled')).toBeDefined()
  })

  it('shows the boxes in the error state when the code was rejected', () => {
    const wrapper = mountStep({ invalid: true })

    expect(wrapper.find('[data-testid="totp-code"]').classes()).toContain('is-invalid')
    expect(wrapper.find('button[type="submit"]').text()).toBe('Confirmar')
  })

  it('keeps the key hidden until it is asked for', async () => {
    const wrapper = mountStep()

    expect(wrapper.find('[data-testid="totp-secret-key"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('JBSW')

    await revealSecretKey(wrapper)

    const groups = wrapper.findAll('[data-testid="totp-secret-key"] span')
    expect(groups.map((group) => group.text())).toEqual([
      'JBSW',
      'Y3DP',
      'EHPK',
      '3PXP',
      'JBSW',
      'Y3DP',
      'EHPK',
      '3PXP',
    ])
    expect(wrapper.emitted('submit')).toBeUndefined()
  })

  it('copies the key without spaces', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined)
    vi.stubGlobal('navigator', { clipboard: { writeText } })
    const wrapper = mountStep()

    await revealSecretKey(wrapper)
    await buttonByText(wrapper, 'Copiar chave').trigger('click')
    await flushPromises()

    expect(writeText).toHaveBeenCalledWith(SECRET_KEY)
    expect(toastOpen).toHaveBeenCalledWith({ message: 'Chave copiada!', type: 'is-success' })
  })

  it('asks for a manual copy when the browser has no clipboard', async () => {
    vi.stubGlobal('navigator', {})
    const wrapper = mountStep()

    await revealSecretKey(wrapper)
    await buttonByText(wrapper, 'Copiar chave').trigger('click')
    await flushPromises()

    expect(toastOpen).toHaveBeenCalledWith({
      message: 'Não foi possível copiar. Selecione a chave e copie manualmente.',
      type: 'is-danger',
    })
  })
})
