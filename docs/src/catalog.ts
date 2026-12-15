import { coverage } from './coverage'
import { platforms } from './platforms'

export type PlatformFamily = {
  name: string
  rows: [name: string, ios: string | null, android: string | null, web: string | null][]
}

export const examples = {
  reading: ['Reading list', '/examples'],
  kyoto: ['Kyoto', '/examples/kyoto'],
  'book-club': ['Book club', '/examples/book-club'],
} as const

export const statuses = ['Core', 'Runtime', 'Controls', 'Example', 'Host', 'Internal', 'None'] as const
type Support = typeof statuses[number]
export type Coverage = {
  ios: Support
  android: Support
  detail: string
  hxml?: string
  example?: keyof typeof examples
  href?: string
  limited?: boolean
}

const missing: Coverage = { ios: 'None', android: 'None', detail: '' }
const names = new Set<string>()
export const catalog = platforms.map(({ name, rows }) => ({
  name,
  rows: rows.map(([component, ...apis]) => {
    if (names.has(component)) throw new Error(`Duplicate component: ${component}`)
    names.add(component)
    const builtIn = apis.map((api, i) => api && !api.startsWith('+') ? 'scw'[i] : '').join('')
    return { component, apis, builtIn, ...(coverage[component] ?? missing) }
  }),
}))
for (const name of Object.keys(coverage)) {
  if (!names.has(name)) throw new Error(`Unknown component: ${name}`)
}
