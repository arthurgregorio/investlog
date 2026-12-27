import { apiClient } from './client'
import type {
  NotificationPreferencesRequest,
  NotificationPreferencesResponse,
  ProfileResponse,
  ProfileUpdateRequest,
} from '@/types'
import { FAILURE_SHOWN_ON_SCREEN } from './errorDisplay'
import type { ErrorDisplay } from './errorDisplay'

export const profileApi = {
  getProfile(): Promise<ProfileResponse> {
    return apiClient.get<ProfileResponse>('/profile').then((response) => response.data)
  },
  updateProfile(request: ProfileUpdateRequest): Promise<ProfileResponse> {
    return apiClient.patch<ProfileResponse>('/profile', request).then((response) => response.data)
  },
  changePassword(currentPassword: string, newPassword: string): Promise<void> {
    return apiClient
      .patch(
        '/profile/password',
        { currentPassword, newPassword },
        { inlineErrorStatuses: [400], answersUnauthorized: true },
      )
      .then(() => undefined)
  },
  getNotificationPreferences(): Promise<NotificationPreferencesResponse> {
    return apiClient
      .get<NotificationPreferencesResponse>('/profile/notifications', FAILURE_SHOWN_ON_SCREEN)
      .then((response) => response.data)
  },
  updateNotificationPreferences(
    request: NotificationPreferencesRequest,
    display?: ErrorDisplay,
  ): Promise<NotificationPreferencesResponse> {
    return apiClient
      .put<NotificationPreferencesResponse>('/profile/notifications', request, display)
      .then((response) => response.data)
  },
}
