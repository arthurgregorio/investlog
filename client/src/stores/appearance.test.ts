import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { nextTick } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { useAppearanceStore } from './appearance'
import { profileApi } from '@/api/profile'
import type { ProfileResponse } from '@/types'

vi.mock('@/api/profile', () => ({
  profileApi: {
    updateProfile: vi.fn(),
  },
}))

const STORAGE_KEY = 'investlog.appearance'

function stored() {
  return JSON.parse(localStorage.getItem(STORAGE_KEY)!)
}

describe('appearance store', () => {
  beforeEach(() => {
    localStorage.clear()
    setActivePinia(createPinia())
    vi.mocked(profileApi.updateProfile).mockReset()
    vi.mocked(profileApi.updateProfile).mockResolvedValue({} as ProfileResponse)
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('starts with the light theme and the blue accent on a clean start', () => {
    const store = useAppearanceStore()

    expect(store.dark).toBe(false)
    expect(store.accent).toBe('blue')
  })

  it('falls back to the defaults when the stored payload is malformed', () => {
    localStorage.setItem(STORAGE_KEY, '{not json')

    const store = useAppearanceStore()

    expect(store.dark).toBe(false)
    expect(store.accent).toBe('blue')
  })

  it('restores a persisted theme and accent', () => {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ dark: true, accent: 'indigo' }))

    const store = useAppearanceStore()

    expect(store.dark).toBe(true)
    expect(store.accent).toBe('indigo')
  })

  it('keeps the default for a field missing from the persisted payload', () => {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ dark: true }))

    const store = useAppearanceStore()

    expect(store.dark).toBe(true)
    expect(store.accent).toBe('blue')
  })

  it('replaces an unknown persisted accent with the default', () => {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ dark: true, accent: 'magenta' }))

    const store = useAppearanceStore()

    expect(store.dark).toBe(true)
    expect(store.accent).toBe('blue')
  })

  it('toggleDark flips the theme and persists it', async () => {
    const store = useAppearanceStore()

    store.toggleDark()
    await nextTick()

    expect(store.dark).toBe(true)
    expect(stored()).toEqual({ dark: true, accent: 'blue', accentSynced: false })

    store.toggleDark()
    await nextTick()

    expect(store.dark).toBe(false)
    expect(stored()).toEqual({ dark: false, accent: 'blue', accentSynced: false })
  })

  it('keeps working when the storage rejects a write', async () => {
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new DOMException('quota exceeded', 'QuotaExceededError')
    })
    const store = useAppearanceStore()

    store.toggleDark()
    await nextTick()

    expect(store.dark).toBe(true)
  })

  describe('setAccent', () => {
    it('applies the accent at once, patches the profile and caches it', async () => {
      const store = useAppearanceStore()

      const pending = store.setAccent('yellow')
      expect(store.accent).toBe('yellow')
      await pending
      await nextTick()

      expect(profileApi.updateProfile).toHaveBeenCalledExactlyOnceWith({ accentColor: 'yellow' })
      expect(stored()).toEqual({ dark: false, accent: 'yellow', accentSynced: true })
    })

    it('does nothing when the accent is already active', async () => {
      const store = useAppearanceStore()

      await store.setAccent('blue')

      expect(profileApi.updateProfile).not.toHaveBeenCalled()
    })

    it('reverts the accent and the cache when the patch fails', async () => {
      localStorage.setItem(STORAGE_KEY, JSON.stringify({ dark: false, accent: 'indigo' }))
      vi.mocked(profileApi.updateProfile).mockRejectedValue(new Error('boom'))
      const store = useAppearanceStore()

      await store.setAccent('yellow')
      await nextTick()

      expect(store.accent).toBe('indigo')
      expect(stored().accent).toBe('indigo')
    })
  })

  describe('syncWithAccount', () => {
    it('takes the accent of the account and rewrites the cache', async () => {
      localStorage.setItem(
        STORAGE_KEY,
        JSON.stringify({ dark: false, accent: 'teal', accentSynced: true }),
      )
      const store = useAppearanceStore()

      await store.syncWithAccount('indigo')
      await nextTick()

      expect(store.accent).toBe('indigo')
      expect(profileApi.updateProfile).not.toHaveBeenCalled()
      expect(stored()).toEqual({ dark: false, accent: 'indigo', accentSynced: true })
    })

    it('pushes the cached accent once when the flag is absent and it differs', async () => {
      localStorage.setItem(STORAGE_KEY, JSON.stringify({ dark: false, accent: 'teal' }))
      const store = useAppearanceStore()

      await store.syncWithAccount('blue')
      await nextTick()

      expect(profileApi.updateProfile).toHaveBeenCalledExactlyOnceWith({ accentColor: 'teal' })
      expect(store.accent).toBe('teal')
      expect(stored()).toEqual({ dark: false, accent: 'teal', accentSynced: true })
    })

    it('sets the flag without pushing when the cached accent matches the account', async () => {
      localStorage.setItem(STORAGE_KEY, JSON.stringify({ dark: false, accent: 'teal' }))
      const store = useAppearanceStore()

      await store.syncWithAccount('teal')
      await nextTick()

      expect(profileApi.updateProfile).not.toHaveBeenCalled()
      expect(stored().accentSynced).toBe(true)
    })

    it('pushes nothing when nothing was stored and the account wins', async () => {
      const store = useAppearanceStore()

      await store.syncWithAccount('indigo')
      await nextTick()

      expect(profileApi.updateProfile).not.toHaveBeenCalled()
      expect(store.accent).toBe('indigo')
      expect(stored()).toEqual({ dark: false, accent: 'indigo', accentSynced: true })
    })

    it('keeps the cached accent and retries later when the one-time push fails', async () => {
      localStorage.setItem(STORAGE_KEY, JSON.stringify({ dark: false, accent: 'teal' }))
      vi.mocked(profileApi.updateProfile).mockRejectedValue(new Error('boom'))
      const store = useAppearanceStore()

      await store.syncWithAccount('blue')

      expect(store.accent).toBe('teal')
      expect(store.accentSynced).toBe(false)
    })

    it('treats a cache this client wrote before any sync as no choice', async () => {
      localStorage.setItem(
        STORAGE_KEY,
        JSON.stringify({ dark: true, accent: 'blue', accentSynced: false }),
      )
      const store = useAppearanceStore()

      await store.syncWithAccount('indigo')

      expect(profileApi.updateProfile).not.toHaveBeenCalled()
      expect(store.accent).toBe('indigo')
    })

    it('keeps an accent picked while the profile was loading', async () => {
      const store = useAppearanceStore()

      const pending = store.setAccent('yellow')
      await store.syncWithAccount('indigo')
      await pending

      expect(store.accent).toBe('yellow')
      expect(store.accentSynced).toBe(true)
    })

    it('tries the one-time push only once per tab', async () => {
      localStorage.setItem(STORAGE_KEY, JSON.stringify({ dark: false, accent: 'teal' }))
      vi.mocked(profileApi.updateProfile).mockRejectedValue(new Error('boom'))
      const store = useAppearanceStore()

      await store.syncWithAccount('blue')
      await store.syncWithAccount('yellow')

      expect(profileApi.updateProfile).toHaveBeenCalledOnce()
      expect(store.accent).toBe('yellow')
    })

    it('ignores an accent the client does not know', async () => {
      const store = useAppearanceStore()

      await store.syncWithAccount('magenta')

      expect(store.accent).toBe('blue')
      expect(store.accentSynced).toBe(false)
    })
  })
})
