const CURRENCY_SYMBOLS: Record<string, string> = { BRL: 'R$', USD: 'US$', EUR: '€' }
const twoDecimalFormatter = new Intl.NumberFormat('pt-BR', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
})
const wholeFormatter = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 })
const quantityFormatter = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 8 })
const calendarDateFormatter = new Intl.DateTimeFormat('pt-BR', {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
})
const timeFormatter = new Intl.DateTimeFormat('pt-BR', { hour: '2-digit', minute: '2-digit' })
const MONTHS = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez']

export const fmt = {
  symbol: (currency = 'BRL') => CURRENCY_SYMBOLS[currency] || currency + ' ',
  money: (value: number, currency = 'BRL', options: { compact?: boolean } = {}) => {
    const symbol = CURRENCY_SYMBOLS[currency] || currency + ' '
    if (options.compact) {
      const absoluteValue = Math.abs(value)
      if (absoluteValue >= 1_000_000)
        return symbol + ' ' + (value / 1_000_000).toFixed(1).replace('.', ',') + 'M'
      if (absoluteValue >= 1_000)
        return symbol + ' ' + (value / 1_000).toFixed(1).replace('.', ',') + 'k'
    }
    return symbol + ' ' + twoDecimalFormatter.format(value)
  },
  moneyTrimmed: (value: number, currency = 'BRL') =>
    Number.isInteger(value)
      ? (CURRENCY_SYMBOLS[currency] || currency + ' ') + ' ' + wholeFormatter.format(value)
      : fmt.money(value, currency),
  moneySigned: (value: number, currency = 'BRL', options: { compact?: boolean } = {}) =>
    (value >= 0 ? '+' : '−') + fmt.money(Math.abs(value), currency, options),
  decimal: (value: number) => twoDecimalFormatter.format(Math.abs(value)),
  percentage: (value: number) => fmt.decimal(value) + '%',
  percentageSigned: (value: number) =>
    (value >= 0 ? '+' : '−') + twoDecimalFormatter.format(Math.abs(value)) + '%',
  quantity: (value: number) =>
    Number.isInteger(value) ? String(value) : quantityFormatter.format(value),
  calendarDate: (date: Date) => calendarDateFormatter.format(date),
  date: (iso: string) => fmt.calendarDate(new Date(iso + 'T00:00:00')),
  dateTime: (iso: string) => {
    const instant = new Date(iso)
    return `${fmt.calendarDate(instant)} às ${timeFormatter.format(instant)}`
  },
  dateShort: (iso: string) => {
    const date = new Date(iso + 'T00:00:00')
    return `${MONTHS[date.getMonth()]}/${String(date.getFullYear()).slice(2)}`
  },
}

export function useFormat() {
  return fmt
}
