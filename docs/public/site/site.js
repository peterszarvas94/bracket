for (const root of document.querySelectorAll("[data-native-demo]")) {
  const preview = root.querySelector("[data-preview]")
  if (!preview) continue
  const videos = [...root.querySelectorAll("video")]
  if (videos.length !== 2) continue
  const [lead, other] = videos
  const button = preview.querySelector(".playback button")
  const position = preview.querySelector("input")
  const time = preview.querySelector("span")
  const screens = preview.querySelectorAll(".screens button")
  const motion = matchMedia("(prefers-reduced-motion: no-preference)")
  let explicitPause = false
  let firstVisible = true

  function selectScreen(selected) {
    for (const screen of screens) {
      if (screen === selected) screen.setAttribute("aria-current", "true")
      else screen.removeAttribute("aria-current")
    }
  }
  function showTime(seconds) {
    const whole = Math.floor(seconds)
    position.ariaValueText = `${whole} seconds`
    time.textContent = `${Math.floor(whole / 60)}:${String(whole % 60).padStart(2, "0")}`
  }
  function pause(explicit = false) {
    if (explicit) explicitPause = true
    for (const video of videos) video.pause()
    button.classList.remove("playing")
    button.ariaLabel = "Play demo"
  }
  function seek(seconds) {
    pause(true)
    position.value = seconds
    showTime(seconds)
    for (const video of videos) {
      video.preload = "auto"
      video.currentTime = seconds
    }
  }
  function syncDuration() {
    if (Number.isFinite(lead.duration) && lead.duration > 0) position.max = lead.duration
    position.disabled = false
  }
  for (const screen of screens) {
    screen.addEventListener("click", () => {
      selectScreen(screen)
      seek(Number(screen.value))
    })
  }
  for (const video of videos) {
    video.controls = false
    // The browser can suspend either player independently.
    video.addEventListener("pause", () => { if (video.paused) pause() })
  }

  async function play() {
    explicitPause = false
    selectScreen(null)
    button.classList.add("playing")
    button.ariaLabel = "Pause demo"
    try {
      await Promise.all(videos.map(video => video.play()))
    } catch (error) {
      if (error.name !== "AbortError") pause()
    }
  }
  button.addEventListener("click", () => lead.paused ? play() : pause(true))
  motion.addEventListener("change", () => { if (!motion.matches) pause() })
  syncDuration()
  lead.addEventListener("loadedmetadata", syncDuration)
  position.addEventListener("input", () => {
    selectScreen(null)
    seek(position.valueAsNumber)
  })
  lead.addEventListener("timeupdate", () => {
    position.value = lead.currentTime
    showTime(lead.currentTime)
    // Correct drift after buffering without seeking on every frame.
    if (!lead.paused && other.readyState >= 2 && !other.seeking && Math.abs(lead.currentTime - other.currentTime) > 0.12) {
      other.currentTime = lead.currentTime
    }
  })
  preview.hidden = false
  if (!motion.matches) selectScreen([...screens].find(screen => Number(screen.value) === 0) ?? null)
  const observer = new IntersectionObserver(entries => {
    for (const entry of entries) {
      if (!entry.isIntersecting) {
        pause()
        continue
      }
      if (firstVisible) {
        firstVisible = false
        if (!explicitPause && motion.matches && lead.paused) play()
      }
    }
  })
  observer.observe(root)
}
