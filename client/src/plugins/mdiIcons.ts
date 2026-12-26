import { ConfigProgrammatic } from 'buefy'
import type { App } from 'vue'
import MdiIcon from '@/components/ui/MdiIcon.vue'

export const mdiIcons = {
  install(app: App) {
    app.component('MdiIcon', MdiIcon)
    ConfigProgrammatic.setOptions({ defaultIconComponent: 'MdiIcon' })
  },
}
