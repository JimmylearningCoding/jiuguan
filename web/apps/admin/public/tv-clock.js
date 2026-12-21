'use strict';

const token = location.hash.slice(1);
const element = id => document.getElementById(id);
const number = value => value == null ? '—' : Number(value).toLocaleString('zh-CN');
const stageLabel = stage => !stage ? '—' : stage.kind === 'BREAK' ? '休息' : '第 ' + stage.level + ' 级';
const phases = {
  RUNNING: '进行中', PAUSED: '已暂停', NOT_STARTED: '等待开赛',
  UNCONFIGURED: '未配置盲注', VOID: '比赛已作废', FINISHED: '盲注表已结束'
};
const endpoint = '/api/v1/clock-display';
const headers = { 'X-Display-Token': token };
let current;
let receivedAt;
let disconnected = false;
let shownSeconds;
let transition;
const transitionDuration = 700;
const playbackDelay = 2500;
const lateTolerance = 250;
let clockOffset;
let latestSample;
const queued = [];
let stream;
let watchdog;
let stopped = false;
const useLegacyRequest = typeof fetch === 'undefined' || typeof AbortController === 'undefined';
let usePolling = useLegacyRequest || typeof ReadableStream === 'undefined' || typeof TextDecoder === 'undefined';
let wakeLock;

function referenceSeconds(clock, now, anchor = receivedAt) {
  if (!clock || ['UNCONFIGURED', 'VOID'].includes(clock.phase)) return null;
  const elapsed = clock.phase === 'RUNNING' ? Math.max(0, now - anchor) : 0;
  const remaining = clock.remainingMs == null ? clock.remainingSeconds * 1000 : clock.remainingMs;
  return Math.max(0, Math.ceil((remaining - elapsed) / 1000));
}

function formatTime(seconds) {
  if (seconds == null) return '--:--';
  return String(Math.floor(seconds / 60)).padStart(2, '0') + ':' + String(seconds % 60).padStart(2, '0');
}

function writeDisplay() {
  const time = element('time');
  const label = element('time-transition');
  if (transition) {
    if (!time.hasAttribute('data-transition')) time.setAttribute('data-transition', '');
    if (label.textContent !== transition.label) label.textContent = transition.label;
    label.hidden = false;
    return;
  }
  const text = formatTime(shownSeconds);
  if (time.textContent !== text) time.textContent = text;
  time.removeAttribute('data-transition');
  label.hidden = true;
}

function tick(now = performance.now()) {
  while (queued.length && queued[0].playAt <= now) {
    const { snapshot, playAt } = queued.shift();
    show(snapshot, playAt, now);
  }
  if (!current || !current.clock || disconnected) return;
  const target = referenceSeconds(current.clock, now);
  if (transition && now < transition.until) return;
  if (!transition && shownSeconds != null && target != null && Math.abs(shownSeconds - target) > 1) {
    transition = { label: '正在同步时钟', until: now + transitionDuration };
    writeDisplay();
    return;
  }
  transition = undefined;
  shownSeconds = target;
  writeDisplay();
}

function queueSnapshot(snapshot, now = performance.now()) {
  const sample = snapshot.sampledAtMs;
  if (!Number.isFinite(sample) || (latestSample != null && sample < latestSample)) return;
  if (clockOffset == null) clockOffset = now - sample;
  const playAt = sample + clockOffset + playbackDelay;
  if (playAt < now - lateTolerance && (current && current.clock)) {
    // A late packet must not shift the playback time of later, timely packets.
    disconnected = true;
    transition = { label: '正在同步时钟', until: now + transitionDuration };
    writeDisplay();
  }
  latestSample = sample;
  queued.push({ snapshot, playAt });
}

function updateClock(snapshot, playAt, now) {
  const previous = current && current.clock;
  const clock = snapshot.clock;
  const sameStage = previous && clock && previous.battleId === clock.battleId &&
    previous.stageIndex === clock.stageIndex;
  const sameClock = sameStage && previous.phase === clock.phase && previous.revision === clock.revision;
  const target = referenceSeconds(clock, now, playAt);
  if (!sameClock || disconnected) {
    receivedAt = playAt;
    if (disconnected && transition) {
      shownSeconds = target;
    } else if (previous && clock && !sameStage && !disconnected) {
      // The level label and its new countdown are rendered together.
      transition = undefined;
      shownSeconds = target;
    } else if (shownSeconds != null && target != null && target !== shownSeconds &&
        (disconnected || target > shownSeconds || shownSeconds - target > 1)) {
      const label = disconnected ? '正在同步时钟' : (previous && previous.phase) !== clock.phase
        ? phases[clock.phase] : '时间已调整';
      transition = { label, until: now + transitionDuration };
    }
    current = snapshot;
  } else {
    // Retain the running anchor for this revision. New snapshots may arrive with variable latency.
    current = { ...snapshot, clock: previous };
  }
  if (!previous || !clock || target == null) {
    transition = undefined;
    shownSeconds = target;
  }
  disconnected = false;
  writeDisplay();
}

function show(snapshot, playAt, now) {
  updateClock(snapshot, playAt, now);
  document.body.removeAttribute('data-offline');
  element('connection').textContent = '已同步';
  element('location').textContent = snapshot.storeName + ' · ' + snapshot.roomName;
  element('battle').hidden = !snapshot.battleName;
  element('battle').textContent = snapshot.battleName || '';
  const clock = snapshot.clock;
  element('board').hidden = !clock;
  element('message').hidden = !!clock;
  if (!clock) {
    const destinations = snapshot.destinations || [];
    element('message').textContent = {
      WAITING: '等待比赛',
      ENDED: '比赛已结束 · 等待下一场',
      MOVED: destinations.length ? '本桌已并桌 · 请前往 ' + destinations.join('、') + ' 查看座位' : '本桌已并桌 · 请向荷官确认新座位'
    }[snapshot.status] || '等待比赛';
    return;
  }
  element('level').textContent = stageLabel(clock.current);
  const stage = clock.current;
  element('phase').textContent = clock.phase === 'RUNNING' && (stage && stage.kind) === 'BREAK' ? '休息中' : phases[clock.phase];
  element('blinds').hidden = (stage && stage.kind) !== 'BLIND';
  element('small').textContent = number(stage && stage.smallBlind);
  element('big').textContent = number(stage && stage.bigBlind);
  element('ante').textContent = number(stage && stage.ante);
  const next = clock.next;
  let nextText = next ? stageLabel(next) + ' · ' + next.durationSeconds / 60 + ' 分钟' : '—';
  if ((next && next.kind) === 'BLIND') nextText += ' · ' + number(next.smallBlind) + ' / ' + number(next.bigBlind) + ' · Ante ' + number(next.ante);
  element('next').textContent = '下一阶段  ' + nextText;
  ['remaining', 'entries', 'chips', 'average', 'rebuys', 'addOns'].forEach(key => {
    element(key).textContent = number(snapshot.stats && snapshot.stats[key]);
  });
}

function offline() {
  if (stopped) return;
  disconnected = true;
  queued.length = 0;
  document.body.setAttribute('data-offline', '');
  element('connection').textContent = '连接中断 · 正在重连';
  if (!current) element('message').textContent = '正在重连牌桌…';
}

function invalid() {
  stopped = true;
  current = undefined;
  element('location').textContent = '牌桌盲注时钟';
  element('battle').hidden = true;
  element('board').hidden = true;
  element('message').hidden = false;
  element('message').textContent = '请向店长获取有效的牌桌链接';
  element('connection').textContent = '链接无效';
}

function resetWatchdog() {
  clearTimeout(watchdog);
  watchdog = setTimeout(() => {
    offline();
    stream.abort();
  }, 6500);
}

async function readEvents(response) {
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';
  while (!stopped) {
    const chunk = await reader.read();
    if (chunk.done) break;
    buffer += decoder.decode(chunk.value, { stream: true });
    let end;
    while ((end = buffer.indexOf('\n\n')) !== -1) {
      const event = buffer.slice(0, end);
      buffer = buffer.slice(end + 2);
      if (event.startsWith('event:invalid')) { invalid(); return; }
      if (event.startsWith('event:unavailable')) return;
      const data = event.split('\n').find(line => line.startsWith('data:'));
      if (data) { queueSnapshot(JSON.parse(data.slice(5))); resetWatchdog(); }
    }
  }
}

// Some vendor WebViews provide XMLHttpRequest but no working fetch cancellation.
function connectLegacy() {
  if (stopped) return;
  const xhr = new XMLHttpRequest();
  stream = xhr;
  xhr.open('GET', endpoint);
  xhr.timeout = 6500;
  xhr.setRequestHeader('X-Display-Token', token);
  xhr.onload = () => {
    if (xhr.status === 404) { invalid(); return; }
    if (xhr.status === 200) {
      try {
        queueSnapshot(JSON.parse(xhr.responseText));
      } catch (error) {
        offline();
      }
    } else {
      offline();
    }
    setTimeout(connectLegacy, 2000);
  };
  xhr.onerror = xhr.ontimeout = xhr.onabort = () => {
    offline();
    if (!stopped) setTimeout(connectLegacy, 2000);
  };
  xhr.send();
}

async function connect() {
  if (stopped) return;
  stream = new AbortController();
  resetWatchdog();
  let pollSucceeded = false;
  try {
    const response = await fetch(endpoint + (usePolling ? '' : '/stream'), {
      headers, cache: 'no-store', credentials: 'omit', signal: stream.signal
    });
    if (response.status === 404) { invalid(); return; }
    if (!response.ok) throw new Error('Display unavailable');
    if (usePolling) {
      queueSnapshot(await response.json());
      pollSucceeded = true;
    } else if (response.body && response.body.getReader) {
      await readEvents(response);
    } else {
      usePolling = true;
    }
  } catch (error) {
    // Keep the last confirmed display until the server can be reached again.
  } finally {
    clearTimeout(watchdog);
    stream.abort();
    if (!stopped) {
      if (!pollSucceeded) offline();
      setTimeout(connect, 2000);
    }
  }
}

async function keepAwake() {
  if (!wakeLock && !document.hidden && navigator.wakeLock) {
    try {
      wakeLock = await navigator.wakeLock.request('screen');
      wakeLock.addEventListener('release', () => { wakeLock = undefined; });
    } catch (error) { /* The TV may manage its own sleep settings. */ }
  }
}

if (document.documentElement.requestFullscreen) {
  element('fullscreen').hidden = false;
  element('fullscreen').addEventListener('click', async () => {
    try {
      if (document.fullscreenElement) await document.exitFullscreen();
      else await document.documentElement.requestFullscreen();
      await keepAwake();
    } catch (error) { /* Some TVs provide fullscreen in browser settings. */ }
  });
  document.addEventListener('fullscreenchange', () => {
    element('fullscreen').textContent = document.fullscreenElement ? '退出全屏' : '全屏';
  });
}
document.addEventListener('visibilitychange', keepAwake);
window.addEventListener('hashchange', () => location.reload());
window.addEventListener('offline', () => { offline(); if (stream) stream.abort(); });
setInterval(tick, 100);

if (/^[A-Za-z0-9_-]{43}$/.test(token)) {
  if (useLegacyRequest) connectLegacy();
  else connect();
  keepAwake();
}
else invalid();
