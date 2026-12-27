import { describe, expect, it, vi, beforeEach, afterEach } from 'vitest'
import { mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia, type TestingPinia } from '@pinia/testing'
import PasswordResetModal from './PasswordResetModal.vue'
import { useUsersAdminStore } from '@/stores/usersAdmin'
import { buttonByText, fieldByLabel } from '@/test/queries'

let activeWrapper: VueWrapper | undefined
let pinia: TestingPinia

function mountModal() {
  activeWrapper = mount(PasswordResetModal, {
    props: { userId: 'user-1', userName: 'Alguém' },
    global: { plugins: [pinia] },
    attachTo: document.body,
  })
  return activeWrapper
}

function passwordFields(wrapper: VueWrapper) {
  return {
    replacement: fieldByLabel(wrapper, 'Nova senha'),
    confirmation: fieldByLabel(wrapper, 'Confirmar nova senha'),
  }
}

describe('PasswordResetModal', () => {
  beforeEach(() => {
    pinia = createTestingPinia()
  })

  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('shows the server validation message when the new password is rejected', async () => {
    // Long enough to pass the client-side gate so the (mocked) request is actually sent — the
    // server stays the final authority even when the client thinks a password is fine.
    const store = useUsersAdminStore()
    vi.spyOn(store, 'resetPassword').mockRejectedValue({
      isAxiosError: true,
      response: {
        status: 400,
        data: { errors: ['newPassword deve ter entre 8 e 128 caracteres'] },
      },
    })

    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)
    await passwordInputs.replacement.setValue('SenhaValidaAgora1')
    await passwordInputs.confirmation.setValue('SenhaValidaAgora1')
    await buttonByText(wrapper, 'Redefinir').trigger('click')
    await flushPromises()

    expect(document.body.textContent).toContain('newPassword deve ter entre 8 e 128 caracteres')
  })

  it('disables the submit button while the new password is under 8 characters', async () => {
    const store = useUsersAdminStore()
    const resetSpy = vi.spyOn(store, 'resetPassword')

    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)
    await passwordInputs.replacement.setValue('teste')
    await passwordInputs.confirmation.setValue('teste')

    expect(buttonByText(wrapper, 'Redefinir').attributes('disabled')).toBeDefined()
    expect(document.body.textContent).toContain('Mínimo de 8 caracteres')
    expect(document.body.textContent).toContain('Ao menos uma letra maiúscula')
    expect(document.body.textContent).toContain('Ao menos um número')
    expect(resetSpy).not.toHaveBeenCalled()
  })

  it('keeps the submit button disabled until the new password meets every requirement', async () => {
    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)

    // Long enough, but missing an uppercase letter and a number.
    await passwordInputs.replacement.setValue('senhasenha')
    await passwordInputs.confirmation.setValue('senhasenha')
    expect(buttonByText(wrapper, 'Redefinir').attributes('disabled')).toBeDefined()

    // Uppercase added, still missing a number.
    await passwordInputs.replacement.setValue('Senhasenha')
    await passwordInputs.confirmation.setValue('Senhasenha')
    expect(buttonByText(wrapper, 'Redefinir').attributes('disabled')).toBeDefined()

    // All three requirements met.
    await passwordInputs.replacement.setValue('Senha123')
    await passwordInputs.confirmation.setValue('Senha123')
    expect(buttonByText(wrapper, 'Redefinir').attributes('disabled')).toBeUndefined()
  })

  it('does not show a field message for a non-validation failure, leaving the toast as the only feedback', async () => {
    const store = useUsersAdminStore()
    vi.spyOn(store, 'resetPassword').mockRejectedValue({
      isAxiosError: true,
      response: { status: 500, data: { detail: 'Erro interno' } },
    })

    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)
    await passwordInputs.replacement.setValue('SenhaNova123')
    await passwordInputs.confirmation.setValue('SenhaNova123')
    await buttonByText(wrapper, 'Redefinir').trigger('click')
    await flushPromises()

    const fieldErrors = Array.from(document.body.querySelectorAll('p')).filter((paragraph) =>
      paragraph.classList.contains('is-danger'),
    )
    expect(fieldErrors).toHaveLength(0)
    expect(wrapper.emitted('close')).toBeFalsy()
  })

  it('resets the password of the given user and closes the modal', async () => {
    const store = useUsersAdminStore()
    const resetSpy = vi.spyOn(store, 'resetPassword').mockResolvedValue()

    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)
    await passwordInputs.replacement.setValue('SenhaNova123')
    await passwordInputs.confirmation.setValue('SenhaNova123')
    await buttonByText(wrapper, 'Redefinir').trigger('click')
    await flushPromises()

    expect(resetSpy).toHaveBeenCalledWith('user-1', 'SenhaNova123')
    expect(wrapper.emitted('close')).toHaveLength(1)
  })

  it('names the user in the title', () => {
    mountModal()

    expect(document.body.textContent).toContain('Redefinir senha de Alguém')
  })

  it('flags a confirmation that does not match and keeps the submit button disabled', async () => {
    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)
    await passwordInputs.replacement.setValue('SenhaNova123')
    await passwordInputs.confirmation.setValue('SenhaNova124')

    expect(document.body.textContent).toContain('As senhas não coincidem.')
    expect(buttonByText(wrapper, 'Redefinir').attributes('disabled')).toBeDefined()
  })

  it('clears the server message as soon as the user edits the password again', async () => {
    const store = useUsersAdminStore()
    vi.spyOn(store, 'resetPassword').mockRejectedValue({
      isAxiosError: true,
      response: { status: 400, data: { errors: ['newPassword inválida'] } },
    })

    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)
    await passwordInputs.replacement.setValue('SenhaNova123')
    await passwordInputs.confirmation.setValue('SenhaNova123')
    await buttonByText(wrapper, 'Redefinir').trigger('click')
    await flushPromises()
    expect(document.body.textContent).toContain('newPassword inválida')

    await passwordInputs.replacement.setValue('SenhaNova1234')

    expect(document.body.textContent).not.toContain('newPassword inválida')
  })

  it('closes without resetting anything when cancelled', async () => {
    const store = useUsersAdminStore()
    const resetSpy = vi.spyOn(store, 'resetPassword')

    const wrapper = mountModal()
    const cancelButton = wrapper.findAll('button').find((button) => button.text() === 'Cancelar')!
    await cancelButton.trigger('click')

    expect(wrapper.emitted('close')).toHaveLength(1)
    expect(resetSpy).not.toHaveBeenCalled()
  })
})

function flushPromises() {
  return new Promise((resolve) => setTimeout(resolve, 0))
}
