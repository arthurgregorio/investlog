import { describe, expect, it, vi } from 'vitest'
import { useLazyResource } from './useLazyResource'

function deferredFetcher() {
  const requests: {
    resolve: (value: string) => void
    reject: (reason: Error) => void
  }[] = []
  const fetcher = vi.fn(
    () =>
      new Promise<string>((resolve, reject) => {
        requests.push({ resolve, reject })
      }),
  )
  return { fetcher, requests }
}

function setUp() {
  const { fetcher, requests } = deferredFetcher()
  const resource = useLazyResource(fetcher, () => 'initial')
  return { fetcher, requests, resource }
}

describe('useLazyResource', () => {
  it('sends one request for two simultaneous load() calls', async () => {
    const { fetcher, requests, resource } = setUp()

    const first = resource.load()
    const second = resource.load()
    requests[0].resolve('value')
    await Promise.all([first, second])

    expect(fetcher).toHaveBeenCalledOnce()
    expect(resource.data.value).toBe('value')
    expect(resource.loaded.value).toBe(true)
    expect(resource.loading.value).toBe(false)
  })

  it('does nothing on load() once loaded', async () => {
    const { fetcher, requests, resource } = setUp()

    const first = resource.load()
    requests[0].resolve('value')
    await first
    await resource.load()

    expect(fetcher).toHaveBeenCalledOnce()
  })

  it('joins a load() in flight on revalidate(), and fetches again once loaded', async () => {
    const { fetcher, requests, resource } = setUp()

    const loading = resource.load()
    const joined = resource.revalidate()
    requests[0].resolve('first')
    await Promise.all([loading, joined])

    expect(fetcher).toHaveBeenCalledOnce()

    const again = resource.revalidate()
    expect(resource.loaded.value).toBe(true)
    requests[1].resolve('second')
    await again

    expect(resource.data.value).toBe('second')
  })

  it('sends its own request on refresh() and ignores the older response', async () => {
    const { fetcher, requests, resource } = setUp()

    const older = resource.load()
    const newer = resource.refresh()
    requests[1].resolve('after the change')
    await newer
    requests[0].resolve('before the change')
    await older

    expect(fetcher).toHaveBeenCalledTimes(2)
    expect(resource.data.value).toBe('after the change')
    expect(resource.loading.value).toBe(false)
  })

  it('keeps a superseded caller waiting for the newest response', async () => {
    const { requests, resource } = setUp()
    const settled = vi.fn()

    const older = resource.load().then(settled)
    const newer = resource.refresh()
    requests[0].resolve('before the change')
    await Promise.resolve()

    expect(settled).not.toHaveBeenCalled()
    expect(resource.data.value).toBe('initial')

    requests[1].resolve('after the change')
    await Promise.all([older, newer])
    expect(settled).toHaveBeenCalledOnce()
  })

  it('ignores the failure of an older request', async () => {
    const { requests, resource } = setUp()

    const older = resource.load()
    const newer = resource.refresh()
    requests[0].reject(new Error('stale'))
    requests[1].resolve('value')
    await Promise.all([older, newer])

    expect(resource.error.value).toBeNull()
    expect(resource.loaded.value).toBe(true)
  })

  it('discards a pending response on reset()', async () => {
    const { fetcher, requests, resource } = setUp()

    const pending = resource.load()
    resource.reset()
    requests[0].resolve('after logout')
    await pending

    expect(resource.data.value).toBe('initial')
    expect(resource.loaded.value).toBe(false)
    expect(resource.loading.value).toBe(false)

    resource.load()
    expect(fetcher).toHaveBeenCalledTimes(2)
  })

  it('discards a pending response on invalidate() and keeps the data', async () => {
    const { fetcher, requests, resource } = setUp()
    const first = resource.load()
    requests[0].resolve('kept')
    await first

    const pending = resource.refresh()
    resource.invalidate()
    requests[1].resolve('before the change')
    await pending

    expect(resource.data.value).toBe('kept')
    expect(resource.loaded.value).toBe(false)
    resource.load()
    expect(fetcher).toHaveBeenCalledTimes(3)
  })

  it('records a failure without rejecting and allows another load()', async () => {
    const { fetcher, requests, resource } = setUp()
    const failure = new Error('offline')

    const failed = resource.load()
    requests[0].reject(failure)
    await failed

    expect(resource.error.value).toBe(failure)
    expect(resource.loaded.value).toBe(false)
    expect(resource.loading.value).toBe(false)

    const retried = resource.load()
    expect(resource.error.value).toBeNull()
    requests[1].resolve('value')
    await retried

    expect(fetcher).toHaveBeenCalledTimes(2)
    expect(resource.loaded.value).toBe(true)
  })

  it('stops being loaded when a refresh() fails', async () => {
    const { requests, resource } = setUp()
    const first = resource.load()
    requests[0].resolve('value')
    await first

    const failed = resource.refresh()
    requests[1].reject(new Error('offline'))
    await failed

    expect(resource.loaded.value).toBe(false)
    expect(resource.data.value).toBe('value')
  })

  it('takes a value handed to set() over a response still in flight', async () => {
    const { requests, resource } = setUp()

    const pending = resource.load()
    resource.set('handed')
    requests[0].resolve('slow')
    await pending

    expect(resource.data.value).toBe('handed')
    expect(resource.loaded.value).toBe(true)
  })
})
