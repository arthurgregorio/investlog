import { describe, expect, it } from 'vitest'
import { AxiosError, type AxiosAdapter } from 'axios'
import { apiClient } from './client'
import { walletDetailApi } from './walletDetail'

function answerWith(status: number, data: unknown): AxiosAdapter {
  return (config) => {
    const response = { status, statusText: '', headers: {}, config, data }
    return config.validateStatus!(status)
      ? Promise.resolve(response)
      : Promise.reject(new AxiosError('Request failed', String(status), config, null, response))
  }
}

describe('walletDetailApi', () => {
  it('returns the detail of a wallet', async () => {
    apiClient.defaults.adapter = answerWith(200, { id: 'wallet-1' })

    await expect(walletDetailApi.get('wallet-1')).resolves.toEqual({ id: 'wallet-1' })
  })

  it.each([404, 400])('answers nothing, without an error, to a %i', async (status) => {
    apiClient.defaults.adapter = answerWith(status, { detail: 'Carteira não encontrada' })

    await expect(walletDetailApi.get('nao-existe')).resolves.toBeNull()
  })
})
