const $ = selector => document.querySelector(selector)
const all = selector => [...document.querySelectorAll(selector)]
const root = document.documentElement
const hue = $('#hue')
const brightness = $('#brightness')
const shots = [
  ['home', 'Главная', 'Home'],
  ['player', 'Плеер', 'Player'],
  ['sound', 'Эквалайзер', 'Equalizer'],
  ['color', 'Настройка цветов', 'Color settings'],
  ['queue', 'Очередь', 'Play queue'],
  ['stats', 'Статистика', 'Listening stats'],
  ['crossfade', 'Кроссфейд', 'Crossfade'],
  ['progress', 'Полоса прогресса', 'Progress bar'],
  ['lyrics', 'Текст песни', 'Lyrics'],
  ['library', 'Медиатека', 'Library'],
  ['font', 'Шрифт', 'Font'],
  ['appearance', 'Внешний вид', 'Appearance'],
  ['equalizer', 'Светлая тема', 'Light theme'],
  ['language', 'Язык', 'Language'],
  ['backup', 'Резервная копия', 'Backup'],
  ['settings', 'Настройки', 'Settings']
]

const blend = (a, b, t) => a.map((v, i) => v + (b[i] - v) * t)
const rgb = channels => 'rgb(' + channels.map(Math.round).join(' ') + ')'
const tones = hctTones.map(row => row.match(/.{48}/g).map(colors =>
  colors.match(/../g).map(value => parseInt(value, 16))
))

function palette(degrees, percent) {
  const x = degrees / 5
  const y = percent / 10
  const lower = Math.floor(y)
  const upper = Math.ceil(y)
  const column = index => {
    const row = tones[index % tones.length]
    return blend(row[lower], row[upper], y - lower)
  }
  const colors = blend(column(Math.floor(x)), column(Math.ceil(x)), x % 1)
  return Array.from({length: 8}, (_, i) => colors.slice(i * 3, i * 3 + 3))
}

function tintPlayer([low, surface, raised, high, text, muted, accent]) {
  const stops = [
    [0,low], [21,low], [34,surface], [42,raised], [54,high], [72,blend(high,muted,.12)],
    [205,muted], [219,accent], [230,text], [255,text]
  ]
  const tables = [[], [], []]
  let next = 1
  for (let i = 0; i <= 255; i++) {
    if (i > stops[next][0]) next++
    const [a, from] = stops[next - 1]
    const [b, to] = stops[next]
    const value = blend(from, to, (i - a) / (b - a))
    value.forEach((channel, j) => tables[j].push((channel / 255).toFixed(4)))
  }
  all('feComponentTransfer > *').forEach((node, i) => node.setAttribute('tableValues', tables[i].join(' ')))
}

function applyColor() {
  const colors = palette(+hue.value, +brightness.value)
  const [low, surface, , high, text, muted, accent, ink] = colors
  const roles = { low, surface, high, muted, accent, ink, text: blend(text,[255,255,255],.62) }
  for (const [name, value] of Object.entries(roles)) root.style.setProperty('--' + name, rgb(value))
  tintPlayer(colors)
  $('meta[name="theme-color"]').content = rgb(low)
  for (const control of [hue, brightness]) {
    control.parentElement.style.setProperty('--value', control.value / control.max)
    const value = control.value + (control === hue ? '°' : '%')
    $('output[for="' + control.id + '"]').value = value
    control.setAttribute('aria-valuetext', value)
  }
}

const spectrum = Array.from({length: 37}, (_, index) => rgb(palette(index * 10, 92)[6]))
root.style.setProperty('--spectrum', 'linear-gradient(90deg,' + spectrum.join(',') + ')')
for (const input of [hue, brightness]) {
  input.addEventListener('input', applyColor)
  input.addEventListener('pointerdown', event => {
    input.setPointerCapture(event.pointerId)
    input.parentElement.classList.add('held')
  })
  for (const event of ['pointercancel', 'pointerup', 'lostpointercapture', 'blur']) {
    input.addEventListener(event, () => input.parentElement.classList.remove('held'))
  }
}
$('.reset').onclick = () => {
  hue.value = hue.defaultValue
  brightness.value = brightness.defaultValue
  applyColor()
}
applyColor()

const orbit = $('.orbit')
for (let ring = 0; ring < 7; ring++) {
  const points = []
  for (let i = 0; i < 360; i++) {
    const t = i * Math.PI / 180
    const wave = 1 + .075 * Math.sin(9 * t + .22 * ring)
    const x = 360 + Math.cos(t) * (285 + 9 * ring) * wave
    const y = 350 + Math.sin(t) * (230 + 9 * ring) * wave
    points.push(x.toFixed(1) + ',' + y.toFixed(1))
  }
  const line = document.createElementNS('http://www.w3.org/2000/svg', 'polygon')
  line.setAttribute('points', points.join(' '))
  orbit.append(line)
}

const rail = $('.rail')
const dialog = $('dialog')
const preview = $('.front .preview')
let lang = 'ru'
try { if (localStorage.getItem('mxtune-lang') === 'en') lang = 'en' } catch {}
const screenshot = key => 'images/' + key + (lang === 'en' ? '-en' : '') + '.png'
const number = i => String(i).padStart(2, '0') + ' / ' + shots.length
const imageFor = key => {
  if (key === 'player') return preview.cloneNode(true)
  const img = new Image()
  img.alt = ''
  img.src = screenshot(key)
  return img
}

for (const [key, ru, en] of shots) {
  const button = document.createElement('button')
  button.className = 'shot'
  button.dataset.open = key
  const label = document.createElement('span')
  label.className = 'title'
  label.textContent = ru
  label.dataset.en = en
  const img = imageFor(key)
  if (img instanceof Image) img.loading = 'lazy'
  const mask = document.createElement('span')
  mask.className = 'mask'
  mask.append(img)
  button.append(mask, label)
  rail.append(button)
}

const items = [...rail.children]
const calm = matchMedia('(prefers-reduced-motion: reduce)')
const clamp = (v, min, max) => Math.max(min, Math.min(max, v))
const wrap = i => (i % items.length + items.length) % items.length
const previous = $('#screens .prev')
const next = $('#screens .next')
const counter = $('#counter')
let compact, large, count, stops
let position = 0
let destination = 0
let animation, drag, wheelTimer
let dragged = false

function layout(index) {
  const last = items.length - count
  const widths = Array(count).fill(large)
  const small = stops.small
  if (compact) widths.push(small)
  else if (index === last) widths.unshift(stops.medium)
  else widths.push(stops.medium)
  if (compact || index > 0) widths.unshift(small)
  else widths.push(small)
  const first = compact ? index - 1 : clamp(index - 1, 0, last - 2)
  let left = 0
  const slots = new Map()
  widths.forEach((width, i) => {
    slots.set(wrap(first + i), {left, width})
    left += width + 8
  })
  return slots
}

function renderRail(value) {
  position = compact ? value : clamp(value, 0, items.length - count)
  const start = Math.floor(position)
  const fraction = position - start
  const a = layout(start)
  const b = fraction ? layout(start + 1) : a
  const active = Math.round(position)
  items.forEach((item, i) => {
    const from = a.get(i)
    const to = b.get(i)
    if (!from && !to) {
      if (!item.hidden) item.hidden = true
      return
    }
    if (item.hidden) item.hidden = false
    const left = (from?.left ?? stops.width + 8) * (1 - fraction) + (to?.left ?? -8) * fraction
    const width = (from?.width ?? 0) * (1 - fraction) + (to?.width ?? 0) * fraction
    const tabIndex = width >= large - .5 ? 0 : -1
    if (item.tabIndex !== tabIndex) item.tabIndex = tabIndex
    item.style.transform = 'translateX(' + left + 'px)'
    item.style.width = width + 'px'
    item.style.setProperty('--caption', clamp(1 - (large - width) / 38, 0, 1))
    const anchor = .5 + .24 * (left / (stops.width - large) - .5)
    item.firstElementChild.firstElementChild.style.transform = 'translateX(' + (width - large) * anchor + 'px)'
  })
  previous.disabled = !compact && active === 0
  next.disabled = !compact && active === items.length - count
  const range = (wrap(active) + 1) + (count > 1 ? '–' + (active + count) : '') + ' / ' + items.length
  if (counter.textContent !== range) counter.textContent = range
}

function stopRail() {
  clearTimeout(wheelTimer)
  cancelAnimationFrame(animation)
}

function snapRail(target, instant = false) {
  stopRail()
  destination = compact ? target : clamp(target, 0, items.length - count)
  const from = position
  const start = performance.now()
  const frame = now => {
    const t = instant || calm.matches || from === destination ? 1 : clamp((now - start) / 360, 0, 1)
    if (t < 1) {
      renderRail(from + (destination - from) * (1 - (1 - t) ** 3))
      animation = requestAnimationFrame(frame)
    } else {
      destination = wrap(destination)
      renderRail(destination)
    }
  }
  frame(start)
}

function sizeRail() {
  const width = rail.clientWidth
  if (!width || stops?.width === width) return
  drag = null
  rail.classList.remove('dragging')
  compact = width < 500
  count = compact ? 1 : Math.max(2, Math.round((width - 80) / 247 - .5))
  const small = compact ? clamp(Math.round(width * .14), 40, 56) : 48
  large = compact ? width - 2 * (small + 8) : (width - small * 1.5 - 8 * (count + 1)) / (count + .5)
  stops = {width, small, medium: (large + small) / 2}
  rail.style.setProperty('--large', large + 'px')
  snapRail(wrap(Math.round(position)), true)
}
new ResizeObserver(sizeRail).observe(rail)
sizeRail()
previous.onclick = () => snapRail(destination - 1)
next.onclick = () => snapRail(destination + 1)
rail.addEventListener('keydown', event => {
  const i = items.indexOf(event.target)
  if (i < 0 || !['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return
  event.preventDefault()
  const neighbor = i + (event.key === 'ArrowLeft' ? -1 : 1)
  const index = event.key === 'Home' ? 0 : event.key === 'End' ? items.length - 1 :
    compact ? wrap(neighbor) : clamp(neighbor, 0, items.length - 1)
  if (index < position || index >= position + count) snapRail(index, true)
  items[index].focus({preventScroll: true})
})
rail.addEventListener('dragstart', event => event.preventDefault())
rail.addEventListener('pointerdown', event => {
  if (!event.isPrimary || event.button !== 0) return
  stopRail()
  dragged = false
  drag = {id: event.pointerId, x: event.clientX, origin: position, time: event.timeStamp, last: event.clientX, speed: 0}
})
rail.addEventListener('pointermove', event => {
  if (event.pointerId !== drag?.id) return
  const dx = drag.x - event.clientX
  if (!dragged && Math.abs(dx) < 6) return
  if (!dragged) {
    rail.setPointerCapture(event.pointerId)
    rail.classList.add('dragging')
    dragged = true
  }
  const elapsed = event.timeStamp - drag.time
  if (elapsed > 0) drag.speed = (drag.last - event.clientX) / elapsed
  drag.last = event.clientX
  drag.time = event.timeStamp
  const progress = dx / (large + 8)
  renderRail(drag.origin + (compact ? clamp(progress, -1, 1) : progress))
})
function finishDrag(event) {
  if (!drag || event.pointerId != null && event.pointerId !== drag.id) return
  const flick = event.type === 'pointerup' && event.timeStamp - drag.time < 90 && dragged
  const extra = flick ? clamp(drag.speed * 160 / large, -1.5, 1.5) : 0
  const origin = Math.round(drag.origin)
  const target = Math.round(position + extra)
  drag = null
  rail.classList.remove('dragging')
  snapRail(compact ? clamp(target, origin - 1, origin + 1) : target)
}
addEventListener('pointerup', finishDrag)
addEventListener('pointercancel', finishDrag)
addEventListener('blur', finishDrag)
rail.addEventListener('click', event => {
  if (dragged && event.detail) {
    event.stopPropagation()
    event.preventDefault()
    dragged = false
  }
}, true)
rail.addEventListener('wheel', event => {
  if (event.ctrlKey || drag || !event.shiftKey && Math.abs(event.deltaX) <= Math.abs(event.deltaY)) return
  event.preventDefault()
  stopRail()
  const dx = event.deltaX || event.deltaY
  renderRail(position + dx * (event.deltaMode ? 16 : 1) / (large + 8))
  wheelTimer = setTimeout(() => snapRail(Math.round(position)), 100)
}, {passive: false})

let current = 0
let shotOpener
function showShot(index) {
  const direction = dialog.open ? Math.sign(index - current) : 0
  current = (index + shots.length) % shots.length
  const shot = shots[current]
  $('#caption').textContent = shot[lang === 'ru' ? 1 : 2]
  $('.photo').replaceChildren(imageFor(shot[0]))
  $('.viewer output').value = number(current + 1)
  if (!dialog.open) dialog.showModal()
  if (direction && !calm.matches) $('.photo').firstElementChild.animate([{translate: direction * 36 + 'px', opacity: 0}, {translate: '0', opacity: 1}], {duration: 320, easing: soft})
}

$('.viewer .prev').onclick = () => showShot(current - 1)
$('.viewer .next').onclick = () => showShot(current + 1)

dialog.onkeydown = event => {
  if (event.key === 'ArrowRight') showShot(current + 1)
  if (event.key === 'ArrowLeft') showShot(current - 1)
}
let swipe
const photo = $('.photo')
photo.addEventListener('pointerdown', event => {
  if (!event.isPrimary) { swipe = null; return }
  swipe = event
  photo.setPointerCapture(event.pointerId)
})
photo.addEventListener('pointerup', event => {
  if (!swipe) return
  const dx = event.clientX - swipe.clientX
  if (Math.abs(dx) > Math.max(40, Math.abs(event.clientY - swipe.clientY))) showShot(current - Math.sign(dx))
  swipe = null
})
photo.addEventListener('pointercancel', () => { swipe = null })

const translations = all('[data-en]').map(el => [el, el.textContent, el.dataset.en])
function setLanguage(value) {
  lang = value
  root.lang = lang
  const en = lang === 'en'
  document.title = en ? 'MxTune — Music player for Android' : 'MxTune — музыкальный плеер для Android'
  all('[data-open]').forEach(button => {
    const image = button.querySelector('img')
    const src = screenshot(button.dataset.open)
    if (image.getAttribute('src') !== src) image.src = src
  })
  if (dialog.open) showShot(current)
  translations.forEach(([el, russian, english]) => { el.textContent = en ? english : russian })
  $('.language span').textContent = lang.toUpperCase()
  $('.language').title = en ? 'Переключить на русский' : 'Switch to English'
  $('.language').setAttribute('aria-label', $('.language').title)
  for (const [selector, ru, english] of [['.prev','Предыдущий скриншот','Previous screenshot'],['.next','Следующий скриншот','Next screenshot'],['.close','Закрыть','Close']]) {
    all(selector).forEach(el => {
      el.title = en ? english : ru
      el.setAttribute('aria-label', el.title)
    })
  }
  all('.device').forEach(el => {
    const shot = shots.find(([key]) => key === el.dataset.open)
    el.setAttribute('aria-label', (en ? 'Enlarge — ' : 'Увеличить — ') + shot[en ? 2 : 1])
  })
}
$('.language').onclick = () => {
  setLanguage(lang === 'ru' ? 'en' : 'ru')
  try { localStorage.setItem('mxtune-lang', lang) } catch {}
}
setLanguage(lang)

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

const soft = 'cubic-bezier(.2,0,0,1)'

const turnOrbit = () => { orbit.style.rotate = (hue.value - hue.defaultValue) / 12 + 'deg' }
hue.addEventListener('input', turnOrbit)
$('.reset').addEventListener('click', turnOrbit)

let tween
for (const el of [hue, brightness, $('.reset')]) {
  el.addEventListener(el === $('.reset') ? 'click' : 'input', () => cancelAnimationFrame(tween))
}
all('.spark').forEach(star => {
  let turns = 0
  star.onclick = () => {
    feedback()
    star.style.rotate = ++turns * 180 + 'deg'
    cancelAnimationFrame(tween)
    const from = +hue.value
    const delta = 70 + Math.random() * 220
    const start = performance.now()
    const frame = now => {
      const t = calm.matches ? 1 : Math.max(0, Math.min(1, (now - start) / 650))
      hue.value = Math.round(from + delta * (1 - (1 - t) ** 3)) % 360
      applyColor()
      turnOrbit()
      if (t < 1) tween = requestAnimationFrame(frame)
    }
    tween = requestAnimationFrame(frame)
  }
})

$('.cta').addEventListener('click', () => {
  if (!calm.matches) $('.cta svg').animate([{translate: '0 0'}, {translate: '0 9px', opacity: 0}, {translate: '0 -9px', opacity: 0}, {translate: '0 0'}], {duration: 520, easing: soft})
})

const visual = el => el?.querySelector('.mask, .preview, img')
function morph(from, update, to) {
  if (!document.startViewTransition || calm.matches || !from) return update()
  from.style.viewTransitionName = 'shot'
  let target
  document.startViewTransition(async () => {
    from.style.viewTransitionName = ''
    update()
    target = to()
    if (!target) return
    target.style.viewTransitionName = 'shot'
    await (target.matches('img') ? target : target.querySelector('img')).decode().catch(() => {})
  }).finished.finally(() => { if (target) target.style.viewTransitionName = '' })
}

all('[data-open]').forEach(button => {
  button.onclick = () => {
    shotOpener = button
    morph(visual(button), () => showShot(shots.findIndex(([key]) => key === button.dataset.open)), () => $('.photo').firstElementChild)
  }
})
function closeShot() {
  if (!dialog.open) return
  let target = shotOpener
  if (shotOpener?.classList.contains('shot')) {
    if (compact || current < position || current >= position + count) snapRail(current, true)
    target = items[current]
  } else if (target?.dataset.open !== shots[current][0]) {
    target = $('.device[data-open="' + shots[current][0] + '"]')
  }
  const box = target?.getBoundingClientRect()
  const visible = box && box.bottom > 0 && box.top < innerHeight && box.width > 0
  morph(visible && $('.photo').firstElementChild, () => {
    dialog.close()
    target?.focus({preventScroll: true})
  }, () => visual(target))
}
$('.close').onclick = closeShot
dialog.onclick = event => { if (event.target === dialog) closeShot() }
dialog.oncancel = event => {
  event.preventDefault()
  closeShot()
}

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

const links = all('header nav a')
function markSection() {
  const atBottom = innerHeight + scrollY >= document.body.scrollHeight - 4
  let active = links[0]
  links.forEach(link => { if ($(link.hash).getBoundingClientRect().top < innerHeight * .4) active = link })
  if (atBottom) active = links.at(-1)
  links.forEach(link => {
    link.classList.toggle('here', link === active)
    if (link === active) link.setAttribute('aria-current', 'location')
    else link.removeAttribute('aria-current')
  })
}
new ResizeObserver(markSection).observe(document.body)
addEventListener('scroll', markSection, {passive: true})
markSection()

const NS = 'http://www.w3.org/2000/svg'
const layer = document.createElementNS(NS, 'svg')
layer.setAttribute('class', 'shapes')
layer.setAttribute('aria-hidden', 'true')
document.body.prepend(layer)
const shapes = [
  [9, .09, 150, .03, .3, .11],
  [8, .17, 110, .94, .2, .06],
  [12, .06, 170, .9, .88, .16],
  [4, .22, 130, .1, .9, .09],
  [7, .12, 85, .52, .96, .2]
].map(([n, depth, size, px, py, speed]) => {
  const node = document.createElementNS(NS, 'path')
  const points = Array.from({length: 180}, (_, i) => {
    const a = i * Math.PI / 90
    const radius = size * (1 + depth * Math.cos(n * a))
    return (Math.cos(a) * radius).toFixed(1) + ' ' + (Math.sin(a) * radius).toFixed(1)
  })
  node.setAttribute('d', 'M' + points.join('L') + 'Z')
  layer.append(node)
  return {node, size, speed, x: px, y: py, vx: 0, vy: 0, angle: 0, spin: 0}
})

let held, pending
let width = 1, height = 1, scale, offset = 0
let lastTime = 0, motion
function draw(s) {
  s.node.setAttribute('transform', 'translate(' + s.x + ' ' + s.y + ') rotate(' + s.angle * 180 / Math.PI + ') scale(' + scale + ')')
}
function moveBackground() {
  const y = calm.matches ? 0 : scrollY
  const dy = y - offset
  offset = y
  for (const s of shapes) {
    if (s === held?.shape) continue
    s.y -= dy * s.speed
    const span = height + s.r * 2
    while (s.y < -s.r) s.y += span
    while (s.y > height + s.r) s.y -= span
    draw(s)
  }
}
function resizeBackground() {
  const box = layer.getBoundingClientRect()
  scale = clamp(box.width / 1280, .38, 1)
  for (const s of shapes) {
    s.x *= box.width / width
    s.y *= box.height / height
    s.r = s.size * scale * 1.22
  }
  width = box.width
  height = box.height
  moveBackground()
}
resizeBackground()
new ResizeObserver(resizeBackground).observe(layer)
addEventListener('scroll', moveBackground, {passive: true})
calm.addEventListener('change', moveBackground)

function advance(s, dt) {
  if (held?.shape === s) {
    const a = s.angle - held.angle
    const rx = held.rx * Math.cos(a) - held.ry * Math.sin(a)
    const ry = held.rx * Math.sin(a) + held.ry * Math.cos(a)
    const dx = held.x - s.x - rx
    const dy = held.y - s.y - ry
    const torque = (rx * dy - ry * dx) / (s.r * s.r)
    s.spin += (clamp(torque * 460, -140, 140) - s.spin * 12) * dt
    s.vx += (dx * 560 - s.vx * 36) * dt
    s.vy += (dy * 560 - s.vy * 36) * dt
  } else {
    const friction = Math.exp(-1.65 * dt)
    s.vx *= friction
    s.vy *= friction
    s.spin *= Math.exp(-1.35 * dt)
  }
  s.angle += s.spin * dt
  s.x += s.vx * dt
  s.y += s.vy * dt
  if (held?.shape === s) return
  for (const [axis, velocity, limit] of [['x','vx',width], ['y','vy',height]]) {
    const pad = s.r * .2
    if (s[axis] < pad && s[velocity] < 0 || s[axis] > limit - pad && s[velocity] > 0) {
      s[velocity] *= -.68
    }
  }
}
function animateShapes(now) {
  motion = null
  const elapsed = clamp((now - lastTime) / 1000, 0, .05)
  const steps = Math.max(1, Math.ceil(elapsed * 120))
  lastTime = now
  let moving = false
  for (const s of shapes) {
    if (calm.matches) {
      s.vx = s.vy = s.spin = 0
      continue
    }
    if (held?.shape !== s && Math.hypot(s.vx, s.vy) < 2 && Math.abs(s.spin) < .02) continue
    for (let i = 0; i < steps; i++) advance(s, elapsed / steps)
    draw(s)
    moving = true
  }
  if (moving) motion = requestAnimationFrame(animateShapes)
}
function animateBackground() {
  if (motion || calm.matches) return
  lastTime = performance.now()
  motion = requestAnimationFrame(animateShapes)
}

function shapeAt({clientX, clientY, target}) {
  if (target.closest('button, a, input, details, header, footer, dialog, .panel, .rail, .spark')) return
  const point = new DOMPoint(clientX, clientY)
  return shapes.findLast(s => Math.abs(clientX - s.x) <= s.r && Math.abs(clientY - s.y) <= s.r &&
    s.node.isPointInFill(point.matrixTransform(s.node.getScreenCTM().inverse())))
}
function grabShape(grip) {
  held = grip
  pending = null
  const s = held.shape
  s.vx = s.vy = s.spin = 0
  document.body.classList.add('holding')
  if (!grip.touch) document.body.setPointerCapture(held.id)
  animateBackground()
  feedback()
}
addEventListener('pointerdown', event => {
  if (!event.isPrimary || event.button !== 0 || held) return
  const shape = shapeAt(event)
  if (!shape) return
  const {clientX: x, clientY: y} = event
  const grip = {shape, x, y, rx: x - shape.x, ry: y - shape.y, angle: shape.angle, id: event.pointerId, time: event.timeStamp}
  if (event.pointerType === 'touch') pending = {...grip, touch: true}
  else {
    event.preventDefault()
    grabShape(grip)
  }
})
addEventListener('touchmove', event => {
  if (!event.cancelable || event.touches.length !== 1) return
  if (pending) {
    const t = event.touches[0]
    if (event.timeStamp - pending.time < 160 && Math.abs(t.clientY - pending.y) > Math.abs(t.clientX - pending.x)) {
      pending = null
      return
    }
    grabShape(pending)
    held.x = t.clientX
    held.y = t.clientY
  }
  if (held) event.preventDefault()
}, {passive: false})
addEventListener('pointermove', event => {
  if (!held) {
    if (event.pointerType === 'mouse') document.body.classList.toggle('over', !!shapeAt(event))
    return
  }
  if (event.pointerId !== held.id) return
  held.x = event.clientX
  held.y = event.clientY
  if (calm.matches) {
    held.shape.x = held.x - held.rx
    held.shape.y = held.y - held.ry
    draw(held.shape)
  }
})
function dropShape(event) {
  if (pending && (event.pointerId == null || event.pointerId === pending.id)) pending = null
  if (!held || event.pointerId != null && event.pointerId !== held.id) return
  const s = held.shape
  const momentum = event.type === 'pointerup' && !calm.matches ? 1 : 0
  s.vx = clamp(s.vx, -2200, 2200) * momentum
  s.vy = clamp(s.vy, -2200, 2200) * momentum
  s.spin = clamp(s.spin, -9, 9) * momentum
  held = null
  document.body.classList.remove('holding', 'over')
  animateBackground()
}
for (const type of ['pointerup', 'pointercancel', 'lostpointercapture', 'blur']) addEventListener(type, dropShape)
