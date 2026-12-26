const SYM: Record<string, string> = { BRL: 'R$', USD: 'US$', EUR: '€' }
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
  sym: (cur = 'BRL') => SYM[cur] || cur + ' ',
  money: (v: number, cur = 'BRL', opts: { compact?: boolean } = {}) => {
    const s = SYM[cur] || cur + ' '
    if (opts.compact) {
      const absoluteValue = Math.abs(v)
      if (absoluteValue >= 1_000_000)
        return s + ' ' + (v / 1_000_000).toFixed(1).replace('.', ',') + 'M'
      if (absoluteValue >= 1_000) return s + ' ' + (v / 1_000).toFixed(1).replace('.', ',') + 'k'
    }
    return s + ' ' + twoDecimalFormatter.format(v)
  },
  moneyTrimmed: (v: number, cur = 'BRL') =>
    Number.isInteger(v)
      ? (SYM[cur] || cur + ' ') + ' ' + wholeFormatter.format(v)
      : fmt.money(v, cur),
  moneySigned: (v: number, cur = 'BRL', opts: { compact?: boolean } = {}) =>
    (v >= 0 ? '+' : '−') + fmt.money(Math.abs(v), cur, opts),
  decimal: (v: number) => twoDecimalFormatter.format(Math.abs(v)),
  pct: (v: number) => fmt.decimal(v) + '%',
  pctSigned: (v: number) => (v >= 0 ? '+' : '−') + twoDecimalFormatter.format(Math.abs(v)) + '%',
  qty: (v: number) => (Number.isInteger(v) ? String(v) : quantityFormatter.format(v)),
  calendarDate: (date: Date) => calendarDateFormatter.format(date),
  date: (iso: string) => fmt.calendarDate(new Date(iso + 'T00:00:00')),
  dateTime: (iso: string) => {
    const instant = new Date(iso)
    return `${fmt.calendarDate(instant)} às ${timeFormatter.format(instant)}`
  },
  dateShort: (iso: string) => {
    const d = new Date(iso + 'T00:00:00')
    return `${MONTHS[d.getMonth()]}/${String(d.getFullYear()).slice(2)}`
  },
}

export function useFormat() {
  return fmt
}
