import { defineStore } from 'pinia'
import { profileApi } from '@/api/profile'
import { useLazyResource } from '@/composables/useLazyResource'
import type { NotificationPreferencesRequest, NotificationPreferencesResponse } from '@/types'
import type { ErrorDisplay } from '@/api/errorDisplay'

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

  async function save(request: NotificationPreferencesRequest, display?: ErrorDisplay) {
    set(await profileApi.updateNotificationPreferences(request, display))
  }

  return { preferences, loading, error, load, save, reset }
})
