const theme = document.querySelector("#theme")
const scheme = document.querySelector('meta[name="color-scheme"]')
const next = { "light dark": "light", light: "dark", dark: "light dark" }
function labelTheme() {
  const choice = next[scheme.content]
  theme.ariaLabel = `Use ${choice === "light dark" ? "system" : choice} theme`
}
theme.hidden = false
labelTheme()
theme.addEventListener("click", () => {
  scheme.content = next[scheme.content]
  labelTheme()
  try { localStorage.setItem("bracket-theme", scheme.content) } catch {}
})

const preview = document.querySelector("#preview")
if (preview) {
  const screens = document.querySelectorAll(".devices img")
  const descriptions = {
    explore: "Kyoto guide with a featured district, favorite places and bottom navigation",
    menu: "Sort places by guide order or name",
    details: "Fushimi Inari details in a bottom sheet",
  }
  const buttons = preview.querySelectorAll("button")
  for (const button of buttons) {
    button.addEventListener("click", () => {
      for (const choice of buttons) choice.ariaPressed = String(choice === button)
      for (const screen of screens) {
        screen.src = `/site/kyoto/${screen.dataset.platform}-${button.value}.png`
        screen.alt = descriptions[button.value]
      }
    })
  }
  preview.hidden = false
}

const sidebar = document.querySelector("#sidebar")
if (sidebar && "popover" in HTMLElement.prototype) {
  const compact = matchMedia("(max-width: 860px)")
  function layout() {
    document.querySelector(".sidebar-toggle").hidden = !compact.matches
    sidebar.toggleAttribute("popover", compact.matches)
  }
  layout()
  compact.addEventListener("change", layout)
}

const filters = document.querySelector("#filters")
if (filters) {
  const tables = document.querySelectorAll("#matrix table")
  const initial = new URLSearchParams(location.search)
  for (const field of filters.querySelectorAll("[name]")) {
    if (initial.has(field.name)) field.value = initial.get(field.name)
    if (field.selectedIndex === -1) field.selectedIndex = 0
  }
  function filterMatrix() {
    const params = new URLSearchParams(new FormData(filters))
    for (const [key, value] of [...params]) if (!value) params.delete(key)
    const { q = "", family, platforms, support } = Object.fromEntries(params)
    const query = q.trim().toLowerCase()
    let total = 0, visible = 0
    for (const table of tables) {
      const category = table.caption.textContent
      const start = visible
      for (const row of table.tBodies[0].rows) {
        const { platforms: match, support: status } = row.dataset
        const available = ["Core", "Controls", "Runtime"].includes(status)
        const matchesStatus = !support || support === status || (support === "available" && available)
        row.hidden = (family && family !== category)
          || (platforms && platforms !== match && Number(platforms) !== match.length)
          || !matchesStatus
          || !row.textContent.toLowerCase().includes(query)
        total++
        if (!row.hidden) visible++
      }
      table.hidden = visible === start
    }
    filters.querySelector("output").textContent = visible ? `${visible} of ${total}` : "No matches"
    const url = new URL(location.href)
    url.search = params
    history.replaceState(null, "", url)
  }
  filters.addEventListener("input", filterMatrix)
  filters.querySelector("button").addEventListener("click", () => {
    filters.reset()
    filterMatrix()
  })
  filters.addEventListener("submit", event => event.preventDefault())
  filters.hidden = false
  filterMatrix()
}

// Use the shared stylesheet's token classes. Match strings and comments
// before looking for names inside them.
function tokens(rules) {
  const patterns = Object.entries(rules).map(([name, pattern]) => `(?<${name}>${pattern.source})`)
  return new RegExp(patterns.join("|"), "gm")
}
const markup = tokens({
  c: /<!--[\s\S]*?-->/,
  s: /"[^"]*"|'[^']*'/,
  t: /<\/?[\w:-]+/,
  a: /[\w:-]+(?==)/,
  k: /^(?:event|data):/,
  n: /\b\d+\b/,
})
const shell = tokens({
  c: /#.*/,
  s: /"[^"]*"|'[^']*'|https?:\/\/\S+/,
  f: /^[\w./-]+|(?<=\| )[\w./-]+/,
  a: /(?<=\s)--?[\w-]*/,
})
const program = tokens({
  s: /"(?:\\.|[^"\\])*"|`[^`]*`|https?:\/\/\S+/,
  c: /\/\/.*|\/\*[\s\S]*?\*\//,
  k: /\b(?:by|case|chan|class|const|else|false|for|fun|func|guard|if|import|in|let|map|nil|null|package|private|return|select|some|struct|true|try|val|var)\b/,
  a: /@\w+|\b\w+(?=:)/,
  f: /\b\w+(?=\()/,
  t: /\b[A-Z]\w*/,
  n: /\b\d+(?:\.\d+)?\b/,
})

function syntax(code, source) {
  if (code.matches(".language-xml, .language-sse")) return markup
  if (code.matches(".language-sh")) return shell
  if (!code.closest("pre")) {
    if (source.startsWith("<") || source.includes('="')) return markup
    if (/^(go|make) /.test(source)) return shell
  }
  return program
}

function highlight(code, source) {
  let start = 0
  const fragment = document.createDocumentFragment()
  for (const token of source.matchAll(syntax(code, source))) {
    const span = document.createElement("span")
    span.className = "tk-" + Object.keys(token.groups).find(key => token.groups[key] !== undefined)
    span.textContent = token[0]
    fragment.append(source.slice(start, token.index), span)
    start = token.index + token[0].length
  }
  fragment.append(source.slice(start))
  code.replaceChildren(fragment)
}

for (const code of document.querySelectorAll("code")) {
  const source = code.textContent
  highlight(code, source)
  const block = code.closest(".code-block")
  if (!block) continue
  const button = document.createElement("button")
  button.type = "button"
  button.className = "copy-btn"
  button.textContent = "Copy"
  button.addEventListener("click", async () => {
    try {
      await navigator.clipboard.writeText(source)
      button.textContent = "Copied"
    } catch {
      // Local HTTP previews may lack clipboard access.
      const range = document.createRange()
      range.selectNodeContents(code)
      const selection = getSelection()
      selection.removeAllRanges()
      selection.addRange(range)
      button.textContent = "Selected"
    }
    setTimeout(() => { button.textContent = "Copy" }, 1800)
  })
  block.prepend(button)
}
