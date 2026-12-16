const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { join } = require('node:path')
const test = require('node:test')
const vm = require('node:vm')

function display() {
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
  })
  const source = readFileSync(join(__dirname, '../public/tv-clock.js'), 'utf8')
  vm.runInContext(source + '\nstopped = false; clockTest = { queueSnapshot, tick, offline };', context)
  return { ...context.clockTest, time: element('time'), label: element('time-transition') }
}

const snapshot = (sampledAtMs, seconds, phase = 'RUNNING', revision = 1, stageIndex = 0) => ({
  sampledAtMs,
  clock: {
    battleId: 1, stageIndex, current: { kind: 'BLIND', level: stageIndex + 1 },
    remainingMs: seconds * 1000, phase, revision,
  },
  stats: {},
})

test('replays the running clock two seconds later with a fixed one-second cadence', () => {
  const tv = display()
  tv.queueSnapshot(snapshot(10000, 9), 0)
  tv.tick(1999)
  assert.equal(tv.time.textContent, '')
  tv.tick(2000)
  assert.equal(tv.time.textContent, '00:09')
  tv.queueSnapshot(snapshot(12000, 7.08), 2900)
  tv.tick(2999)
  assert.equal(tv.time.textContent, '00:09')
  tv.tick(3000)
  assert.equal(tv.time.textContent, '00:08')
  tv.tick(4000)
  assert.equal(tv.time.textContent, '00:07')
  tv.tick(5000)
  assert.equal(tv.time.textContent, '00:06')
})

test('a pause at six plays after the preceding numbers at their regular cadence', () => {
  const tv = display()
  tv.queueSnapshot(snapshot(10000, 9), 0)
  tv.tick(2000)
  tv.tick(3000)
  assert.equal(tv.time.textContent, '00:08')
  tv.tick(4000)
  assert.equal(tv.time.textContent, '00:07')
  tv.queueSnapshot(snapshot(13000, 6, 'PAUSED', 2), 4100)
  tv.tick(5000)
  tv.tick(9000)
  assert.equal(tv.time.textContent, '00:06')
  assert.equal(tv.time.hasAttribute('data-transition'), false)
})

test('a delayed browser callback shows a sync message instead of skipping numbers', () => {
  const tv = display()
  tv.queueSnapshot(snapshot(10000, 9), 0)
  tv.tick(2000)
  tv.tick(5000)
  assert.equal(tv.label.textContent, '正在同步时钟')
  assert.equal(tv.time.hasAttribute('data-transition'), true)
  tv.tick(5700)
  assert.equal(tv.time.textContent, '00:06')
})

test('a new level is shown on the delayed timeline', () => {
  const tv = display()
  tv.queueSnapshot(snapshot(10000, 2), 0)
  tv.tick(2000)
  tv.tick(3000)
  assert.equal(tv.time.textContent, '00:01')
  tv.queueSnapshot(snapshot(12000, 30, 'RUNNING', 1, 1), 3075)
  tv.tick(4000)
  assert.equal(tv.time.textContent, '00:30')
})

test('a late packet shows sync without increasing the delay for the next command', () => {
  const tv = display()
  tv.queueSnapshot(snapshot(10000, 9), 0)
  tv.tick(2000)
  tv.queueSnapshot(snapshot(12000, 7, 'PAUSED', 2), 4800)
  tv.tick(4800)
  assert.equal(tv.label.textContent, '正在同步时钟')
  assert.equal(tv.time.hasAttribute('data-transition'), true)
  tv.tick(5500)
  assert.equal(tv.time.textContent, '00:07')
  tv.queueSnapshot(snapshot(15400, 7, 'RUNNING', 3), 5475)
  tv.tick(7399)
  assert.equal(tv.time.textContent, '00:07')
  tv.tick(8400)
  assert.equal(tv.time.textContent, '00:06')
})
