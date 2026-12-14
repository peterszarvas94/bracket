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
  const platformMap = filters.hasAttribute("data-platform-map")
  function filterMatrix() {
    const params = new URLSearchParams(new FormData(filters))
    for (const [key, value] of [...params]) if (!value) params.delete(key)
    const { q = "", family, platforms, support } = Object.fromEntries(params)
    const query = q.trim().toLowerCase()
    let total = 0, visible = 0, supported = 0, missing = 0, partial = 0
    for (const table of tables) {
      const category = table.caption.textContent
      const start = visible
      for (const row of table.tBodies[0].rows) {
        const { platforms: match, support: status } = row.dataset
        const available = ["Core", "Controls", "Runtime"].includes(status)
        const gap = status === "Partial" || status === "Gap"
        const matchesStatus = !support || support === status
          || (support === "available" && available) || (support === "work" && gap)
        row.hidden = (family && family !== category)
          || (platforms && platforms !== match && Number(platforms) !== match.length)
          || !matchesStatus
          || !row.textContent.toLowerCase().includes(query)
        total++
        if (!row.hidden) {
          visible++
          if (available) supported++
          if (status === "Gap") missing++
          if (status === "Partial") partial++
        }
      }
      table.hidden = visible === start
    }
    let summary = `${visible} of ${total}`
    if (!platformMap) summary += ` · ${supported} supported by Bracket`
    else if (!support || support === "work") summary += ` · ${missing} missing · ${partial} partial`
    filters.querySelector("output").textContent = visible ? summary : "No matches"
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

for (const block of document.querySelectorAll(".code-block")) {
  const code = block.querySelector("code")
  const source = code.textContent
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
  if (!code.classList.contains("language-xml")) continue
  const tokens = /(<\/?[\w:-]+)|("[^"]*")|([\w:-]+(?==))/g
  let start = 0
  code.replaceChildren()
  for (const token of source.matchAll(tokens)) {
    const span = document.createElement("span")
    span.className = token[1] ? "tk-t" : token[2] ? "tk-s" : "tk-a"
    span.textContent = token[0]
    code.append(source.slice(start, token.index), span)
    start = token.index + token[0].length
  }
  code.append(source.slice(start))
}
