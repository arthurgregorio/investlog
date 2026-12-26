import type { Router } from 'vue-router'

const RELOADED_BUILDS_KEY = 'investlog.reloadedBuilds'

export function reloadOnPreloadError(router: Router, build: string = import.meta.url) {
  let destination: string | undefined

  router.beforeEach((to) => {
    destination = to.fullPath
  })

  window.addEventListener('vite:preloadError', () => {
    if (!claimReload(build)) return

    if (destination) {
      const href = router.resolve(destination).href
      const { pathname, search, hash } = window.location
      if (href !== `${pathname}${search}${hash}`) window.history.pushState(null, '', href)
    }
    window.location.reload()
  })
}

function claimReload(build: string): boolean {
  try {
    const reloadedBuilds: string[] = JSON.parse(sessionStorage.getItem(RELOADED_BUILDS_KEY) ?? '[]')
    if (reloadedBuilds.includes(build)) return false
    sessionStorage.setItem(RELOADED_BUILDS_KEY, JSON.stringify([...reloadedBuilds, build]))
    return true
  } catch {
    return false
  }
}
