import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import { reloadOnPreloadError } from './reloadOnPreloadError'

const Page = { template: '<div />' }

function createTestRouter() {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: Page },
      { path: '/wallets', component: Page },
    ],
  })
}

function failPreload() {
  window.dispatchEvent(new Event('vite:preloadError'))
}

describe('reloadOnPreloadError', () => {
  const reload = vi.fn()
  const listeners: EventListener[] = []
  const addEventListener = window.addEventListener.bind(window)

  beforeEach(() => {
    sessionStorage.clear()
    reload.mockReset()
    window.history.replaceState(null, '', '/')
    vi.stubGlobal('location', {
      get pathname() {
        return document.location.pathname
      },
      get search() {
        return document.location.search
      },
      get hash() {
        return document.location.hash
      },
      reload,
    })
    vi.spyOn(window, 'addEventListener').mockImplementation((type, listener) => {
      listeners.push(listener as EventListener)
      addEventListener(type, listener)
    })
  })

  afterEach(() => {
    listeners.splice(0).forEach((listener) => {
      window.removeEventListener('vite:preloadError', listener)
    })
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
  })

  it('reloads at the page the user was opening', async () => {
    const router = createTestRouter()
    reloadOnPreloadError(router, 'build-a')
    await router.push('/wallets')

    failPreload()

    expect(document.location.pathname).toBe('/wallets')
    expect(reload).toHaveBeenCalledOnce()
  })

  it('reloads the current page when the failure comes before any navigation', () => {
    reloadOnPreloadError(createTestRouter(), 'build-a')

    failPreload()

    expect(document.location.pathname).toBe('/')
    expect(reload).toHaveBeenCalledOnce()
  })

  it('reloads only once for the same build', async () => {
    const router = createTestRouter()
    reloadOnPreloadError(router, 'build-a')

    failPreload()
    failPreload()

    expect(reload).toHaveBeenCalledOnce()
  })

  it('reloads again after a later deploy', () => {
    sessionStorage.setItem('investlog.reloadedBuilds', JSON.stringify(['build-a']))
    reloadOnPreloadError(createTestRouter(), 'build-b')

    failPreload()

    expect(reload).toHaveBeenCalledOnce()
    expect(JSON.parse(sessionStorage.getItem('investlog.reloadedBuilds')!)).toEqual([
      'build-a',
      'build-b',
    ])
  })

  it('does not reload when the session storage is unavailable, so it cannot loop', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('denied')
    })
    reloadOnPreloadError(createTestRouter(), 'build-a')

    failPreload()

    expect(reload).not.toHaveBeenCalled()
  })
})
