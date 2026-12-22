const MILLISECONDS_PER_DAY = 86_400_000

export function toDayNumber(iso: string): number {
  return Date.parse(iso) / MILLISECONDS_PER_DAY
}

export function fromDayNumber(dayNumber: number): string {
  return new Date(dayNumber * MILLISECONDS_PER_DAY).toISOString().slice(0, 10)
}

export function fromIsoDate(iso: string): Date {
  return new Date(iso + 'T00:00:00')
}

export function toIsoDate(date: Date): string {
  const year = String(date.getFullYear()).padStart(4, '0')
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}
