import { describe, expect, it } from 'vitest'
import { MDI_ICONS } from './mdiIcons'

const sources = Object.values(
  import.meta.glob<string>(['../../**/*.{ts,vue}', '!../../**/*.test.ts'], {
    query: '?raw',
    import: 'default',
    eager: true,
  }),
).join('\n')

const staticNames = sources.matchAll(/(?<![\w:-])(?:icon|icon-left|icon-right)="([a-z0-9-]+)"/g)
const declaredNames = sources.matchAll(/\bicon: '([a-z0-9-]+)'/g)
const boundNames = [...sources.matchAll(/:(?:icon|icon-left|icon-right)="([^"]*)"/g)].flatMap(
  (binding) => [...binding[1]!.matchAll(/[?:] '([a-z0-9-]+)'/g)],
)
const namesUsedInsideBuefy = [
  'alert',
  'alert-circle',
  'check',
  'check-circle',
  'chevron-left',
  'chevron-right',
  'eye',
  'eye-off',
  'information',
]

const usedNames = [
  ...new Set([
    ...[...staticNames, ...declaredNames, ...boundNames].map((match) => match[1]!),
    ...namesUsedInsideBuefy,
  ]),
].sort()

describe('mdiIcons', () => {
  it.each(usedNames)('has "%s"', (name) => {
    expect(Object.keys(MDI_ICONS)).toContain(name)
  })
})
