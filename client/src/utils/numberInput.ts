export type NumberInputMode = 'cents' | 'decimal'
export type NumberInputValue = number | ''

export interface NumberEdit {
  previous: string
  typed: string
  editStart: number
  caret: number
}

export interface MaskedText {
  text: string
  caret: number
}

const CENTS_DECIMALS = 2
const MAXIMUM_DECIMALS = 8
const MAXIMUM_DIGITS = 15
const EVERY_DECIMAL = 20

const centsFormatter = new Intl.NumberFormat('pt-BR', {
  minimumFractionDigits: CENTS_DECIMALS,
  maximumFractionDigits: MAXIMUM_DECIMALS,
})
const decimalFormatter = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: EVERY_DECIMAL })
const integerFormatter = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 })

export function formatNumberInput(value: NumberInputValue, mode: NumberInputMode): string {
  if (value === '') return ''
  return (mode === 'cents' ? centsFormatter : decimalFormatter).format(value)
}

export function parseNumberInput(text: string): NumberInputValue {
  return text === '' ? '' : Number(withoutSeparators(text).replace(',', '.'))
}

export function maskNumberInput(edit: NumberEdit, mode: NumberInputMode): MaskedText {
  const masked = mode === 'cents' ? maskCents(edit) : maskDecimal(edit)
  const deletedForward = edit.caret === edit.editStart && edit.typed.length < edit.previous.length
  const undeletable = mode === 'cents' ? /[.,]/ : /\./
  return deletedForward && undeletable.test(masked.text.charAt(masked.caret))
    ? { ...masked, caret: masked.caret + 1 }
    : masked
}

function withoutSeparators(text: string): string {
  return text.replace(/\./g, '')
}

function onlyDigits(text: string): string {
  return text.replace(/\D/g, '')
}

function withoutLeadingZeros(digits: string): string {
  return digits.replace(/^0+/, '')
}

function groupThousands(integerDigits: string): string {
  return integerFormatter.format(Number(integerDigits))
}

function refuse({ previous, typed, caret }: NumberEdit): MaskedText {
  return { text: previous, caret: Math.max(previous.length - (typed.length - caret), 0) }
}

function maskCents(edit: NumberEdit): MaskedText {
  const { previous, typed, caret } = edit
  const digits = onlyDigits(typed)
  const previousDigits = onlyDigits(previous)
  const erasing = digits.length < previousDigits.length

  if (digits === '' || (erasing && Number(previousDigits) === 0)) return { text: '', caret: 0 }
  if (!erasing && withoutLeadingZeros(digits).length > MAXIMUM_DIGITS) return refuse(edit)

  const decimals = previous.split(',')[1]?.length ?? CENTS_DECIMALS
  const padded = digits.padStart(decimals + 1, '0')
  const text = `${groupThousands(padded.slice(0, -decimals))},${padded.slice(-decimals)}`
  return { text, caret: caretBeforeDigits(text, onlyDigits(typed.slice(caret)).length) }
}

function caretBeforeDigits(text: string, digitsAfterCaret: number): number {
  let caret = 0
  while (caret < text.length && onlyDigits(text.slice(caret)).length > digitsAfterCaret) caret += 1
  return caret
}

function maskDecimal(edit: NumberEdit): MaskedText {
  const { typed, caret } = edit
  const editStart = Math.min(edit.editStart, caret)
  const before = withoutSeparators(typed.slice(0, editStart))
  const after = withoutSeparators(typed.slice(caret))
  const inserted = readInsertedText(typed.slice(editStart, caret))
  const hasComma = `${before}${after}`.includes(',')
  const beforeCaret = before + (hasComma ? inserted.replace(',', '') : inserted)

  const text = formatTypedDecimal(beforeCaret + after)
  if (text === null) return refuse(edit)
  const charactersBeforeCaret = withoutSeparators(formatTypedDecimal(beforeCaret) ?? '').length
  return { text, caret: caretAfterCharacters(text, charactersBeforeCaret) }
}

function readInsertedText(inserted: string): string {
  const text = inserted.replace(/[^\d.,]/g, '')
  const groupedByDots = /^[1-9]\d{0,2}(\.\d{3})+$/.test(text)
  const repeatedSeparator = /^[^,]*(\.[^.,]*){2,}$|^[^.]*(,[^.,]*){2,}$/.test(text)
  if (groupedByDots || repeatedSeparator) return onlyDigits(text)

  const decimalSeparator = Math.max(text.lastIndexOf('.'), text.lastIndexOf(','))
  if (decimalSeparator === -1) return text
  return `${onlyDigits(text.slice(0, decimalSeparator))},${onlyDigits(text.slice(decimalSeparator))}`
}

function formatTypedDecimal(typed: string): string | null {
  if (typed === '') return ''
  const [integerDigits, decimalDigits] = typed.split(',')
  const integerLength = withoutLeadingZeros(integerDigits).length
  if (integerLength > MAXIMUM_DIGITS) return null

  const integerText = groupThousands(integerDigits)
  if (decimalDigits === undefined) return integerText
  const decimals = Math.min(MAXIMUM_DECIMALS, MAXIMUM_DIGITS - integerLength)
  return `${integerText},${decimalDigits.slice(0, decimals)}`
}

function caretAfterCharacters(text: string, characters: number): number {
  let caret = 0
  while (caret < text.length && withoutSeparators(text.slice(0, caret)).length < characters) {
    caret += 1
  }
  return caret
}
