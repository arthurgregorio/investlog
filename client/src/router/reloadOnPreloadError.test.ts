import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import { reloadOnPreloadError } from './reloadOnPreloadError'

const { openToast } = vi.hoisted(() => ({ openToast: vi.fn() }))

vi.mock('buefy', () => ({
  ToastProgrammatic: class {
    open = openToast
  },
}))

const Page = { template: '<div />' }

function createTestRouter() {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: Page },
      { path: '/wallets', component: Page },
      { path: '/missing', component: () => Promise.reject(new Error('missing chunk')) },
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
    openToast.mockReset()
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

  it('reloads again for the same build once a page has opened in between', async () => {
    const router = createTestRouter()
    reloadOnPreloadError(router, 'build-a')
    failPreload()

    await router.push('/wallets')
    failPreload()

    expect(reload).toHaveBeenCalledTimes(2)
  })

  it('does not reload again when the page it reloaded for still fails to open', async () => {
    sessionStorage.setItem('investlog.reloadedBuilds', JSON.stringify(['build-a']))
    const router = createTestRouter()
    router.onError(() => failPreload())
    reloadOnPreloadError(router, 'build-a')

    await expect(router.push('/missing')).rejects.toThrow('missing chunk')

    expect(reload).not.toHaveBeenCalled()
  })

  it('keeps the claim when a navigation is turned away', async () => {
    const router = createTestRouter()
    router.beforeEach((to) => to.path !== '/wallets')
    reloadOnPreloadError(router, 'build-a')
    await router.push('/')
    failPreload()

    await router.push('/wallets')
    failPreload()

    expect(reload).toHaveBeenCalledOnce()
  })

  it('tells the user once per failure when it does not reload', () => {
    reloadOnPreloadError(createTestRouter(), 'build-a')

    failPreload()
    expect(openToast).not.toHaveBeenCalled()

    failPreload()
    failPreload()

    expect(openToast).toHaveBeenCalledTimes(2)
    expect(openToast).toHaveBeenCalledWith(
      expect.objectContaining({
        message: 'Não foi possível abrir a página. Verifique sua conexão e tente de novo.',
        type: 'is-danger',
      }),
    )
  })

  it('does not reload while offline, and still can once back online', () => {
    const online = vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false)
    reloadOnPreloadError(createTestRouter(), 'build-a')

    failPreload()

    expect(reload).not.toHaveBeenCalled()
    expect(openToast).toHaveBeenCalledOnce()

    online.mockReturnValue(true)
    failPreload()

    expect(reload).toHaveBeenCalledOnce()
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
