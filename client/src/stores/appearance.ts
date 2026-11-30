/* Appearance preferences — theme (dark) + accent color.
   The accent lives on the account; localStorage is its pre-login cache, the dark flag's only home. */
import { defineStore } from 'pinia'
import { ref, watch } from 'vue'
import { profileApi } from '@/api/profile'
import type { AccentKey } from '@/types'

const STORAGE_KEY = 'investlog.appearance'
const VALID_ACCENTS: AccentKey[] = ['blue', 'indigo', 'teal', 'yellow']

interface Persisted {
  dark: boolean
  accent: AccentKey
  accentSynced: boolean
}

function isAccent(value: unknown): value is AccentKey {
  return VALID_ACCENTS.includes(value as AccentKey)
}

function load(): Persisted & { hasStoredAccent: boolean } {
  const fallback = { dark: false, accent: 'blue' as AccentKey, accentSynced: false }
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return { ...fallback, hasStoredAccent: false }
    const stored = JSON.parse(raw) as Partial<Persisted>
    const hasStoredAccent = isAccent(stored.accent)
    return {
      dark: typeof stored.dark === 'boolean' ? stored.dark : fallback.dark,
      accent: isAccent(stored.accent) ? stored.accent : fallback.accent,
      accentSynced: stored.accentSynced === true,
      hasStoredAccent,
    }
  } catch {
    return { ...fallback, hasStoredAccent: false }
  }
}

export const useAppearanceStore = defineStore('appearance', () => {
  const initial = load()
  const dark = ref<boolean>(initial.dark)
  const accent = ref<AccentKey>(initial.accent)
  const accentSynced = ref<boolean>(initial.accentSynced)
  const hasStoredAccent = initial.hasStoredAccent

  function toggleDark() {
    dark.value = !dark.value
  }

  async function setAccent(value: AccentKey) {
    if (value === accent.value) return
    const previous = accent.value
    accent.value = value
    try {
      await profileApi.updateProfile({ accentColor: value })
      accentSynced.value = true
    } catch {
      accent.value = previous
    }
  }

  async function syncWithAccount(accountAccent: string) {
    if (!isAccent(accountAccent)) return
    const pushCachedAccent =
      !accentSynced.value && hasStoredAccent && accent.value !== accountAccent
    if (pushCachedAccent) {
      try {
        await profileApi.updateProfile({ accentColor: accent.value })
        accentSynced.value = true
      } catch {
        return
      }
      return
    }
    accentSynced.value = true
    accent.value = accountAccent
  }

  watch(
    [dark, accent, accentSynced],
    () => {
      try {
        localStorage.setItem(
          STORAGE_KEY,
          JSON.stringify({
            dark: dark.value,
            accent: accent.value,
            accentSynced: accentSynced.value,
          }),
        )
      } catch {
        /* ignore quota / privacy-mode errors */
      }
    },
    { flush: 'post' },
  )

  return { dark, accent, accentSynced, toggleDark, setAccent, syncWithAccount }
})
