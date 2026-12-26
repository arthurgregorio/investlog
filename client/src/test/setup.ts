import { afterEach } from 'vitest'
import { config } from '@vue/test-utils'
import Buefy from 'buefy'
import { mdiIcons } from '@/plugins/mdiIcons'

config.global.plugins = [Buefy, mdiIcons]

afterEach(() => {
  // b-dropdown's append-to-body teleports outside the wrapper, so each mount leaves
  // nodes behind unless we clear the body between tests.
  document.body.innerHTML = ''
})
