import { defineStore } from 'pinia'
import { profileApi } from '@/api/profile'
import { useLazyResource } from '@/composables/useLazyResource'
import type { NotificationPreferencesRequest, NotificationPreferencesResponse } from '@/types'

export const useNotificationPreferencesStore = defineStore('notificationPreferences', () => {
  const {
    data: preferences,
    loading,
    error,
    refresh: load,
    set,
    reset,
  } = useLazyResource<NotificationPreferencesResponse | null>(
    () => profileApi.getNotificationPreferences(),
    () => null,
  )

  async function save(request: NotificationPreferencesRequest) {
    set(await profileApi.updateNotificationPreferences(request))
  }

  return { preferences, loading, error, load, save, reset }
})
