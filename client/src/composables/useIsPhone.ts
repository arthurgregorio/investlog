import { onScopeDispose, readonly, ref } from 'vue'

export const PHONE_MEDIA_QUERY = 'screen and (max-width: 768px)'

export function useIsPhone() {
  const mediaQuery = window.matchMedia(PHONE_MEDIA_QUERY)
  const isPhone = ref(mediaQuery.matches)

  function update(event: MediaQueryListEvent) {
    isPhone.value = event.matches
  }

  mediaQuery.addEventListener('change', update)
  onScopeDispose(() => mediaQuery.removeEventListener('change', update))

  return readonly(isPhone)
}
