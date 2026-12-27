import { describe, expect, it } from 'vitest'
import { camelize, capitalize, createApp } from 'vue'
import { buefy } from './buefy'

const sources = Object.values(
  import.meta.glob<string>(['../**/*.{ts,vue}', '!../**/*.test.ts'], {
    query: '?raw',
    import: 'default',
    eager: true,
  }),
)

function namesMatching(pattern: RegExp): string[] {
  return [
    ...new Set(
      sources.flatMap((source) => [...source.matchAll(pattern)].map((match) => match[1]!)),
    ),
  ].sort()
}

const app = createApp({})
app.use(buefy)

describe('buefy plugins', () => {
  it.each(namesMatching(/<(b-[a-z-]+)/g))('registers <%s>', (tag) => {
    expect(app.component(capitalize(camelize(tag)))).toBeDefined()
  })

  it.each(namesMatching(/\buse(Toast|Dialog|Loading|Modal|Notification|Snackbar)\(/g))(
    'provides use%s()',
    (name) => {
      expect(app.config.globalProperties.$buefy).toHaveProperty(name.toLowerCase())
    },
  )
})
