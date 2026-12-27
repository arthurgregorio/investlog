import { defineStore } from 'pinia'
import { mailSettingsApi } from '@/api/mailSettings'
import { useLazyResource } from '@/composables/useLazyResource'
import type { MailSettingsRequest, MailSettingsResponse } from '@/types'

export const useMailSettingsStore = defineStore('mailSettings', () => {
  const {
    data: settings,
    loading,
    error,
    refresh: load,
    set,
    reset,
  } = useLazyResource<MailSettingsResponse | null>(
    () => mailSettingsApi.get(),
    () => null,
  )

  async function save(request: MailSettingsRequest) {
    set(await mailSettingsApi.save(request))
  }

  async function setEnabled(enabled: boolean) {
    set(await mailSettingsApi.setEnabled(enabled))
  }

  return { settings, loading, error, load, save, setEnabled, reset }
})
