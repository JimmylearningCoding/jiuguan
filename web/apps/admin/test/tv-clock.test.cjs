const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { join } = require('node:path')
const test = require('node:test')
const vm = require('node:vm')

function display(globals = {}) {
  const elements = new Map()
  const element = id => {
    if (!elements.has(id)) {
      const attributes = new Set()
      elements.set(id, {
        textContent: '', hidden: false,
        hasAttribute: name => attributes.has(name),
        setAttribute: name => attributes.add(name),
        removeAttribute: name => attributes.delete(name),
      })
    }
    return elements.get(id)
  }
  const context = vm.createContext({
    location: { hash: '' },
    document: { body: element('body'), documentElement: {}, getElementById: element, addEventListener() {} },
    window: { addEventListener() {} },
    setInterval() {},
    clockTest: undefined,
    ...globals,
  })
  const source = readFileSync(join(__dirname, '../public/tv-clock.js'), 'utf8')
  vm.runInContext(source + '\nstopped = false; clockTest = { queueSnapshot, tick, offline, connectLegacy };', context)
  return { ...context.clockTest, time: element('time'), label: element('time-transition'), location: element('location') }
}

const snapshot = (sampledAtMs, seconds, phase = 'RUNNING', revision = 1, stageIndex = 0) => ({
  sampledAtMs,
  clock: {
    battleId: 1, stageIndex, current: { kind: 'BLIND', level: stageIndex + 1 },
    remainingMs: seconds * 1000, phase, revision,
  },
  stats: {},
})

test('replays the running clock 2.5 seconds later with a fixed one-second cadence', () => {
  const tv = display()
  tv.queueSnapshot(snapshot(10000, 9), 0)
  tv.tick(2499)
  assert.equal(tv.time.textContent, '')
  tv.tick(2500)
  assert.equal(tv.time.textContent, '00:09')
  tv.queueSnapshot(snapshot(12000, 7.08), 3400)
  tv.tick(3499)
  assert.equal(tv.time.textContent, '00:09')
  tv.tick(3500)
  assert.equal(tv.time.textContent, '00:08')
  tv.tick(4500)
  assert.equal(tv.time.textContent, '00:07')
  tv.tick(5500)
  assert.equal(tv.time.textContent, '00:06')
})

test('a pause at six plays after the preceding numbers at their regular cadence', () => {
  const tv = display()
  tv.queueSnapshot(snapshot(10000, 9), 0)
  tv.tick(2500)
  tv.tick(3500)
  assert.equal(tv.time.textContent, '00:08')
  tv.tick(4500)
  assert.equal(tv.time.textContent, '00:07')
  tv.queueSnapshot(snapshot(13000, 6, 'PAUSED', 2), 4600)
  tv.tick(5500)
  tv.tick(9500)
  assert.equal(tv.time.textContent, '00:06')
  assert.equal(tv.time.hasAttribute('data-transition'), false)
})

test('a delayed browser callback shows a sync message instead of skipping numbers', () => {
  const tv = display()
  tv.queueSnapshot(snapshot(10000, 9), 0)
  tv.tick(2500)
  tv.tick(5500)
  assert.equal(tv.label.textContent, '正在同步时钟')
  assert.equal(tv.time.hasAttribute('data-transition'), true)
  tv.tick(6200)
  assert.equal(tv.time.textContent, '00:06')
})

test('a new level is shown on the delayed timeline', () => {
  const tv = display()
  tv.queueSnapshot(snapshot(10000, 2), 0)
  tv.tick(2500)
  tv.tick(3500)
  assert.equal(tv.time.textContent, '00:01')
  tv.queueSnapshot(snapshot(12000, 30, 'RUNNING', 1, 1), 3575)
  tv.tick(4500)
  assert.equal(tv.time.textContent, '00:30')
})

test('a late packet shows sync without increasing the delay for the next command', () => {
  const tv = display()
  tv.queueSnapshot(snapshot(10000, 9), 0)
  tv.tick(2500)
  tv.queueSnapshot(snapshot(12000, 7, 'PAUSED', 2), 4800)
  tv.tick(4800)
  assert.equal(tv.label.textContent, '正在同步时钟')
  assert.equal(tv.time.hasAttribute('data-transition'), true)
  tv.tick(5500)
  assert.equal(tv.time.textContent, '00:07')
  tv.queueSnapshot(snapshot(15400, 7, 'RUNNING', 3), 5475)
  tv.tick(7899)
  assert.equal(tv.time.textContent, '00:07')
  tv.tick(8900)
  assert.equal(tv.time.textContent, '00:06')
})

test('legacy WebViews poll using the same token and render the delayed clock', () => {
  const token = 'a'.repeat(43)
  const requests = []
  const scheduled = []
  class Request {
    open(method, url) { this.method = method; this.url = url }
    setRequestHeader(name, value) { this.header = [name, value] }
    send() { requests.push(this) }
  }
  const tv = display({
    location: { hash: '#' + token },
    XMLHttpRequest: Request,
    performance: { now: () => 0 },
    navigator: {},
    setTimeout: (callback, delay) => scheduled.push({ callback, delay }),
  })
  assert.equal(requests.length, 1)
  const request = requests[0]
  assert.equal(request.method, 'GET')
  assert.equal(request.url, '/api/v1/clock-display')
  assert.deepEqual(request.header, ['X-Display-Token', token])
  request.status = 200
  request.responseText = JSON.stringify(snapshot(10000, 9))
  request.onload()
  tv.tick(2499)
  assert.equal(tv.time.textContent, '')
  tv.tick(2500)
  assert.equal(tv.time.textContent, '00:09')
  assert.equal(scheduled[0].delay, 2000)
  scheduled[0].callback()
  assert.equal(requests.length, 2)
  requests[1].status = 404
  requests[1].onload()
  assert.equal(scheduled.length, 1)
})
