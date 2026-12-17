<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import { getQrBlob, setQrBlob } from './qrCache'
import { cacheKey, getPageCache, setPageCache } from './pageCache'

const tab = ref<'rooms'|'booths'>('rooms')
const rooms = ref<any[]>([])
const booths = ref<any[]>([])
const roomModal = ref(false)
const boothModal = ref(false)
const boothQrOpen = ref(false)
const boothQr = ref<any>(null)
const boothQrUrl = ref('')
const boothQrImage = ref('')
const boothQrBlob = ref<Blob | null>(null)
const seatOpen = ref(false)
const selectedRoom = ref<any>(null)
const env = ref<'release'|'trial'|'develop'>('release')
const seats = ref<any[]>([])
const seatImages = ref<Record<number,string>>({})
const seatBlobs = ref<Record<number,Blob>>({})
const roomForm = ref({ tableId: null as number|null, name:'', seatCount:9 })
const boothForm = ref<any>({ id:null, boothNo:null, name:'', sort:0, status:1 })
const msg = ref(''); const err = ref('')
const envs = [{value:'release',label:'正式版'},{value:'trial',label:'H5版'},{value:'develop',label:'H5测试版'}]
const SEATS_CACHE='seats'
type SeatsCache={rooms:any[];booths:any[]}
function readSeatsCache(){ const c=getPageCache<SeatsCache>(cacheKey(SEATS_CACHE)); if(!c) return false; rooms.value=c.rooms||[]; booths.value=c.booths||[]; return true }
function writeSeatsCache(){ setPageCache(cacheKey(SEATS_CACHE),{rooms:rooms.value,booths:booths.value} as SeatsCache) }

const displayRoom = ref<any>(null)
const displayUrl = ref('')
const displayBusy = ref(false)
const displayError = ref('')
const displayNotice = ref('')

const pairCode = ref('')
const pairBusy = ref(false)
let pairTimer: ReturnType<typeof setTimeout> | undefined
let displayVersion = 0

function clearPairCode() {
  if (pairTimer) clearTimeout(pairTimer)
  pairCode.value = ''
}

function closeDisplay() {
  displayVersion++
  clearPairCode()
  displayRoom.value = null
}

async function generatePairCode() {
  const room = displayRoom.value
  if (!room || pairBusy.value || displayBusy.value) return
  const version = displayVersion
  clearPairCode()
  pairBusy.value = true
  displayError.value = ''
  try {
    const result = await http.post<ApiResult<{ code: string; expiresInSeconds: number }>>(
      `/v1/rooms/${room.id}/clock-display/pairing`)
    if (result.code !== 0) throw new Error(result.message)
    if (version !== displayVersion) return
    pairCode.value = result.data.code
    pairTimer = setTimeout(clearPairCode, result.data.expiresInSeconds * 1000)
  } catch (e) {
    if (version === displayVersion) displayError.value = e instanceof Error ? e.message : '生成配对码失败'
  } finally {
    pairBusy.value = false
  }
}

async function loadDisplay(room: any, rotate = false) {
  if (displayBusy.value || pairBusy.value) return
  if (rotate && !window.confirm('重置后原电视链接会立即失效。确认重置？')) return
  displayVersion++
  clearPairCode()
  displayRoom.value = room
  displayUrl.value = ''
  displayError.value = ''
  displayNotice.value = ''
  displayBusy.value = true
  try {
    const result = await http.post<ApiResult<string>>(`/v1/rooms/${room.id}/clock-display?rotate=${rotate}`)
    if (result.code !== 0) throw new Error(result.message)
    displayUrl.value = new URL(`/tv-clock.html#${result.data}`, location.origin).href
  } catch (e) {
    displayError.value = e instanceof Error ? e.message : '读取电视链接失败'
  } finally {
    displayBusy.value = false
  }
}

async function copyDisplay() {
  try {
    await navigator.clipboard.writeText(displayUrl.value)
    displayNotice.value = '电视链接已复制'
    displayError.value = ''
  } catch {
    displayNotice.value = ''
    displayError.value = '请选中上方网址手动复制'
  }
}

function fmt(s:any){ return s ? String(s).replace('T',' ').slice(0,16) : '—' }
function typeLabel(v:any){ return String(v).toUpperCase()==='MULTI'?'多桌':'单桌' }
async function load(){
  err.value=''
  try {
    const [r,b] = await Promise.all([http.get<ApiResult<any[]>>('/v1/rooms'), http.get<ApiResult<any[]>>('/v1/booths')])
    if(r.code!==0) throw new Error(r.message); if(b.code!==0) throw new Error(b.message)
    rooms.value=r.data||[]; booths.value=b.data||[]; writeSeatsCache()
  } catch(e){ err.value=e instanceof Error?e.message:'加载失败' }
}
function openRoomModal(){ roomForm.value={ tableId:null, name:'', seatCount:9 }; roomModal.value=true }
async function saveRoom(){
  if(!roomForm.value.name.trim()){ err.value='请输入牌桌名称'; return }
  try { const r=await http.post<ApiResult<any>>('/v1/rooms',{ tableId:roomForm.value.tableId||null, name:roomForm.value.name.trim(), seatCount:Number(roomForm.value.seatCount)||9,status:1 }); if(r.code!==0) throw new Error(r.message); roomModal.value=false; msg.value='牌桌已新增'; await load() } catch(e){ err.value=e instanceof Error?e.message:'保存失败' }
}
async function deleteRoom(r:any){
  if(!window.confirm(`确认删除“${r.name}”？未开始或进行中的比赛引用时无法删除。`)) return
  try { const x=await http.delete<ApiResult<any>>(`/v1/rooms/${r.id}`); if(x.code!==0) throw new Error(x.message); msg.value='牌桌已删除'; await load() } catch(e){ err.value=e instanceof Error?e.message:'删除失败' }
}
function openBoothModal(b?:any){
  boothForm.value = b ? { id:b.id,boothNo:b.boothNo,name:b.name,sort:b.sort,status:b.status } : { id:null,boothNo:null,name:'',sort:0,status:1 }
  boothModal.value=true
}
async function saveBooth(){
  if(!boothForm.value.name.trim()){ err.value='请输入卡座名称'; return }
  const body={ boothNo:boothForm.value.boothNo||null, name:boothForm.value.name.trim(), sort:Number(boothForm.value.sort)||0, status:Number(boothForm.value.status) }
  try { const r = boothForm.value.id ? await http.put<ApiResult<any>>(`/v1/booths/${boothForm.value.id}`,body) : await http.post<ApiResult<any>>('/v1/booths',body); if(r.code!==0) throw new Error(r.message); boothModal.value=false; msg.value='卡座已保存'; await load() } catch(e){ err.value=e instanceof Error?e.message:'保存失败' }
}
async function deleteBooth(b:any){
  if(!window.confirm(`确认删除卡座“${b.name}”？`)) return
  try { const x=await http.delete<ApiResult<any>>(`/v1/booths/${b.id}`); if(x.code!==0) throw new Error(x.message); msg.value='卡座已删除'; await load() } catch(e){ err.value=e instanceof Error?e.message:'删除失败' }
}
async function openBoothQr(b:any){
  err.value=''; boothQr.value=b; boothQrOpen.value=true; boothQrUrl.value=''
  if(boothQrImage.value) URL.revokeObjectURL(boothQrImage.value)
  boothQrImage.value=''; boothQrBlob.value=null
  try {
    const r=await http.get<ApiResult<{url:string}>>(`/v1/admin/qrcodes/booth/link?boothId=${b.id}`)
    if(r.code!==0) throw new Error(r.message)
    boothQrUrl.value=r.data.url
    const key=`booth:${sessionStorage.getItem('somtop.storeId')||'0'}:${b.id}`
    let blob=getQrBlob(key)
    if(!blob){
      const token=sessionStorage.getItem('somtop.accessToken')||''
      const res=await fetch(`/api/v1/admin/qrcodes/booth?boothId=${b.id}`,{headers:{Authorization:`Bearer ${token}`}})
      if(!res.ok) throw new Error('二维码生成失败')
      blob=await res.blob(); setQrBlob(key,blob)
    }
    boothQrBlob.value=blob
    boothQrImage.value=URL.createObjectURL(blob)
  } catch(e){ err.value=e instanceof Error?e.message:'二维码生成失败' }
}
function closeBoothQr(){
  boothQrOpen.value=false
  if(boothQrImage.value) URL.revokeObjectURL(boothQrImage.value)
  boothQrImage.value=''
}
function downloadBoothQr(){
  if(!boothQrBlob.value) return
  const url=URL.createObjectURL(boothQrBlob.value)
  const a=document.createElement('a'); a.href=url; a.download=`booth-${boothQr.value.id}.png`; a.click(); URL.revokeObjectURL(url)
}
async function copyBoothLink(){
  try { await navigator.clipboard.writeText(boothQrUrl.value); msg.value='吧台链接已复制' } catch { err.value='复制失败，请手动复制' }
}
async function openSeats(r:any){
  selectedRoom.value=r; seatOpen.value=true; await loadSeats()
}
function revokeSeatImages(){
  for(const url of Object.values(seatImages.value)){
    if(url) URL.revokeObjectURL(url)
  }
}
async function loadSeats(){
  revokeSeatImages(); seats.value=[]; seatImages.value={}; seatBlobs.value={}
  try {
    const r=await http.get<ApiResult<any>>(`/v1/admin/qrcodes/room/${selectedRoom.value.id}/seats?env=${env.value}`)
    if(r.code!==0) throw new Error(r.message)
    seats.value=r.data.seats||[]
    const seatNos=seats.value.filter((s:any)=>s.generated).map((s:any)=>s.seatNo)
    let next=0
    const workers=Array.from({length:Math.min(4,seatNos.length)}, async()=>{
      while(next<seatNos.length){
        const seatNo=seatNos[next++]
        await loadSeatImage(seatNo)
      }
    })
    await Promise.all(workers)
  } catch(e){ err.value=e instanceof Error?e.message:'座位码加载失败' }
}
async function loadSeatImage(seatNo:number){
  try {
    const key=`seat:${sessionStorage.getItem('somtop.storeId')||'0'}:${selectedRoom.value.id}:${env.value}:${seatNo}`
    let blob=getQrBlob(key)
    if(!blob){
      const token=sessionStorage.getItem('somtop.accessToken')||''
      const res=await fetch(`/api/v1/admin/qrcodes/seat?roomId=${selectedRoom.value.id}&seatNo=${seatNo}&env=${env.value}`,{headers:{Authorization:`Bearer ${token}`}})
      if(!res.ok) return
      blob=await res.blob(); setQrBlob(key,blob)
    }
    seatBlobs.value[seatNo]=blob; seatImages.value[seatNo]=URL.createObjectURL(blob)
  } catch { /* ignore preview */ }
}
async function switchEnv(e:any){ env.value=e; await loadSeats() }
async function generateAll(){
  try { const r=await http.post<ApiResult<any>>(`/v1/admin/qrcodes/room/${selectedRoom.value.id}/generate?env=${env.value}`); if(r.code!==0) throw new Error(r.message); msg.value='本桌座位码已生成'; await loadSeats() } catch(e){ err.value=e instanceof Error?e.message:'生成失败' }
}
async function regenerate(s:any){
  try {
    const r=await http.post<ApiResult<any>>(`/v1/admin/qrcodes/seat?roomId=${selectedRoom.value.id}&seatNo=${s.seatNo}&env=${env.value}`)
    if(r.code!==0) throw new Error(r.message)
    msg.value=`${s.seatNo} 号位已重新生成`; await loadSeats()
  } catch(e){ err.value=e instanceof Error?e.message:'生成失败' }
}
function downloadSeat(s:any){
  const blob=seatBlobs.value[s.seatNo]; if(!blob) return
  const a=document.createElement('a'); a.href=URL.createObjectURL(blob); a.download=`room-${selectedRoom.value.id}-seat-${s.seatNo}.png`; a.click(); URL.revokeObjectURL(a.href)
}
async function downloadAll(){
  try { const token=sessionStorage.getItem('somtop.accessToken')||''; const res=await fetch(`/api/v1/admin/qrcodes/room/${selectedRoom.value.id}/zip?env=${env.value}`,{headers:{Authorization:`Bearer ${token}`}}); if(!res.ok) throw new Error('下载失败'); const blob=await res.blob(); const a=document.createElement('a'); a.href=URL.createObjectURL(blob); a.download=`room-${selectedRoom.value.id}-qrcodes.zip`; a.click(); URL.revokeObjectURL(a.href) } catch(e){ err.value=e instanceof Error?e.message:'下载失败' }
}
async function copyLink(s:any){
  try { await navigator.clipboard.writeText(s.qrUrl); msg.value='座位链接已复制' } catch { err.value='复制失败，请手动复制' }
}
function shortLink(s:any){ return `s=${11}&t=${selectedRoom.value.tableId||selectedRoom.value.id}&p=${s.seatNo}` }
onMounted(async()=>{ const cached=readSeatsCache(); if(cached) load(); else await load() })
onBeforeUnmount(() => {
  closeDisplay()
  revokeSeatImages()
  if(boothQrImage.value) URL.revokeObjectURL(boothQrImage.value)
})
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><div><h2>座位管理</h2><span class="st-tiny">Client 配送座位和比赛桌台的基础配置</span></div><button v-if="tab==='rooms'" class="st-btn primary sm" @click="openRoomModal">+ 新增牌桌</button><button v-else class="st-btn primary sm" @click="openBoothModal()">+ 新增卡座</button></div>
      <div class="tabs"><button :class="{on:tab==='rooms'}" @click="tab='rooms'">牌桌</button><button :class="{on:tab==='booths'}" @click="tab='booths'">卡座</button></div>
      <div v-if="tab==='rooms'" class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>牌桌 ID</th><th>牌桌名称</th><th>座位数量</th><th>创建人</th><th>创建时间</th><th>操作</th></tr></thead><tbody>
        <tr v-for="r in rooms" :key="r.id"><td>{{ r.id }}</td><td>{{ r.tableId ?? r.id }}</td><td><b>{{ r.name }}</b></td><td>{{ r.seatCount || 9 }}</td><td>{{ r.createAdminName || '—' }}</td><td>{{ fmt(r.createTime) }}</td><td><button class="st-btn link" @click="openSeats(r)">座位码</button><button class="st-btn link" @click="loadDisplay(r)">电视链接</button><button class="st-btn link danger-text" @click="deleteRoom(r)">删除</button></td></tr>
      </tbody></table><div v-if="!rooms.length" class="st-empty" style="margin:12px">暂无牌桌</div></div>
      <div v-else class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>卡座号</th><th>卡座名称</th><th>排序</th><th>状态</th><th>操作</th></tr></thead><tbody>
        <tr v-for="b in booths" :key="b.id"><td>{{ b.id }}</td><td>{{ b.boothNo }}</td><td><b>{{ b.name }}</b></td><td>{{ b.sort }}</td><td><span class="st-tag" :class="b.status===1?'green':'gray'">{{ b.status===1?'启用':'停用' }}</span></td><td><button class="st-btn link" :disabled="b.status!==1" @click="openBoothQr(b)">点单码</button><button class="st-btn link" @click="openBoothModal(b)">编辑</button><button class="st-btn link danger-text" @click="deleteBooth(b)">删除</button></td></tr>
      </tbody></table><div v-if="!booths.length" class="st-empty" style="margin:12px">暂无卡座</div></div>
    </div>

    <div v-if="displayRoom" class="st-modal-bg" @click.self="closeDisplay"><div class="st-modal">
      <div class="st-panel-head"><h2>{{ displayRoom.name }} · 电视链接</h2><button class="st-btn ghost sm" @click="closeDisplay">关闭</button></div>
      <p v-if="displayBusy" class="st-tiny">正在读取链接…</p>
      <p v-if="displayError" class="st-notice red" role="status">{{ displayError }}</p>
      <p v-if="displayNotice" class="st-notice green" role="status">{{ displayNotice }}</p>
      <template v-if="displayUrl">
        <div class="tv-pairing">
          <div class="seat-actions">
            <button class="st-btn primary sm" :disabled="pairBusy" @click="generatePairCode">
              {{ pairBusy ? '生成中…' : '生成六位配对码' }}
            </button>
            <a class="st-btn ghost sm" href="/tv-app.html" target="_blank" rel="noopener noreferrer">下载电视 APK</a>
          </div>
          <p v-if="pairCode" class="tv-pairing-code" aria-live="polite">{{ pairCode }}</p>
          <p v-if="pairCode" class="st-tiny">请在电视 App 输入。3 分钟内有效，可用一次。</p>
        </div>
        <div class="form-row"><label for="table-display-url">在电视浏览器打开并收藏</label>
          <input id="table-display-url" class="st-input" :value="displayUrl" readonly @focus="($event.target as HTMLInputElement).select()"/>
        </div>
        <div class="seat-actions">
          <a class="st-btn ghost sm" :href="displayUrl" target="_blank" rel="noopener noreferrer">打开大屏</a>
          <button class="st-btn primary sm" @click="copyDisplay">复制链接</button>
          <button class="st-btn ghost sm" @click="loadDisplay(displayRoom, true)">重置链接</button>
        </div>
      </template>
    </div></div>

    <div v-if="roomModal" class="st-modal-bg" @click.self="roomModal=false"><div class="st-modal"><div class="st-panel-head"><h2>新增牌桌</h2><button class="st-btn ghost sm" @click="roomModal=false">关闭</button></div><p class="st-tiny" style="margin-bottom:10px">人数类型决定顾客端桌位图：6 人桌底部 2 座，9 人桌底部 3 座，10 人桌底部 4 座。</p><div class="form-row"><label>牌桌名称</label><input v-model="roomForm.name" class="st-input" maxlength="40" placeholder="例如：一号桌"/></div><div class="form-grid"><div class="form-row"><label>牌桌 ID</label><input v-model.number="roomForm.tableId" type="number" class="st-input" placeholder="不填自动生成"/></div><div class="form-row"><label>人数类型</label><select v-model.number="roomForm.seatCount" class="st-select"><option :value="6">6 人桌</option><option :value="9">9 人桌</option><option :value="10">10 人桌</option></select></div></div><button class="st-btn primary" style="width:100%;margin-top:8px" @click="saveRoom">保存</button></div></div>

    <div v-if="boothModal" class="st-modal-bg" @click.self="boothModal=false"><div class="st-modal"><div class="st-panel-head"><h2>{{ boothForm.id?'编辑卡座':'新增卡座' }}</h2><button class="st-btn ghost sm" @click="boothModal=false">关闭</button></div><div class="form-grid"><div class="form-row"><label>卡座号</label><input v-model.number="boothForm.boothNo" type="number" class="st-input" placeholder="不填自动生成"/></div><div class="form-row"><label>排序</label><input v-model.number="boothForm.sort" type="number" class="st-input"/></div></div><div class="form-row"><label>卡座名称</label><input v-model="boothForm.name" class="st-input" maxlength="40"/></div><div class="st-inline"><label class="st-tiny"><input v-model.number="boothForm.status" type="checkbox" :true-value="1" :false-value="0"/> 启用</label></div><button class="st-btn primary" style="width:100%;margin-top:8px" @click="saveBooth">保存</button></div></div>

    <div v-if="boothQrOpen" class="st-modal-bg" @click.self="closeBoothQr"><div class="st-modal"><div class="st-panel-head"><h2>{{ boothQr?.name }} · 点单码</h2><button class="st-btn ghost sm" @click="closeBoothQr">关闭</button></div><p class="st-tiny">顾客扫码后绑定此位置并进入饮品酒卡点单。</p><img v-if="boothQrImage" :src="boothQrImage" alt="吧台点单二维码" class="booth-qr-image"/><p v-else class="st-tiny">正在生成二维码…</p><p class="seat-link" :title="boothQrUrl">{{ boothQrUrl }}</p><div class="seat-actions"><button class="st-btn ghost sm" :disabled="!boothQrUrl" @click="copyBoothLink">复制链接</button><button class="st-btn primary sm" :disabled="!boothQrBlob" @click="downloadBoothQr">下载二维码</button></div></div></div>

    <div v-if="seatOpen" class="seat-bg" @click.self="seatOpen=false"><div class="seat-panel">
      <div class="st-panel-head"><div><h2>{{ selectedRoom?.name }} · 座位码</h2><span class="st-tiny">生成、下载和复制座位码链接</span></div><button class="st-btn ghost sm" @click="seatOpen=false">关闭</button></div>
      <div class="env-tabs"><button v-for="e in envs" :key="e.value" :class="{on:env===e.value}" @click="switchEnv(e.value)">{{ e.label }}</button><span class="st-spacer"/><span class="st-tiny">已生成 {{ seats.filter(s=>s.generated).length }} / {{ seats.length }} 个</span><button class="st-btn ghost sm" @click="generateAll">生成本桌全部</button><button class="st-btn primary sm" @click="downloadAll">下载本桌全部</button></div>
      <div class="seat-grid"><div v-for="s in seats" :key="s.seatNo" class="seat-card"><div class="seat-head"><b>{{ s.seatNo }}号位</b><span class="st-tag" :class="s.generated?'green':'gray'">{{ s.generated?'已生成':'未生成' }}</span></div><div class="seat-name">{{ selectedRoom?.name }}</div><img v-if="seatImages[s.seatNo]" :src="seatImages[s.seatNo]" alt="座位码"/><div v-else class="seat-placeholder">未生成</div><div v-if="s.generated" class="seat-link" :title="s.qrUrl">{{ shortLink(s) }}</div><div class="seat-actions"><button class="st-btn link" @click="regenerate(s)">重新生成</button><button class="st-btn link" @click="copyLink(s)">复制链接</button><button class="st-btn link" @click="downloadSeat(s)">下载</button></div></div></div>
      <div v-if="!seats.length" class="st-empty">该牌桌暂无座位</div>
    </div></div>
  </div>
</template>

<style scoped>
.tv-pairing { padding-block: 0 12px; margin-bottom: 14px; border-bottom: 1px solid var(--st-border); }
.tv-pairing-code { color: var(--st-accent); font-size: 2rem; font-weight: 700; letter-spacing: .2em; margin: 8px 0; font-variant-numeric: tabular-nums; }

.tabs,.env-tabs{display:flex;gap:4px;border-bottom:1px solid var(--st-border);margin-bottom:12px;align-items:center}.tabs button,.env-tabs button{border:0;background:transparent;color:var(--st-muted);padding:8px 14px;border-bottom:2px solid transparent;font-size:12px}.tabs button.on,.env-tabs button.on{color:var(--st-text);border-bottom-color:var(--st-accent)}.st-spacer{flex:1}.danger-text{color:#f08a8f!important}.form-row{margin-bottom:10px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}.st-modal-bg,.seat-bg{position:fixed;inset:0;background:#000000d9;z-index:80;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(520px,100%);background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.seat-panel{width:min(1120px,100%);max-height:92vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.seat-grid{display:grid;grid-template-columns:repeat(4,1fr);gap:10px}.seat-card{border:1px solid var(--st-border);border-radius:8px;padding:9px;background:#0d0d0d;text-align:center}.seat-head{display:flex;justify-content:space-between;align-items:center;font-size:12px}.seat-name{font-size:10px;color:var(--st-muted);margin:3px 0}.seat-card img{width:150px;height:150px;background:#fff;padding:4px;border-radius:3px;margin:4px auto;display:block}.seat-placeholder{height:150px;display:grid;place-items:center;color:var(--st-muted-2);font-size:11px;border:1px dashed var(--st-border);margin:4px 0}.seat-link{font-family:var(--st-font-mono,monospace);font-size:9px;color:var(--st-gold,#c9aa6e);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.seat-actions{display:flex;justify-content:center;gap:5px;flex-wrap:wrap;margin-top:4px}.seat-actions .st-btn{font-size:10px}@media(max-width:1000px){.seat-grid{grid-template-columns:repeat(3,1fr)}}@media(max-width:700px){.seat-grid{grid-template-columns:repeat(2,1fr)}.seat-card img{width:110px;height:110px}.seat-panel{padding:12px}}
.booth-qr-image{display:block;width:240px;height:240px;background:#fff;padding:6px;margin:16px auto;max-width:100%}
</style>
