import { afterEach } from 'vitest'
import { config, enableAutoUnmount } from '@vue/test-utils'
import { buefy } from '@/plugins/buefy'
import { mdiIcons } from '@/plugins/mdiIcons'

config.global.plugins = [buefy, mdiIcons]

enableAutoUnmount(afterEach)

afterEach(() => {
  // b-dropdown's append-to-body teleports outside the wrapper, so each mount leaves
  // nodes behind unless we clear the body between tests.
  document.body.innerHTML = ''
})
