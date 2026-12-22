import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { fromDayNumber, toDayNumber, toIsoDate } from './isoDate'

describe.each([
  { timeZone: 'America/Sao_Paulo', julyOffsetMinutes: 180 },
  { timeZone: 'Europe/Lisbon', julyOffsetMinutes: -60 },
  { timeZone: 'Asia/Tokyo', julyOffsetMinutes: -540 },
])('toIsoDate in $timeZone', ({ timeZone, julyOffsetMinutes }) => {
  beforeEach(() => {
    vi.stubEnv('TZ', timeZone)
  })

  afterEach(() => {
    vi.unstubAllEnvs()
  })

  it('runs in the time zone under test', () => {
    expect(new Date(2026, 6, 15).getTimezoneOffset()).toBe(julyOffsetMinutes)
  })

  it('keeps the local day late in the evening', () => {
    expect(toIsoDate(new Date(2026, 6, 31, 21, 30))).toBe('2026-07-31')
  })

  it('keeps the local day at midnight', () => {
    expect(toIsoDate(new Date(2026, 6, 15))).toBe('2026-07-15')
  })

  it('writes one-digit days and months with two digits', () => {
    expect(toIsoDate(new Date(2026, 3, 5))).toBe('2026-04-05')
  })
})

describe.each(['UTC', 'America/Sao_Paulo', 'Asia/Tokyo'])('day numbers in %s', (timeZone) => {
  beforeEach(() => {
    vi.stubEnv('TZ', timeZone)
  })

  afterEach(() => {
    vi.unstubAllEnvs()
  })

  it('counts calendar days', () => {
    expect(toDayNumber('1970-01-01')).toBe(0)
    expect(toDayNumber('1970-01-02')).toBe(1)
  })

  it('counts whole days across a daylight saving change', () => {
    expect(toDayNumber('2018-11-05') - toDayNumber('2018-11-03')).toBe(2)
  })

  it('reads a day number back as the same date', () => {
    for (const iso of ['2018-11-04', '2024-02-29', '2026-12-31']) {
      expect(fromDayNumber(toDayNumber(iso))).toBe(iso)
    }
  })
})
