import { effectScope } from 'vue'
import { describe, expect, it } from 'vitest'
import { useIsPhone } from '@/composables/useIsPhone'
import { setPhoneViewport } from '@/test/viewport'

describe('useIsPhone', () => {
  it('reads the viewport and follows its changes', () => {
    const scope = effectScope()
    const isPhone = scope.run(() => useIsPhone())!

    expect(isPhone.value).toBe(false)
    setPhoneViewport(true)
    expect(isPhone.value).toBe(true)
    setPhoneViewport(false)
    expect(isPhone.value).toBe(false)

    scope.stop()
  })

  it('stops listening once its scope is disposed', () => {
    const scope = effectScope()
    const isPhone = scope.run(() => useIsPhone())!

    scope.stop()
    setPhoneViewport(true)

    expect(isPhone.value).toBe(false)
  })
})
