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
  button.append(img, label)
  rail.append(button)
}

const items = [...rail.children]
const step = () => items[1].offsetLeft - items[0].offsetLeft
const position = () => Math.round(rail.scrollLeft / step())
const atEnd = () => rail.scrollWidth - rail.clientWidth - rail.scrollLeft < 2
function updateRail() {
  $('#screens .prev').disabled = rail.scrollLeft < 2
  $('#screens .next').disabled = atEnd()
  const first = position() + 1
  const last = atEnd() ? shots.length : Math.floor((rail.scrollLeft + rail.clientWidth + 16) / step())
  $('#counter').textContent = first + (last > first ? '–' + last : '') + ' / ' + shots.length
}
function moveRail(delta) {
  const count = Math.max(1, Math.floor(rail.clientWidth / step()) - 1)
  rail.scrollTo({left: (position() + delta * count) * step(), behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth'})
}
$('#screens .prev').onclick = () => moveRail(-1)
$('#screens .next').onclick = () => moveRail(1)
rail.addEventListener('scroll', updateRail)
new ResizeObserver(updateRail).observe(rail)
updateRail()

let current = 0
function showShot(index) {
  current = (index + shots.length) % shots.length
  const shot = shots[current]
  $('#caption').textContent = shot[lang === 'ru' ? 1 : 2]
  $('.photo').replaceChildren(imageFor(shot[0]))
  $('.viewer output').value = number(current + 1)
  if (!dialog.open) dialog.showModal()
}
all('[data-open]').forEach(button => {
  button.onclick = () => showShot(shots.findIndex(([key]) => key === button.dataset.open))
})
$('.viewer .prev').onclick = () => showShot(current - 1)
$('.viewer .next').onclick = () => showShot(current + 1)
$('.close').onclick = () => dialog.close()
dialog.onclick = event => { if (event.target === dialog) dialog.close() }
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
