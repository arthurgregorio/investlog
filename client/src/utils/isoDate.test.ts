import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { toIsoDate } from './isoDate'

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
