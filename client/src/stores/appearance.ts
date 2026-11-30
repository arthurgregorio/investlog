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

function load(): Persisted & { preReleaseCache: boolean } {
  const fallback = { dark: false, accent: 'blue' as AccentKey, accentSynced: false }
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return { ...fallback, preReleaseCache: false }
    const stored = JSON.parse(raw) as Partial<Persisted>
    const preReleaseCache = isAccent(stored.accent) && !('accentSynced' in stored)
    return {
      dark: typeof stored.dark === 'boolean' ? stored.dark : fallback.dark,
      accent: isAccent(stored.accent) ? stored.accent : fallback.accent,
      accentSynced: stored.accentSynced === true,
      preReleaseCache,
    }
  } catch {
    return { ...fallback, preReleaseCache: false }
  }
}

export const useAppearanceStore = defineStore('appearance', () => {
  const initial = load()
  const dark = ref<boolean>(initial.dark)
  const accent = ref<AccentKey>(initial.accent)
  const accentSynced = ref<boolean>(initial.accentSynced)
  let preReleaseCache = initial.preReleaseCache
  let accentChangedByUser = false

  function toggleDark() {
    dark.value = !dark.value
  }

  async function setAccent(value: AccentKey) {
    if (value === accent.value) return
    const previous = accent.value
    accentChangedByUser = true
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
      preReleaseCache && !accentChangedByUser && accent.value !== accountAccent
    preReleaseCache = false
    if (pushCachedAccent) {
      await profileApi
        .updateProfile({ accentColor: accent.value })
        .then(() => {
          accentSynced.value = true
        })
        .catch(() => undefined)
      return
    }
    accentSynced.value = true
    if (!accentChangedByUser) accent.value = accountAccent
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
