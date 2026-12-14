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
