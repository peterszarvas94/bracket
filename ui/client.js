// The same navigation lives in the desktop sidebar or the mobile drawer.
const drawer = document.querySelector("#drawer")
const navigation = document.querySelector("#navigation")
const narrow = matchMedia("(width < 48rem)")
function placeNavigation() {
  drawer.close()
  const host = narrow.matches ? drawer : document.querySelector("aside")
  host.append(navigation)
}
placeNavigation()
narrow.addEventListener("change", placeNavigation)

if (!("commandForElement" in HTMLButtonElement.prototype)) {
  await import("./commands.js")
}

const sort = document.querySelector(".sort")
document.addEventListener("click", event => {
  if (!sort.contains(event.target)) sort.open = false
  if (drawer.open && event.target.closest("#navigation [command='show-modal']")) drawer.close()
})
sort.addEventListener("keydown", event => {
  if (event.key === "Escape") {
    sort.open = false
    sort.querySelector("summary").focus()
  }
})
sort.addEventListener("focusout", event => {
  if (!sort.contains(event.relatedTarget)) sort.open = false
})

// A list update can arrive while a detail sheet or its confirmation is open.
// Restore only controls the new server document still offers.
function swap(target, node) {
  const dialogs = [...target.querySelectorAll("dialog[open]")]
  const focus = target.contains(document.activeElement) ? document.activeElement : null
  const row = focus?.closest("li")
  target.replaceWith(node)
  let scope = node
  for (const previous of dialogs) {
    const dialog = document.getElementById(previous.id)
    if (!dialog) break
    scope.querySelector(`[commandfor="${dialog.id}"]`)?.focus({ preventScroll: true })
    dialog.showModal()
    scope = dialog
  }
  if (focus && !scope.matches("dialog")) {
    const next = document.getElementById(focus.id) ??
      document.getElementById(row?.id)?.querySelector(".row") ?? node.querySelector("h1")
    next?.focus({ preventScroll: true })
  }
}

// Only consume same-origin fragments rendered by Go's escaping templates.
const parser = new DOMParser()
function replace(html) {
  const node = parser.parseFromString(html, "text/html").body.firstElementChild
  if (node.dataset.region) {
    for (const target of document.querySelectorAll(`[data-region="${node.dataset.region}"]`)) {
      target.replaceWith(node.cloneNode(true))
    }
    return
  }
  const target = document.getElementById(node.id)
  // A filtered stream may have already removed the submitted item.
  if (!target) return
  swap(target, node)
  if (node.hasAttribute("data-close")) node.closest("dialog").close()
  node.querySelector("[role=alert]")?.focus()
}

const connection = document.querySelector("#connection")
const stream = new EventSource(document.body.dataset.stream)
stream.onmessage = event => replace(event.data)
stream.onopen = () => { connection.hidden = true }
stream.onerror = () => {
  connection.textContent = "Reconnecting…"
  connection.hidden = false
}

document.addEventListener("submit", async event => {
  event.preventDefault()
  const form = event.target
  if (form.inert) return
  form.querySelector("[role=alert]")?.remove()
  form.inert = true
  try {
    const response = await fetch(form.action, {
      method: form.method,
      body: new URLSearchParams(new FormData(form)),
      headers: { "X-Fragment": "true" },
      mode: "same-origin",
      redirect: "error",
      signal: AbortSignal.timeout(10000),
    })
    if (!response.ok) throw new Error(response.statusText)
    replace(await response.text())
  } catch {
    const failure = document.createElement("p")
    failure.role = "alert"
    failure.textContent = "Couldn’t confirm the update."
    form.prepend(failure)
  } finally {
    form.inert = false
  }
})
