import { describe, expect, it, vi, beforeEach, afterEach } from 'vitest'
import { mount, type VueWrapper } from '@vue/test-utils'
import PasswordChangeModal from './PasswordChangeModal.vue'
import { profileApi } from '@/api/profile'
import { buttonByText, fieldByLabel } from '@/test/queries'

vi.mock('@/api/profile', () => ({
  profileApi: {
    changePassword: vi.fn(),
  },
}))

let activeWrapper: VueWrapper | undefined

function mountModal() {
  activeWrapper = mount(PasswordChangeModal, {
    attachTo: document.body,
  })
  return activeWrapper
}

function passwordFields(wrapper: VueWrapper) {
  return {
    current: fieldByLabel(wrapper, 'Senha atual'),
    replacement: fieldByLabel(wrapper, 'Nova senha'),
    confirmation: fieldByLabel(wrapper, 'Confirmar nova senha'),
  }
}

describe('PasswordChangeModal', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('shows the server validation message under the new-password field, not the current-password field', async () => {
    // A password long enough to pass the client-side gate, so the (mocked) request is actually
    // sent — this covers the server staying the final authority even when the client thinks a
    // password is fine (e.g. a rule the client doesn't mirror, like the max-length cap).
    vi.mocked(profileApi.changePassword).mockRejectedValue({
      isAxiosError: true,
      response: {
        status: 400,
        data: { errors: ['newPassword deve ter entre 8 e 128 caracteres'] },
      },
    })

    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)
    await passwordInputs.current.setValue('senhaAtual123')
    await passwordInputs.replacement.setValue('SenhaValidaAgora1')
    await passwordInputs.confirmation.setValue('SenhaValidaAgora1')
    await buttonByText(wrapper, 'Salvar').trigger('click')
    await flushPromises()

    expect(document.body.textContent).toContain('newPassword deve ter entre 8 e 128 caracteres')
    expect(document.body.textContent).not.toContain('Senha atual incorreta')
  })

  it('disables the submit button and shows the requirement hint as unmet while the new password is under 8 characters', async () => {
    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)
    await passwordInputs.current.setValue('senhaAtual123')
    await passwordInputs.replacement.setValue('teste')
    await passwordInputs.confirmation.setValue('teste')

    expect(buttonByText(wrapper, 'Salvar').attributes('disabled')).toBeDefined()
    expect(document.body.textContent).toContain('Mínimo de 8 caracteres')
    expect(document.body.textContent).toContain('Ao menos uma letra maiúscula')
    expect(document.body.textContent).toContain('Ao menos um número')
    expect(profileApi.changePassword).not.toHaveBeenCalled()
  })

  it('keeps the submit button disabled until the new password meets every requirement', async () => {
    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)
    await passwordInputs.current.setValue('senhaAtual123')

    // Long enough, but missing an uppercase letter and a number.
    await passwordInputs.replacement.setValue('senhasenha')
    await passwordInputs.confirmation.setValue('senhasenha')
    expect(buttonByText(wrapper, 'Salvar').attributes('disabled')).toBeDefined()

    // Uppercase added, still missing a number.
    await passwordInputs.replacement.setValue('Senhasenha')
    await passwordInputs.confirmation.setValue('Senhasenha')
    expect(buttonByText(wrapper, 'Salvar').attributes('disabled')).toBeDefined()

    // All three requirements met.
    await passwordInputs.replacement.setValue('Senha123')
    await passwordInputs.confirmation.setValue('Senha123')
    expect(buttonByText(wrapper, 'Salvar').attributes('disabled')).toBeUndefined()
  })

  it('shows the wrong-current-password message when the current password is rejected', async () => {
    vi.mocked(profileApi.changePassword).mockRejectedValue({
      isAxiosError: true,
      response: { status: 401, data: { detail: 'E-mail ou senha inválidos', error: 'invalid_credentials' } },
    })

    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)
    await passwordInputs.current.setValue('senhaErrada')
    await passwordInputs.replacement.setValue('SenhaNova123')
    await passwordInputs.confirmation.setValue('SenhaNova123')
    await buttonByText(wrapper, 'Salvar').trigger('click')
    await flushPromises()

    expect(document.body.textContent).toContain('Senha atual incorreta')
  })

  it.each([
    ['the server fails', { isAxiosError: true, response: { status: 500, data: {} } }],
    ['the server is unreachable', { isAxiosError: true }],
    [
      'the demo mode refuses',
      { isAxiosError: true, response: { status: 403, data: { detail: 'Indisponível' } } },
    ],
  ])('does not blame the current password when %s', async (_case, failure) => {
    vi.mocked(profileApi.changePassword).mockRejectedValue(failure)

    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)
    await passwordInputs.current.setValue('senhaAtual123')
    await passwordInputs.replacement.setValue('SenhaNova123')
    await passwordInputs.confirmation.setValue('SenhaNova123')
    await buttonByText(wrapper, 'Salvar').trigger('click')
    await flushPromises()

    expect(profileApi.changePassword).toHaveBeenCalled()
    expect(document.body.textContent).not.toContain('Senha atual incorreta')
    expect(wrapper.emitted('close')).toBeUndefined()
  })

  it('changes the password and closes the modal when the server accepts it', async () => {
    vi.mocked(profileApi.changePassword).mockResolvedValue()

    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)
    await passwordInputs.current.setValue('senhaAtual123')
    await passwordInputs.replacement.setValue('SenhaNova123')
    await passwordInputs.confirmation.setValue('SenhaNova123')
    await buttonByText(wrapper, 'Salvar').trigger('click')
    await flushPromises()

    expect(profileApi.changePassword).toHaveBeenCalledWith('senhaAtual123', 'SenhaNova123')
    expect(wrapper.emitted('close')).toHaveLength(1)
    expect(document.body.textContent).not.toContain('Senha atual incorreta')
  })

  it('flags a confirmation that does not match and keeps the submit button disabled', async () => {
    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)
    await passwordInputs.current.setValue('senhaAtual123')
    await passwordInputs.replacement.setValue('SenhaNova123')
    await passwordInputs.confirmation.setValue('SenhaNova124')

    expect(document.body.textContent).toContain('As senhas não coincidem.')
    expect(buttonByText(wrapper, 'Salvar').attributes('disabled')).toBeDefined()
  })

  it('clears the rejection message as soon as the user edits the field again', async () => {
    vi.mocked(profileApi.changePassword).mockRejectedValue({
      isAxiosError: true,
      response: { status: 401, data: { error: 'invalid_credentials' } },
    })

    const wrapper = mountModal()
    const passwordInputs = passwordFields(wrapper)
    await passwordInputs.current.setValue('senhaErrada')
    await passwordInputs.replacement.setValue('SenhaNova123')
    await passwordInputs.confirmation.setValue('SenhaNova123')
    await buttonByText(wrapper, 'Salvar').trigger('click')
    await flushPromises()
    expect(document.body.textContent).toContain('Senha atual incorreta')

    await passwordInputs.current.setValue('senhaCorreta1')

    expect(document.body.textContent).not.toContain('Senha atual incorreta')
  })

  it('closes without calling the API when cancelled', async () => {
    const wrapper = mountModal()

    const cancelButton = wrapper.findAll('button').find((button) => button.text() === 'Cancelar')!
    await cancelButton.trigger('click')

    expect(wrapper.emitted('close')).toHaveLength(1)
    expect(profileApi.changePassword).not.toHaveBeenCalled()
  })
})

function flushPromises() {
  return new Promise((resolve) => setTimeout(resolve, 0))
}
