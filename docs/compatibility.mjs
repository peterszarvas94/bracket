import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const source = fileURLToPath(new URL('../COMPATIBILITY.md', import.meta.url))
const directory = new URL('./src/content/docs/reference/', import.meta.url)
// Slugs belong to the public API, independent of the chapter titles.
const files = ['index', 'recovery', 'go-and-templ']

function generate() {
  const chapters = readFileSync(source, 'utf8').split(/^## /m).slice(1)
  if (chapters.length !== files.length) throw new Error('Update the COMPATIBILITY.md chapter mapping')
  mkdirSync(directory, { recursive: true })
  chapters.forEach((chapter, i) => {
    const [title, ...lines] = chapter.split('\n')
    const body = lines.join('\n').trim().replace(/^### /gm, '## ')
      .replaceAll('](examples/', '](/source/examples/')
    if (!title || !body) throw new Error(`Empty compatibility chapter ${i + 1}`)
    const target = new URL(`${files[i]}.md`, directory)
    const page = `---\ntitle: ${JSON.stringify(title.trim())}\nsidebar:\n  order: ${i + 1}\n---\n\n${body}\n`
    if (!existsSync(target) || readFileSync(target, 'utf8') !== page) writeFileSync(target, page)
  })
}

export default {
  name: 'bracket-compatibility',
  hooks: {
    'astro:config:setup': generate,
    'astro:server:setup'({ server }) {
      server.watcher.add(source)
      server.watcher.on('change', (path) => {
        if (path === source) generate()
      })
    },
  },
}
