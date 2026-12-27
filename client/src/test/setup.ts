import { afterEach } from 'vitest'
import { config, enableAutoUnmount } from '@vue/test-utils'
import { buefy } from '@/plugins/buefy'

config.global.plugins = [buefy]

enableAutoUnmount(afterEach)

afterEach(() => {
  // b-dropdown's append-to-body teleports outside the wrapper, so each mount leaves
  // nodes behind unless we clear the body between tests.
  document.body.innerHTML = ''
})
