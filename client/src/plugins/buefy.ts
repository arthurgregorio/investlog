import {
  Autocomplete,
  Button,
  Checkbox,
  ConfigProgrammatic,
  Datepicker,
  Dialog,
  Dropdown,
  Field,
  Icon,
  Input,
  Loading,
  Message,
  Modal,
  Notification,
  Pagination,
  Radio,
  Select,
  Sidebar,
  Switch,
  Tabs,
  Tag,
  Toast,
  Tooltip,
} from 'buefy'
import type { App } from 'vue'

const plugins = [
  Autocomplete,
  Button,
  Checkbox,
  Datepicker,
  Dialog,
  Dropdown,
  Field,
  Icon,
  Input,
  Loading,
  Message,
  Modal,
  Notification,
  Pagination,
  Radio,
  Select,
  Sidebar,
  Switch,
  Tabs,
  Tag,
  Toast,
  Tooltip,
]

export const buefy = {
  install(app: App) {
    ConfigProgrammatic.setOptions({ defaultIconPack: 'mdi' })
    plugins.forEach((plugin) => app.use(plugin))
  },
}
