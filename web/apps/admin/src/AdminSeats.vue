<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
const rooms = ref<any[]>([])
const room = ref<any>(null)
const images = ref<Record<number, string>>({})
const blobs = ref<Record<number, Blob>>({})
const loading = ref(false)
const msg = ref(''); const err = ref('')
const env = 'local'
async function load() {
  loading.value = true; err.value = ''
  try { const r = await http.get<ApiResult<any[]>>('/v1/rooms'); if (r.code !== 0) throw new Error(r.message); rooms.value = r.data || [] }
  catch (e) { err.value = e instanceof Error ? e.message : '加载失败' } finally { loading.value = false }
}
async function openRoom(r: any) {
  room.value = r; images.value = {}; blobs.value = {}
  for (let seat = 1; seat <= (r.seatCount || 9); seat++) {
    try {
      const token = sessionStorage.getItem('somtop.accessToken') || ''
      const res = await fetch(`/api/v1/admin/qrcodes/seat?roomId=${r.id}&seatNo=${seat}&env=${env}`, { headers: { Authorization: `Bearer ${token}` } })
      if (!res.ok) throw new Error('二维码生成失败')
      const blob = await res.blob(); blobs.value[seat] = blob; images.value[seat] = URL.createObjectURL(blob)
    } catch (e) { err.value = e instanceof Error ? e.message : '二维码生成失败' }
  }
}
function download(seat: number) {
  const blob = blobs.value[seat]; if (!blob) return
  const a = document.createElement('a'); a.href = URL.createObjectURL(blob); a.download = `room-${room.value.id}-seat-${seat}.png`; a.click(); URL.revokeObjectURL(a.href)
}
async function downloadRoom() {
  try {
    const token = sessionStorage.getItem('somtop.accessToken') || ''
    const res = await fetch(`/api/v1/admin/qrcodes/room/${room.value.id}/zip?env=${env}`, { headers: { Authorization: `Bearer ${token}` } })
    if (!res.ok) throw new Error('整桌二维码下载失败')
    const blob = await res.blob(); const a = document.createElement('a'); a.href = URL.createObjectURL(blob); a.download = `room-${room.value.id}-qrcodes.zip`; a.click(); URL.revokeObjectURL(a.href); msg.value = '整桌座位码已下载'
  } catch (e) { err.value = e instanceof Error ? e.message : '下载失败' }
}
onMounted(load)
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><h2>牌桌 / 座位码</h2><span class="st-tiny">二维码内容：{{ 'H5 地址 + storeId + roomId + seatNo' }} · env={{ env }}</span></div>
      <div class="room-grid">
        <div class="room-card" v-for="r in rooms" :key="r.id" :class="{on:room?.id===r.id}">
          <div class="room-top"><b>{{ r.name }}</b><span class="st-tag green">{{ r.seatCount || 9 }} 座</span></div>
          <p class="st-tiny">牌桌 ID {{ r.id }} · 可用</p>
          <div class="st-inline"><button class="st-btn primary sm" @click="openRoom(r)">查看座位码</button><button class="st-btn ghost sm" @click="openRoom(r); downloadRoom()">下载整桌码</button></div>
        </div>
      </div>
    </div>
    <div v-if="room" class="st-panel">
      <div class="st-panel-head"><div><h2>{{ room.name }} · 座位码</h2><span class="st-tiny">点击单座下载 PNG；整桌下载 ZIP</span></div><div class="st-inline"><button class="st-btn ghost sm" @click="openRoom(room)">刷新</button><button class="st-btn primary sm" @click="downloadRoom">下载整桌 ZIP</button></div></div>
      <div class="seat-grid">
        <div class="seat-card" v-for="n in room.seatCount || 9" :key="n">
          <div class="seat-no">座位 {{ n }}</div>
          <img v-if="images[n]" :src="images[n]" alt="座位码" />
          <div v-else class="st-tiny">生成中…</div>
          <button class="st-btn link" @click="download(n)">下载 PNG</button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.room-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:10px}.room-card{background:#0d0d0d;border:1px solid var(--st-border);border-radius:8px;padding:12px}.room-card.on{border-color:var(--st-accent)}.room-top{display:flex;justify-content:space-between;align-items:center}.room-top b{font-size:13px}.room-card p{margin:4px 0 10px}.seat-grid{display:grid;grid-template-columns:repeat(5,1fr);gap:8px}.seat-card{background:#0d0d0d;border:1px solid var(--st-border);border-radius:8px;padding:8px;text-align:center}.seat-card img{width:128px;height:128px;margin:4px auto;background:#fff;padding:4px;border-radius:3px}.seat-no{font-size:11px;color:var(--st-text-2);margin-bottom:4px}.seat-card .st-btn{font-size:10px}@media(max-width:1100px){.room-grid{grid-template-columns:1fr 1fr}.seat-grid{grid-template-columns:repeat(3,1fr)}}@media(max-width:700px){.room-grid,.seat-grid{grid-template-columns:1fr}}
</style>
