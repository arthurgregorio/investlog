import { describe, expect, it } from 'vitest'
import { valueDateNote } from './valueDate'

function noteAfter(daysSinceValueUpdate: number) {
  return valueDateNote({
    currentValue: 1000,
    valueUpdatedOn: '2026-11-10',
    daysSinceValueUpdate,
  })
}

describe('valueDateNote', () => {
  it('writes the date with how long ago it was', () => {
    expect(noteAfter(0)?.text).toBe('Valor atualizado em 10/11/2026 · hoje')
    expect(noteAfter(1)?.text).toBe('Valor atualizado em 10/11/2026 · há 1 dia')
    expect(noteAfter(45)?.tooltip).toBe(
      'Valor atualizado pela última vez em 10/11/2026, há 45 dias',
    )
  })

  it('turns into a warning only after 30 days', () => {
    expect(noteAfter(30)?.icon).toBe('clock-outline')
    expect(noteAfter(30)?.toneClass).toContain('has-text-muted')
    expect(noteAfter(31)?.icon).toBe('clock-alert-outline')
    expect(noteAfter(31)?.toneClass).toContain('has-text-warning-on-scheme')
  })

  it('says nothing without a date or without a value', () => {
    expect(valueDateNote({ currentValue: 1000 })).toBeNull()
    expect(
      valueDateNote({
        currentValue: null,
        valueUpdatedOn: '2026-11-10',
        daysSinceValueUpdate: 3,
      }),
    ).toBeNull()
  })
})
