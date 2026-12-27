import { PHONE_MEDIA_QUERY } from '@/composables/useIsPhone'

type Listener = (event: MediaQueryListEvent) => void

const listeners = new Set<Listener>()
let isPhone = false

export function setPhoneViewport(value: boolean) {
  isPhone = value
  for (const listener of listeners) listener({ matches: value } as MediaQueryListEvent)
}

export function installViewport() {
  isPhone = false
  listeners.clear()
  window.matchMedia = (query: string) =>
    ({
      media: query,
      get matches() {
        return isPhone && query === PHONE_MEDIA_QUERY
      },
      addEventListener: (_type: string, listener: Listener) => listeners.add(listener),
      removeEventListener: (_type: string, listener: Listener) => listeners.delete(listener),
    }) as unknown as MediaQueryList
}
