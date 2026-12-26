import { ToastProgrammatic } from 'buefy'
import type { Router } from 'vue-router'

const RELOADED_BUILDS_KEY = 'investlog.reloadedBuilds'
const OPEN_FAILED_MESSAGE =
  'Não foi possível abrir a página. Verifique sua conexão e tente de novo.'

export function reloadOnPreloadError(router: Router, build: string = import.meta.url) {
  const toast = new ToastProgrammatic()
  let destination: string | undefined

  router.beforeEach((to) => {
    destination = to.fullPath
  })

  router.afterEach((_to, _from, failure) => {
    if (!failure) releaseReload(build)
  })

  window.addEventListener('vite:preloadError', () => {
    if (!navigator.onLine || !claimReload(build)) {
      toast.open({ message: OPEN_FAILED_MESSAGE, type: 'is-danger', duration: 4000 })
      return
    }

    if (destination) {
      const href = router.resolve(destination).href
      const { pathname, search, hash } = window.location
      if (href !== `${pathname}${search}${hash}`) window.history.pushState(null, '', href)
    }
    window.location.reload()
  })
}

function readReloadedBuilds(): string[] {
  return JSON.parse(sessionStorage.getItem(RELOADED_BUILDS_KEY) ?? '[]')
}

function writeReloadedBuilds(reloadedBuilds: string[]) {
  sessionStorage.setItem(RELOADED_BUILDS_KEY, JSON.stringify(reloadedBuilds))
}

function claimReload(build: string): boolean {
  try {
    const reloadedBuilds = readReloadedBuilds()
    if (reloadedBuilds.includes(build)) return false
    writeReloadedBuilds([...reloadedBuilds, build])
    return true
  } catch {
    return false
  }
}

function releaseReload(build: string) {
  try {
    writeReloadedBuilds(readReloadedBuilds().filter((reloaded) => reloaded !== build))
  } catch {
    return
  }
}
