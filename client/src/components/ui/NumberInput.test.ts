import { describe, expect, it, vi } from 'vitest'
import { mount, type DOMWrapper } from '@vue/test-utils'
import NumberInput from './NumberInput.vue'

type InputWrapper = Omit<DOMWrapper<HTMLInputElement>, 'exists'>

async function edit(input: InputWrapper, start: number, end: number, inserted: string) {
  await input.trigger('beforeinput')
  input.element.setRangeText(inserted, start, end, 'end')
  await input.trigger('input')
}

async function press(input: InputWrapper, keys: string) {
  for (const key of keys) {
    const caret = input.element.selectionEnd!
    await edit(input, caret, caret, key)
  }
}

async function backspace(input: InputWrapper) {
  const caret = input.element.selectionEnd!
  await edit(input, caret - 1, caret, '')
}

async function replaceAll(input: InputWrapper, text: string) {
  input.element.select()
  await edit(input, 0, input.element.value.length, text)
}

function mountInput(props: Partial<InstanceType<typeof NumberInput>['$props']> = {}, attrs = {}) {
  const wrapper = mount(NumberInput, {
    props: {
      modelValue: '' as const,
      'onUpdate:modelValue': (modelValue: number | '') => wrapper.setProps({ modelValue }),
      ...props,
    },
    attrs,
  })
  const input = wrapper.get('input')
  input.element.setSelectionRange(input.element.value.length, input.element.value.length)
  return { wrapper, input }
}

function lastEmitted(wrapper: ReturnType<typeof mountInput>['wrapper']) {
  return wrapper.emitted('update:modelValue')?.slice(-1)[0][0]
}

describe('NumberInput', () => {
  it.each([
    ['cents', 'numeric'],
    ['decimal', 'decimal'],
  ] as const)('renders a text field with the %s keypad', (mode, inputmode) => {
    const { input } = mountInput({ mode, placeholder: '0,00' })

    expect(input.attributes()).toMatchObject({ type: 'text', inputmode, placeholder: '0,00' })
  })

  it('renders the prefix before the input and the suffix after it', () => {
    const { wrapper } = mountInput({ prefix: 'R$', suffix: '%' })

    const children = Array.from(wrapper.get('[data-testid="number-addons"]').element.children)
    expect(children.map((child) => child.textContent)).toEqual(['R$', '', '%'])
    expect(children[1].querySelector('input')).not.toBeNull()
  })

  it('renders no addon without a prefix or suffix', () => {
    const { wrapper } = mountInput()

    expect(wrapper.find('[data-testid="number-addon"]').exists()).toBe(false)
  })

  it.each([[{}], [{ prefix: 'R$' }]])(
    'still notifies a caller listening for blur',
    async (props) => {
      const onBlur = vi.fn()
      const { wrapper, input } = mountInput({ modelValue: 5, ...props }, { onBlur })

      await input.trigger('blur')

      expect(onBlur).toHaveBeenCalledOnce()
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
    },
  )

  describe('cents', () => {
    it('fills the decimals from the right while typing', async () => {
      const { wrapper, input } = mountInput({ prefix: 'R$' })

      await press(input, '12345')

      expect(input.element.value).toBe('123,45')
      expect(wrapper.emitted('update:modelValue')).toEqual([
        [0.01],
        [0.12],
        [1.23],
        [12.34],
        [123.45],
      ])
    })

    it('shows a value set from outside with two decimals', async () => {
      const { wrapper, input } = mountInput({ modelValue: 26.6 })
      expect(input.element.value).toBe('26,60')

      await wrapper.setProps({ modelValue: 1234 })

      expect(input.element.value).toBe('1.234,00')
    })

    it('removes a refused character from the field and emits nothing', async () => {
      const { wrapper, input } = mountInput({ modelValue: 1.5 })

      await press(input, '-a')

      expect(input.element.value).toBe('1,50')
      expect(wrapper.emitted('update:modelValue')).toBeUndefined()
    })

    it('emits an empty value when cleared or when a zero is erased', async () => {
      const { wrapper, input } = mountInput({ modelValue: 3 })

      await replaceAll(input, '')
      expect(input.element.value).toBe('')
      expect(lastEmitted(wrapper)).toBe('')

      await press(input, '0')
      expect(lastEmitted(wrapper)).toBe(0)
      await backspace(input)
      expect(input.element.value).toBe('')
      expect(lastEmitted(wrapper)).toBe('')
    })

    it('keeps extra decimals while editing and drops them once replaced', async () => {
      const { wrapper, input } = mountInput({ modelValue: 12.3456 })
      expect(input.element.value).toBe('12,3456')

      await backspace(input)
      expect(input.element.value).toBe('1,2345')
      expect(lastEmitted(wrapper)).toBe(1.2345)

      await replaceAll(input, '5')
      expect(input.element.value).toBe('0,05')
    })

    it('clears the field when the value is reset from outside', async () => {
      const { wrapper, input } = mountInput({ modelValue: 12 })

      await wrapper.setProps({ modelValue: '' })

      expect(input.element.value).toBe('')
    })
  })

  describe('decimal', () => {
    it('groups thousands and keeps the decimals exactly as typed', async () => {
      const { wrapper, input } = mountInput({ mode: 'decimal' })

      await press(input, '350000.50')
      await input.trigger('blur')

      expect(input.element.value).toBe('350.000,50')
      expect(lastEmitted(wrapper)).toBe(350000.5)
    })

    it('keeps the caret beside a digit typed in the middle', async () => {
      const { input } = mountInput({ mode: 'decimal', modelValue: 123 })
      input.element.setSelectionRange(1, 1)

      await press(input, '9')

      expect(input.element.value).toBe('1.923')
      expect(input.element.selectionStart).toBe(3)
    })

    it('shows every decimal of a value set from outside', () => {
      const { input } = mountInput({ mode: 'decimal', modelValue: 0.1234567891 })

      expect(input.element.value).toBe('0,1234567891')
    })
  })

  it('formats the value again when the mode changes', async () => {
    const { wrapper, input } = mountInput({ mode: 'decimal', modelValue: 5 })

    await wrapper.setProps({ mode: 'cents' })

    expect(input.element.value).toBe('5,00')
    expect(wrapper.emitted('update:modelValue')).toBeUndefined()
  })

  it('puts the id a label points at on the text field, with or without an addon', () => {
    expect(mountInput({}, { id: 'amount' }).input.attributes('id')).toBe('amount')
    expect(mountInput({ prefix: 'R$' }, { id: 'price' }).input.attributes('id')).toBe('price')
  })
})
