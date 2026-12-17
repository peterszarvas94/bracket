import { defineConfig } from 'astro/config'
import { copyFileSync } from 'node:fs'
import { hostname } from 'node:os'
import { satteri } from '@astrojs/markdown-satteri'
import starlight from '@astrojs/starlight'
import docs from '@peterszarvas94/docs'
import { base, docsLinks } from '@peterszarvas94/docs/paths'
import compatibility from './compatibility.mjs'

const api = `http://127.0.0.1:${process.env.API_PORT || 4332}`
const site = process.env.DOCS_SITE || (base ? 'https://hypernova.studio' : 'https://bracket.peterszarvas.hu')
copyFileSync('node_modules/@peterszarvas94/docs/src/fonts/OFL.txt', 'public/site/OpenMono-LICENSE.txt')

// Keep the copied starter command on the same origin as the download link.
const starter = {
  name: 'starter-command',
  code(node) {
    if (node.lang === 'sh') {
      return { ...node, value: node.value.replace('https://bracket.peterszarvas.hu/new/', `${site}${base}/new/`) }
    }
  },
}

// Keep wide Markdown tables keyboard-scrollable on narrow screens.
const scrollableTables = {
  name: 'scrollable-tables',
  element: {
    filter: ['table'],
    visit(node) {
      return {
        type: 'element',
        tagName: 'div',
        properties: { class: 'table-scroll', tabindex: 0, role: 'region', 'aria-labelledby': '_top' },
        children: [node],
      }
    },
  },
}

export default defineConfig({
  site,
  base: base || '/',
  markdown: { processor: satteri({ mdastPlugins: [docsLinks, starter], hastPlugins: [scrollableTables] }) },
  devToolbar: { enabled: false },
  integrations: [
    compatibility,
    starlight({
      title: 'Bracket',
      logo: { src: '../assets/bracket.svg', alt: '' },
      favicon: '/assets/bracket.svg',
      social: [{ icon: 'github', label: 'GitHub', href: 'https://github.com/peterszarvas94/bracket' }],
      plugins: [docs()],
      customCss: ['./src/brand.css'],
      components: {
        SiteTitle: '@peterszarvas94/docs/StudioTitle.astro',
        PageFrame: './src/AnchoredFrame.astro',
        PageTitle: './src/PageTitle.astro',
      },
      head: [{
        tag: 'script',
        content: `try {
          const theme = localStorage.getItem('bracket-theme')
          if (!localStorage.getItem('starlight-theme') && (theme === 'light' || theme === 'dark')) {
            localStorage.setItem('starlight-theme', theme)
          }
          localStorage.removeItem('bracket-theme')
        } catch {}`,
      }],
      sidebar: [
        { label: 'Guide', items: [{ autogenerate: { directory: 'docs' } }] },
        { label: 'Reference', items: [{ autogenerate: { directory: 'reference' } }] },
        { label: 'Examples', items: [{ autogenerate: { directory: 'examples' } }] },
        { label: 'Plugins', items: [{ autogenerate: { directory: 'plugins' } }] },
      ],
    }),
  ],
  server: { host: '::', allowedHosts: [process.env.DOCS_HOST || hostname()] },
  vite: {
    server: {
      strictPort: true,
      fs: { allow: ['.', '../assets/bracket.svg'] },
      proxy: {
        '/new/': api,
        '/source/': api,
        '/assets/bracket.svg': api,
        '/site/shared/site.css': api,
        '/site/bracket.css': api,
        '/healthz': api,
        '^/(reference/(extensions|datastar)|docs/live-updates|examples/live-books)/?(\\?|$)': api,
      },
    },
  },
})
