import { defineStore } from 'pinia'
import { profileApi } from '@/api/profile'
import { useLazyResource } from '@/composables/useLazyResource'
import type { ProfileResponse } from '@/types'

export const useProfileStore = defineStore('profile', () => {
  const {
    data: profile,
    loaded,
    loading,
    error,
    load,
    set,
    reset,
  } = useLazyResource<ProfileResponse | null>(
    () => profileApi.getProfile(),
    () => null,
  )

  return { profile, loaded, loading, error, load, set, reset }
})
