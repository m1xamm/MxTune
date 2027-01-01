const tactile = matchMedia('(pointer: coarse)')
let audioContext
let glideGain
let lastVibration = 0
let pendingVibration = 0

document.addEventListener('pointerup', () => {
  if (pendingVibration) navigator.vibrate?.(pendingVibration)
  pendingVibration = 0
}, true)
document.addEventListener('pointercancel', () => { pendingVibration = 0 }, true)

function feedback(sliding = false, edge = false) {
  if (tactile.matches) {
    const now = performance.now()
    if (!sliding || edge || now - lastVibration > 70) {
      const duration = edge ? 18 : sliding ? 5 : 10
      pendingVibration = navigator.vibrate?.(duration) === false ? duration : 0
      lastVibration = now
    }
    return
  }
  const AudioEngine = window.AudioContext || window.webkitAudioContext
  if (!AudioEngine) return
  const ctx = audioContext ??= new AudioEngine()
  if (ctx.state === 'suspended') ctx.resume().catch(() => {})
  const t = ctx.currentTime
  if (sliding) {
    if (!glideGain) {
      glideGain = ctx.createGain()
      glideGain.gain.value = 0
      glideGain.connect(ctx.destination)
      for (const [frequency, level] of [[82, 1], [164, .18]]) {
        const osc = ctx.createOscillator()
        const gain = ctx.createGain()
        gain.gain.value = level
        osc.frequency.value = frequency
        osc.connect(gain).connect(glideGain)
        osc.start()
      }
    }
    glideGain.gain.cancelScheduledValues(t)
    glideGain.gain.setTargetAtTime(.03, t, .06)
    glideGain.gain.setTargetAtTime(0, t + .18, .09)
    if (!edge) return
  }
  const buffer = ctx.createBuffer(1, Math.ceil(.022 * ctx.sampleRate), ctx.sampleRate)
  const samples = buffer.getChannelData(0)
  let noise = 0
  for (let i = 0; i < samples.length; i++) {
    const time = i / ctx.sampleRate
    const envelope = Math.min(1, time / .002, (.022 - time) / .0099)
    noise += .22 * (Math.random() * 2 - 1 - noise)
    samples[i] = envelope * Math.tanh(1.5 * Math.sin(340 * Math.PI * time)) / Math.tanh(1.5) + noise * .5 * Math.exp(-time / .0018)
  }
  const sound = ctx.createBufferSource()
  const filter = ctx.createBiquadFilter()
  const gain = ctx.createGain()
  sound.buffer = buffer
  filter.frequency.value = 900
  gain.gain.value = edge ? .7 : .6
  sound.connect(filter).connect(gain).connect(ctx.destination)
  sound.start()
}

function press(event) {
  const target = event.target.closest('button:not(:disabled),a,summary')
  if (!target) return
  target.classList.add('pressed')
  setTimeout(() => target.classList.remove('pressed'), 170)
  feedback()
}
document.addEventListener('pointerdown', event => {
  if (event.button === 0) press(event)
})
document.addEventListener('keydown', event => {
  if (!event.repeat && ['Enter',' '].includes(event.key)) press(event)
})
document.addEventListener('input', event => {
  const slider = event.target
  if (slider.type === 'range') feedback(true, slider.value === '0' || slider.value === slider.max)
})

let squeezed = []
let squeezedAt = 0
let releaseTimer
function squeeze(event) {
  const target = event.target.closest('header nav a, header .tools > *, .heading button, .viewer button, .reset, .cta')
  if (!target || target.disabled) return
  const group = target.closest('header nav, header .tools, .heading .tools, .viewer-nav')
  const others = group ? [...group.querySelectorAll(':scope > a, :scope > button')].filter(el => el !== target) : []
  const members = [target, ...others]
  clearTimeout(releaseTimer)
  for (const el of members) {
    el.dataset.width ||= el.offsetWidth
    el.style.width = el.dataset.width + 'px'
    el.classList.add('squish')
  }
  target.offsetWidth
  const extra = others.length ? 12 : Math.min(16, Math.max(0, innerWidth - target.getBoundingClientRect().right - 8))
  target.style.width = +target.dataset.width + extra + 'px'
  others.forEach(el => { el.style.width = el.dataset.width - extra / others.length + 'px' })
  squeezed = [...new Set([...squeezed, ...members])]
  squeezedAt = performance.now()
}
function release() {
  clearTimeout(releaseTimer)
  releaseTimer = setTimeout(() => {
    squeezed.forEach(el => { el.style.width = el.dataset.width + 'px' })
    releaseTimer = setTimeout(() => {
      squeezed.forEach(el => { el.style.width = ''; delete el.dataset.width; el.classList.remove('squish') })
      squeezed = []
    }, 280)
  }, Math.max(0, 180 - (performance.now() - squeezedAt)))
}
document.addEventListener('pointerdown', event => { if (event.button === 0) squeeze(event) })
addEventListener('pointerup', release)
addEventListener('pointercancel', release)
addEventListener('blur', release)
document.addEventListener('keydown', event => { if (!event.repeat && ['Enter', ' '].includes(event.key)) { squeeze(event); release() } })
