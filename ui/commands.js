// Only the two dialog commands used by this renderer, for older browsers.
document.addEventListener("click", event => {
  const button = event.target.closest("button[commandfor]")
  if (!button) return
  const dialog = document.getElementById(button.getAttribute("commandfor"))
  if (button.getAttribute("command") === "show-modal") dialog.showModal()
  else if (button.getAttribute("command") === "close") dialog.close()
})
