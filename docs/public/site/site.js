const preview = document.querySelector("#preview")
if (preview) {
  const videos = [...document.querySelectorAll(".devices video")]
  const [lead, other] = videos
  const button = preview.querySelector(".playback button")
  const position = preview.querySelector("input")
  const time = preview.querySelector("span")
  const screens = preview.querySelectorAll(".screens button")
  function selectScreen(selected) {
    for (const screen of screens) screen.setAttribute("aria-pressed", String(screen === selected))
  }
  for (const screen of screens) {
    screen.addEventListener("click", () => {
      pause()
      selectScreen(screen)
      for (const video of videos) {
        video.preload = "auto"
        video.currentTime = Number(screen.value)
      }
    })
  }
  const motion = matchMedia("(prefers-reduced-motion: no-preference)")
  for (const video of videos) {
    video.controls = false
    // The browser can suspend either player independently.
    video.addEventListener("pause", () => { if (video.paused) pause() })
  }

  function pause() {
    for (const video of videos) video.pause()
    button.classList.remove("playing")
    button.ariaLabel = "Play demo"
  }
  async function play() {
    selectScreen(null)
    button.classList.add("playing")
    button.ariaLabel = "Pause demo"
    try {
      await Promise.all(videos.map(video => video.play()))
    } catch (error) {
      if (error.name !== "AbortError") pause()
    }
  }
  button.addEventListener("click", () => lead.paused ? play() : pause())
  motion.addEventListener("change", () => { if (!motion.matches) pause() })
  lead.addEventListener("loadedmetadata", () => {
    position.max = lead.duration
    position.disabled = false
  })
  position.addEventListener("input", () => {
    pause()
    selectScreen(null)
    for (const video of videos) video.currentTime = position.valueAsNumber
  })
  lead.addEventListener("timeupdate", () => {
    const seconds = Math.floor(lead.currentTime)
    position.value = lead.currentTime
    position.ariaValueText = `${seconds} seconds`
    time.textContent = `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`
    // Correct drift after buffering without seeking on every frame.
    if (!lead.paused && other.readyState >= 2 && !other.seeking && Math.abs(lead.currentTime - other.currentTime) > 0.12) {
      other.currentTime = lead.currentTime
    }
  })
  preview.hidden = false
  if (motion.matches) play()
  else selectScreen(screens[0])
}
