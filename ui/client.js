// The same navigation lives in the desktop sidebar or the mobile drawer.
const drawer = document.querySelector("#drawer")
const navigation = document.querySelector("#navigation")
const narrow = matchMedia("(width < 640px)")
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

const collapse = document.querySelector("#collapse")
collapse.onclick = () => {
  const rail = document.body.classList.toggle("rail")
  collapse.setAttribute("aria-expanded", String(!rail))
}
const search = document.querySelector("#search")
const input = search.querySelector("input")
input.oninput = () => {
  for (const link of search.querySelectorAll("nav > *")) {
    link.hidden = !link.textContent.toLowerCase().includes(input.value.toLowerCase())
  }
}
document.addEventListener("keydown", event => {
  if ((event.ctrlKey || event.metaKey) && event.key === "k" && !document.querySelector(":modal")) {
    event.preventDefault()
    search.showModal()
  }
})
document.addEventListener("click", event => {
  if (drawer.open && event.target.closest("#navigation [command='show-modal']")) drawer.close()
  if (search.open && event.target.closest("#search nav button")) search.close()
})

const connection = document.querySelector("#connection")
document.addEventListener("datastar-fetch", ({ detail: { type, el } }) => {
  if (el === document.body) {
    if (type === "error" || type === "retrying") {
      connection.textContent = "Reconnecting…"
      connection.hidden = false
    } else if (type === "datastar-patch-elements") connection.hidden = true
  } else if (el instanceof HTMLFormElement) {
    if (type === "started") el.inert = true
    if (type === "finished") el.inert = false
    if (type === "error") {
      const failure = document.createElement("p")
      failure.role = "alert"
      failure.textContent = "Couldn’t confirm the update."
      el.prepend(failure)
    }
  }
})
