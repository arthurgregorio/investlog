import { describe, expect, it } from 'vitest'
import {
  formatNumberInput,
  maskNumberInput,
  parseNumberInput,
  type MaskedText,
  type NumberInputMode,
} from './numberInput'

function field(mode: NumberInputMode, initialText = '') {
  let state: MaskedText = { text: initialText, caret: initialText.length }

  function edit(start: number, end: number, inserted: string, editStart = start) {
    const typed = state.text.slice(0, start) + inserted + state.text.slice(end)
    state = maskNumberInput(
      { previous: state.text, typed, editStart, caret: start + inserted.length },
      mode,
    )
  }

  const actions = {
    press(keys: string) {
      for (const key of keys) edit(state.caret, state.caret, key)
      return actions
    },
    paste(pasted: string) {
      edit(state.caret, state.caret, pasted)
      return actions
    },
    backspace(times = 1) {
      for (let count = 0; count < times; count += 1) {
        edit(state.caret - 1, state.caret, '', state.caret)
      }
      return actions
    },
    deleteForward() {
      edit(state.caret, state.caret + 1, '')
      return actions
    },
    moveTo(marked: string) {
      const [beforeCaret, afterCaret] = marked.split('|')
      expect(beforeCaret + afterCaret).toBe(state.text)
      state.caret = beforeCaret.length
      return actions
    },
    shown: () => `${state.text.slice(0, state.caret)}|${state.text.slice(state.caret)}`,
  }
  return actions
}

describe('formatNumberInput', () => {
  it.each([
    ['', 'cents', ''],
    [26.6, 'cents', '26,60'],
    [26, 'cents', '26,00'],
    [12.3456, 'cents', '12,3456'],
    [1234567.8, 'cents', '1.234.567,80'],
    [0.123456789, 'cents', '0,12345679'],
    ['', 'decimal', ''],
    [26, 'decimal', '26'],
    [350000.5, 'decimal', '350.000,5'],
    [0.00012345, 'decimal', '0,00012345'],
    [0.0000000001, 'decimal', '0,0000000001'],
  ] as const)('formats %s as %s: %s', (value, mode, expected) => {
    expect(formatNumberInput(value, mode)).toBe(expected)
  })
})

describe('parseNumberInput', () => {
  it.each([
    ['', ''],
    ['0,00', 0],
    ['0,', 0],
    ['1.234.567,89', 1234567.89],
    ['0,00012345', 0.00012345],
  ])('reads "%s" as %s', (text, expected) => {
    expect(parseNumberInput(text)).toBe(expected)
  })
})

describe('cents mode', () => {
  it.each([
    ['1', '0,01|'],
    ['12345', '123,45|'],
    ['1234567', '12.345,67|'],
    ['0', '0,00|'],
    ['-1a2', '0,12|'],
  ])('fills "%s" from the right', (keys, expected) => {
    expect(field('cents').press(keys).shown()).toBe(expected)
  })

  it('removes the last digit on backspace', () => {
    expect(field('cents', '123,45').backspace().shown()).toBe('12,34|')
  })

  it('empties the field when a zero value is erased', () => {
    const cents = field('cents').press('1').backspace()

    expect(cents.shown()).toBe('0,00|')
    expect(cents.backspace().shown()).toBe('|')
  })

  it('keeps the decimals of the value it was given while editing', () => {
    expect(field('cents', '12,3456').backspace().shown()).toBe('1,2345|')
    expect(field('cents', '12,3456').press('7').shown()).toBe('123,4567|')
  })

  it('goes back to two decimals once emptied', () => {
    expect(field('cents', '0,0000').backspace().press('123').shown()).toBe('1,23|')
  })

  it('refuses a sixteenth digit but still erases from a longer value', () => {
    expect(field('cents').press('1234567890123456').shown()).toBe('1.234.567.890.123,45|')
    expect(field('cents', '123.456.789,12345678').backspace().shown()).toBe('12.345.678,91234567|')
  })

  it('keeps the caret beside an edit made in the middle', () => {
    expect(field('cents', '1.234,56').moveTo('1.2|34,56').press('9').shown()).toBe('12.9|34,56')
    expect(field('cents', '1.234,56').moveTo('1.2|34,56').backspace().shown()).toBe('1|34,56')
  })

  it('steps over a separator instead of getting stuck on it', () => {
    expect(field('cents', '1.234,56').moveTo('1.|234,56').backspace().shown()).toBe('1|.234,56')
    expect(field('cents', '1.234,56').moveTo('1|.234,56').deleteForward().shown()).toBe('1.|234,56')
    expect(field('cents', '1.234,56').moveTo('1.234|,56').deleteForward().shown()).toBe('1.234,|56')
  })
})

describe('decimal mode', () => {
  it.each([
    ['1234567', '1.234.567|'],
    ['0,00012345', '0,00012345|'],
    ['0.5', '0,5|'],
    [',5', '0,5|'],
    ['350000,5', '350.000,5|'],
    ['1,50', '1,50|'],
    ['1,2,3', '1,23|'],
    ['1.2.3', '1,23|'],
    ['007', '7|'],
    ['-3x', '3|'],
    ['0,123456789', '0,12345678|'],
  ])('types "%s" from left to right', (keys, expected) => {
    expect(field('decimal').press(keys).shown()).toBe(expected)
  })

  it.each([
    ['1.234,56', '1.234,56|'],
    ['1234,56', '1.234,56|'],
    ['1234.56', '1.234,56|'],
    ['1,234.56', '1.234,56|'],
    ['R$ 1.234,56', '1.234,56|'],
    ['1.234', '1.234|'],
    ['0.123', '0,123|'],
    ['1.234.567', '1.234.567|'],
    ['1,234,567', '1.234.567|'],
  ])('reads "%s" when pasted', (pasted, expected) => {
    expect(field('decimal').paste(pasted).shown()).toBe(expected)
  })

  it('starts the decimals at the caret', () => {
    expect(field('decimal', '1.234').moveTo('1.2|34').press('.').shown()).toBe('12,|34')
  })

  it('keeps the caret beside the typed digit when a separator appears', () => {
    expect(field('decimal', '1.234').moveTo('1|.234').press('9').shown()).toBe('19|.234')
    expect(field('decimal', '123').moveTo('1|23').press('9').shown()).toBe('1.9|23')
  })

  it('empties the field on the last backspace', () => {
    expect(field('decimal', '5').backspace().shown()).toBe('|')
  })

  it('steps over a separator instead of getting stuck on it', () => {
    expect(field('decimal', '1.234').moveTo('1.|234').backspace().shown()).toBe('1|.234')
    expect(field('decimal', '1.234').moveTo('1|.234').deleteForward().shown()).toBe('1.|234')
  })

  it('never holds more digits than a number keeps exactly', () => {
    expect(field('decimal').press('1234567890123456').shown()).toBe('123.456.789.012.345|')
    expect(field('decimal').press('1234567890,12345678').shown()).toBe('1.234.567.890,12345|')
  })

  it('cuts the decimals of a longer value only when it is edited', () => {
    expect(field('decimal', '0,1234567891').moveTo('0|,1234567891').press('5').shown()).toBe(
      '5|,12345678',
    )
  })
})
