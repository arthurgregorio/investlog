import { afterEach, describe, expect, it } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import AppModal from './AppModal.vue'

let activeWrapper: VueWrapper | undefined

function mountModal(
  props: Record<string, unknown> = {},
  slots: Record<string, string> = { default: '<p>Corpo do modal</p>' },
) {
  activeWrapper = mount(AppModal, {
    props: { title: 'Título', ...props },
    slots,
    attachTo: document.body,
  })
  return activeWrapper
}

describe('AppModal', () => {
  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('renders the title and the default slot', () => {
    mountModal({ title: 'Novo aporte' })

    expect(document.body.querySelector('[data-testid="modal-title"]')?.textContent).toBe(
      'Novo aporte',
    )
    expect(document.body.querySelector('[data-testid="modal-body"]')?.textContent).toContain(
      'Corpo do modal',
    )
  })

  it('renders the subtitle only when given', () => {
    mountModal({ subtitle: 'Detalhes' })

    expect(
      document.body.querySelector('[data-testid="modal-body"] [data-testid="modal-subtitle"]')
        ?.textContent,
    ).toBe('Detalhes')
  })

  it('omits the subtitle and footer when not given', () => {
    mountModal()

    expect(document.body.querySelector('[data-testid="modal-subtitle"]')).toBeNull()
    expect(document.body.querySelector('[data-testid="modal-footer"]')).toBeNull()
  })

  it('renders the footer slot', () => {
    mountModal({}, { default: 'x', footer: '<button type="button">Salvar</button>' })

    expect(document.body.querySelector('[data-testid="modal-footer"]')?.textContent).toContain(
      'Salvar',
    )
  })

  it('widens the card on request', () => {
    mountModal({ wide: true })

    expect(document.body.querySelector('[data-testid="modal-card"]')?.classList).toContain(
      'is-wide',
    )
  })

  it('emits close when the header close button is clicked', () => {
    const wrapper = mountModal()

    document.body.querySelector<HTMLButtonElement>('button[aria-label="Fechar"]')?.click()

    expect(wrapper.emitted('close')).toHaveLength(1)
  })

  it('emits close when escape is pressed', async () => {
    const wrapper = mountModal()

    document.dispatchEvent(new KeyboardEvent('keyup', { key: 'Escape', keyCode: 27 }))
    await flushPromises()

    expect(wrapper.emitted('close')).toBeTruthy()
  })

  it('emits close when the background overlay is clicked', () => {
    const wrapper = mountModal()

    document.body.querySelector<HTMLElement>('.modal-background')?.click()

    expect(wrapper.emitted('close')).toBeTruthy()
  })

  describe('when not dismissible', () => {
    it('disables the header close button and ignores escape and the backdrop', async () => {
      const wrapper = mountModal({ dismissible: false })

      const closeButton = document.body.querySelector<HTMLButtonElement>(
        'button[aria-label="Fechar"]',
      )
      document.body.querySelector<HTMLElement>('.modal-background')?.click()
      document.dispatchEvent(new KeyboardEvent('keyup', { key: 'Escape', keyCode: 27 }))
      await flushPromises()

      expect(closeButton?.disabled).toBe(true)
      expect(wrapper.emitted('close')).toBeUndefined()
    })
  })

  describe('with a submit label', () => {
    function form() {
      return document.body.querySelector('form')!
    }

    function submitButton() {
      return document.body.querySelector<HTMLButtonElement>('[data-testid="modal-submit"]')!
    }

    it('renders the standard footer inside a form, with the action as its submit button', () => {
      mountModal({ submitLabel: 'Salvar' })

      expect(submitButton().textContent?.trim()).toBe('Salvar')
      expect(submitButton().type).toBe('submit')
      expect(form().contains(submitButton())).toBe(true)
      expect(document.body.querySelector('[data-testid="modal-footer"]')?.textContent).toContain(
        'Cancelar',
      )
    })

    it('renders no form without one', () => {
      mountModal()

      expect(document.body.querySelector('form')).toBeNull()
    })

    it('emits submit once when the form is submitted', async () => {
      const wrapper = mountModal({ submitLabel: 'Salvar' })

      submitButton().click()
      await flushPromises()

      expect(wrapper.emitted('submit')).toHaveLength(1)
    })

    it.each([{ submitting: true }, { submitDisabled: true }])(
      'ignores a submit while %o',
      async (state) => {
        const wrapper = mountModal({ submitLabel: 'Salvar', ...state })

        form().dispatchEvent(new Event('submit', { cancelable: true }))
        await flushPromises()

        expect(wrapper.emitted('submit')).toBeUndefined()
      },
    )

    it('emits close from "Cancelar" without submitting', async () => {
      const wrapper = mountModal({ submitLabel: 'Salvar' })

      const cancel = [...document.body.querySelectorAll('button')].find(
        (button) => button.textContent?.trim() === 'Cancelar',
      )
      cancel?.click()
      await flushPromises()

      expect(wrapper.emitted('close')).toHaveLength(1)
      expect(wrapper.emitted('submit')).toBeUndefined()
    })
  })
})
