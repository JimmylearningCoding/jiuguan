<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'

type Mode = 'datetime' | 'date'
const props = withDefaults(defineProps<{
  modelValue?: string | null
  mode?: Mode
  placeholder?: string
  clearable?: boolean
}>(), {
  modelValue: '',
  mode: 'datetime',
  placeholder: '请选择日期时间',
  clearable: true,
})

const emit = defineEmits<{ (e: 'update:modelValue', value: string): void }>()
const open = ref(false)
const trigger = ref<HTMLElement | null>(null)
const panel = ref<HTMLElement | null>(null)
const panelStyle = ref<Record<string, string>>({})
const viewYear = ref(new Date().getFullYear())
const viewMonth = ref(new Date().getMonth())
const draftDate = ref(new Date())
const draftHour = ref(0)
const draftMinute = ref(0)
const draftSecond = ref(0)

const pad = (n: number) => String(n).padStart(2, '0')
const months = ['1月','2月','3月','4月','5月','6月','7月','8月','9月','10月','11月','12月']
const weekdays = ['日','一','二','三','四','五','六']

function parse(value?: string | null) {
  if (!value) return null
  const m = String(value).match(/^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2})(?::(\d{2}))?)?/)
  if (!m) return null
  return { year: +m[1], month: +m[2] - 1, day: +m[3], hour: +(m[4] || 0), minute: +(m[5] || 0), second: +(m[6] || 0) }
}
function fmt(d: Date, withTime = true) {
  const base = `${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())}`
  return withTime ? `${base} ${pad(draftHour.value)}:${pad(draftMinute.value)}:${pad(draftSecond.value)}` : base
}
const parsed = computed(() => parse(props.modelValue))
const display = computed(() => {
  const p = parsed.value
  if (!p) return ''
  return props.mode === 'date' ? `${p.year}-${pad(p.month+1)}-${pad(p.day)}` : `${p.year}-${pad(p.month+1)}-${pad(p.day)} ${pad(p.hour)}:${pad(p.minute)}`
})
const timeText = computed(() => `${pad(draftHour.value)}:${pad(draftMinute.value)}`)
const weekDays = computed(() => {
  const first = new Date(viewYear.value, viewMonth.value, 1)
  const start = new Date(viewYear.value, viewMonth.value, 1 - first.getDay())
  return Array.from({ length: 42 }, (_, i) => {
    const d = new Date(start); d.setDate(start.getDate() + i)
    return { date: d, inMonth: d.getMonth() === viewMonth.value, today: sameDay(d, new Date()) }
  })
})
const hours = Array.from({ length: 24 }, (_, i) => pad(i))
const minutes = Array.from({ length: 60 }, (_, i) => pad(i))

function sameDay(a: Date, b: Date) { return a.getFullYear()===b.getFullYear() && a.getMonth()===b.getMonth() && a.getDate()===b.getDate() }
function setDraft(value?: string | null) {
  const p = parse(value)
  const d = p ? new Date(p.year, p.month, p.day) : new Date()
  draftDate.value = d
  draftHour.value = p ? p.hour : d.getHours()
  draftMinute.value = p ? p.minute : d.getMinutes()
  draftSecond.value = p ? p.second : 0
  viewYear.value = d.getFullYear(); viewMonth.value = d.getMonth()
}
function show() {
  if (open.value) { close(); return }
  setDraft(props.modelValue)
  open.value = true
  nextTick(() => { position(); document.addEventListener('click', outside, true) })
}
function position() {
  if (!trigger.value) return
  const r = trigger.value.getBoundingClientRect()
  const width = 330
  const height = props.mode === 'date' ? 392 : 448
  let left = Math.min(Math.max(8, r.left), window.innerWidth - width - 8)
  let top = r.bottom + 6
  if (top + height > window.innerHeight - 8) top = Math.max(8, r.top - height - 6)
  panelStyle.value = { left: `${left}px`, top: `${top}px`, width: `${width}px` }
}
function close() {
  open.value = false
  document.removeEventListener('click', outside, true)
}
function outside(e: MouseEvent) {
  const t = e.target as Node
  if (trigger.value?.contains(t) || panel.value?.contains(t)) return
  close()
}
function prevMonth() { if (--viewMonth.value < 0) { viewMonth.value = 11; viewYear.value-- } }
function nextMonth() { if (++viewMonth.value > 11) { viewMonth.value = 0; viewYear.value++ } }
function prevYear() { viewYear.value-- }
function nextYear() { viewYear.value++ }
function chooseDay(d: Date) { draftDate.value = d; viewYear.value = d.getFullYear(); viewMonth.value = d.getMonth() }
function now() {
  const d = new Date(); draftDate.value = d; draftHour.value = d.getHours(); draftMinute.value = d.getMinutes(); draftSecond.value = 0
  viewYear.value = d.getFullYear(); viewMonth.value = d.getMonth()
}
function confirm() {
  emit('update:modelValue', fmt(draftDate.value, props.mode === 'datetime'))
  close()
}
function clear() { emit('update:modelValue', ''); close() }
function keydown(e: KeyboardEvent) {
  if (e.key === 'Escape') close()
  if (e.key === 'Enter' && open.value) confirm()
}
watch(() => props.modelValue, v => { if (open.value) setDraft(v) })
onMounted(() => { document.addEventListener('keydown', keydown); window.addEventListener('resize', position); window.addEventListener('scroll', position, true) })
onBeforeUnmount(() => { document.removeEventListener('keydown', keydown); document.removeEventListener('click', outside, true); window.removeEventListener('resize', position); window.removeEventListener('scroll', position, true) })
</script>

<template>
  <div class="dtp">
    <button type="button" ref="trigger" class="dtp-trigger" :class="{ open }" :aria-label="mode==='date' ? '选择日期' : '选择日期时间'" @click="show">
      <span class="dtp-icon" aria-hidden="true">
        <svg v-if="mode==='date'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="5" width="18" height="16" rx="2"/><path d="M16 3v4M8 3v4M3 10h18"/></svg>
        <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/></svg>
      </span>
      <span v-if="display" class="dtp-value">{{ display }}</span>
      <span v-else class="dtp-placeholder">{{ placeholder }}</span>
      <span v-if="clearable && display" class="dtp-clear" @click.stop="clear">×</span>
      <span v-else class="dtp-arrow">▾</span>
    </button>
    <Teleport to="body">
      <div v-if="open" ref="panel" class="dtp-panel" :style="panelStyle" @click.stop>
        <div class="dtp-head">
          <button type="button" class="dtp-nav" @click="prevYear">«</button>
          <button type="button" class="dtp-nav" @click="prevMonth">‹</button>
          <div class="dtp-title">{{ viewYear }}年 {{ months[viewMonth] }}</div>
          <button type="button" class="dtp-nav" @click="nextMonth">›</button>
          <button type="button" class="dtp-nav" @click="nextYear">»</button>
        </div>
        <div class="dtp-week"><span v-for="w in weekdays" :key="w">{{ w }}</span></div>
        <div class="dtp-days">
          <button v-for="(d,i) in weekDays" :key="i" type="button" class="dtp-day" :class="{ muted:!d.inMonth, today:d.today, selected:sameDay(d.date,draftDate) }" @click="chooseDay(d.date)">{{ d.date.getDate() }}</button>
        </div>
        <div v-if="mode==='datetime'" class="dtp-time">
          <span class="dtp-time-label">时间</span>
          <select v-model.number="draftHour" class="dtp-select"><option v-for="h in hours" :key="h" :value="Number(h)">{{ h }}</option></select>
          <span>:</span>
          <select v-model.number="draftMinute" class="dtp-select"><option v-for="m in minutes" :key="m" :value="Number(m)">{{ m }}</option></select>
          <span class="dtp-time-preview">{{ timeText }}</span>
        </div>
        <div class="dtp-actions">
          <button type="button" class="dtp-link" @click="now">{{ mode==='date' ? '今天' : '现在' }}</button>
          <span class="dtp-spacer" />
          <button v-if="clearable" type="button" class="dtp-link" @click="clear">清除</button>
          <button type="button" class="dtp-cancel" @click="close">取消</button>
          <button type="button" class="dtp-ok" @click="confirm">确定</button>
        </div>
      </div>
    </Teleport>
  </div>
</template>

<style scoped>
.dtp{position:relative;width:100%}.dtp-trigger{width:100%;min-height:34px;display:flex;align-items:center;gap:7px;background:#0b0b0b;border:1px solid var(--st-border,#332e28);border-radius:5px;color:var(--st-text,#eee);padding:7px 9px;font-size:12px;text-align:left;cursor:pointer}.dtp-trigger.open,.dtp-trigger:focus{border-color:var(--st-accent,#b52a32);outline:none}.dtp-icon{display:inline-flex;align-items:center;justify-content:center;width:16px;height:16px;color:#a78b5e;flex:0 0 16px}.dtp-icon svg{width:15px;height:15px}.dtp-value{flex:1;color:#eee}.dtp-placeholder{flex:1;color:#777}.dtp-clear,.dtp-arrow{color:#8d8175;font-size:13px;padding:0 2px}.dtp-clear:hover{color:#fff}.dtp-panel{position:fixed;z-index:1000;background:#141414;border:1px solid #3a332c;border-radius:9px;box-shadow:0 18px 50px #000c;padding:10px;color:#eee;font-size:12px}.dtp-head{display:flex;align-items:center;gap:2px;margin-bottom:8px}.dtp-nav{width:26px;height:26px;border:0;background:transparent;color:#b8aa96;font-size:16px;cursor:pointer;border-radius:4px}.dtp-nav:hover{background:#24201b;color:#fff}.dtp-title{flex:1;text-align:center;color:#f1e6d4;font-size:13px;font-weight:600}.dtp-week{display:grid;grid-template-columns:repeat(7,1fr);color:#766b5d;font-size:10px;text-align:center;padding:3px 0}.dtp-days{display:grid;grid-template-columns:repeat(7,1fr);gap:2px}.dtp-day{height:31px;border:0;background:transparent;color:#d8d0c4;border-radius:4px;cursor:pointer;font-size:12px}.dtp-day:hover{background:#2a241d;color:#fff}.dtp-day.muted{color:#514a40}.dtp-day.today{color:#e6b96d}.dtp-day.selected{background:#b52a32;color:#fff;font-weight:700}.dtp-time{display:flex;align-items:center;gap:5px;border-top:1px solid #2b2721;margin-top:8px;padding-top:8px}.dtp-time-label{color:#8d8175;font-size:10px;margin-right:2px}.dtp-select{background:#0b0b0b;border:1px solid #3a332c;color:#eee;border-radius:4px;padding:4px 5px;font-size:12px}.dtp-time-preview{margin-left:auto;color:#a78b5e;font-size:11px}.dtp-actions{display:flex;align-items:center;gap:8px;border-top:1px solid #2b2721;margin-top:8px;padding-top:8px}.dtp-spacer{flex:1}.dtp-link{border:0;background:transparent;color:#a78b5e;font-size:11px;cursor:pointer}.dtp-link:hover{color:#f1cf78}.dtp-cancel,.dtp-ok{border:1px solid #3a332c;background:#1b1814;color:#cfc5b6;border-radius:4px;padding:5px 10px;font-size:11px;cursor:pointer}.dtp-ok{background:#b52a32;border-color:#b52a32;color:#fff}.dtp-ok:hover{background:#c9343d}@media(max-width:700px){.dtp-panel{max-width:calc(100vw - 16px)}}
</style>
