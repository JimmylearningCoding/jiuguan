<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import DateTimePicker from '@somtop/ui/src/DateTimePicker.vue'
import { cacheKey, getPageCache, setPageCache } from './pageCache'

const props = defineProps<{ initialStatus?: number }>()
const rows = ref<any[]>([])
const templates = ref<any[]>([])
const rooms = ref<any[]>([])
const items = ref<any[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 20
const filters = ref<any>({ status:props.initialStatus ?? '', battleId:'', templateId:'', roomId:'', playerSid:'', createdFrom:'', createdTo:'' })
const loading = ref(false); const err = ref(''); const msg = ref('')
const detailOpen = ref(false); const detail = ref<any>(null); const detailLoading = ref(false)
const createOpen = ref(false); const createForm = ref<any>({templateId:0,roomId:0,name:'',openTime:'',startTime:''})
const createErr = ref('')
const workOpen = ref(false); const workBattleId = ref<number|null>(null); const workLogs = ref<any[]>([]); const workEdit = ref<any>(null)
const BATTLE_RECORDS_CACHE = 'battle-records'
type BattleRecordsCache = { filters:any; page:number; rows:any[]; total:number; templates:any[]; items:any[]; rooms:any[] }
function writeRecordsCache(){ setPageCache(cacheKey(BATTLE_RECORDS_CACHE), {filters:{...filters.value},page:page.value,rows:rows.value,total:total.value,templates:templates.value,items:items.value,rooms:rooms.value} as BattleRecordsCache) }

const statusOptions = [
  {value:0,label:'未开始'}, {value:1,label:'开放落座'}, {value:2,label:'进行中'},
  {value:3,label:'已结算'}, {value:4,label:'已作废'},
]
const statusText = (s:any) => statusOptions.find(x=>x.value===Number(s))?.label || '—'
const statusTag = (s:any) => Number(s)===2?'green':Number(s)===1?'gold':Number(s)===3?'blue':Number(s)===4?'gray':'gray'
const typeText = (v:any) => {
  const s=String(v||'').toUpperCase()
  return s==='LEAGUE'?'联赛':s==='HIGH_STAKES'?'高阶赛':s==='ENTERTAINMENT'?'娱乐赛':(v||'—')
}
const fmt = (v:any) => v ? String(v).replace('T',' ').slice(0,16) : '—'
const itemName = (id:any) => items.value.find(i=>Number(i.id)===Number(id))?.name || (id ? `#${id}` : '—')
const itemType = (id:any) => items.value.find(i=>Number(i.id)===Number(id))?.itemType || ''
function drinkUnits(count:any){ return Number((Number(count||0)/1000).toFixed(3)).toString() }
function rewardText(itemId:any,count:any){
  const n=Number(count||0)
  return `${itemName(itemId)} × ${itemType(itemId)==='DRINK_CARD' ? drinkUnits(n)+' 张' : n}`
}
const seatRows = computed(() => {
  if(!detail.value) return []
  return (detail.value.tables||[]).flatMap((t:any)=>Array.from({length:t.seatCount||9},(_,i)=>({
    table:t, seatNo:i+1,
    player:(detail.value.players||[]).find((p:any)=>Number(p.tableId)===Number(t.id)&&Number(p.seatNo)===i+1)
  })))
})
const blind = computed(()=>detail.value?.config?.blind || [])
const rewards = computed(()=>{
  const cfg=detail.value?.config || {}
  const by=cfg.rewardsByRank
  if(Array.isArray(by) && by.length) return by
  const legacy=cfg.rankRewards
  if(!Array.isArray(legacy) || !legacy.length) return []
  const grouped:any[]=[]
  const index:any={}
  for(const row of legacy){
    const rank=Number(row.rank||1)
    if(!index[rank]){ index[rank]={rank,score:null,items:[]}; grouped.push(index[rank]) }
    index[rank].items.push({itemId:row.itemId,count:row.qty||1})
  }
  return grouped
})
const entry = computed(()=>detail.value?.config?.entryTicket || {})
const chip = computed(()=>detail.value?.config?.chipConfig || {})

async function load(){
  loading.value=true; err.value=''
  try {
    const p:any = { page:page.value, pageSize }
    for(const k of ['status','battleId','templateId','roomId','playerSid','createdFrom','createdTo']) if(filters.value[k]!=='') p[k]=filters.value[k]
    const r=await http.get<ApiResult<any>>('/v1/battles',{params:p})
    if(r.code!==0) throw new Error(r.message)
    rows.value=r.data.rows||[]; total.value=r.data.total||0
    writeRecordsCache()
  } catch(e){ err.value=e instanceof Error?e.message:'加载失败' } finally { loading.value=false }
}
async function refresh(){
  await load()
  try {
    const r=await http.get<ApiResult<any[]>>('/v1/rooms')
    if(r.code!==0) throw new Error(r.message)
    rooms.value=r.data||[]
  } catch(e){ err.value=e instanceof Error?e.message:'牌桌列表刷新失败' }
}
function reset(){ filters.value={status:'',battleId:'',templateId:'',roomId:'',playerSid:'',createdFrom:'',createdTo:''}; page.value=1; load() }
function prev(){ if(page.value>1){page.value--;load()} }
function next(){ if(page.value*pageSize<total.value){page.value++;load()} }
async function openDetail(r:any){
  detailOpen.value=true; detailLoading.value=true; detail.value=null
  try { const x=await http.get<ApiResult<any>>(`/v1/battles/${r.id}`); if(x.code!==0) throw new Error(x.message); detail.value=x.data }
  catch(e){ err.value=e instanceof Error?e.message:'详情加载失败' } finally { detailLoading.value=false }
}
async function openWork(r:any){
  workOpen.value=true; workBattleId.value=r.id; workLogs.value=[]; workEdit.value=null
  try { const x=await http.get<ApiResult<any>>(`/v1/battles/${r.id}/work-logs`); if(x.code!==0) throw new Error(x.message); workLogs.value=x.data||[]; if(workLogs.value[0]) workEdit.value={...workLogs.value[0], minutes:workLogs.value[0].minutes||0, status:workLogs.value[0].status??0} }
  catch(e){ err.value=e instanceof Error?e.message:'工时加载失败' }
}
async function saveWork(){
  if(!workBattleId.value || !workEdit.value) return
  try { const x=await http.put<ApiResult<any>>(`/v1/battles/${workBattleId.value}/work-logs/${workEdit.value.id}`,{minutes:Number(workEdit.value.minutes),status:Number(workEdit.value.status)}); if(x.code!==0) throw new Error(x.message); msg.value='工时已更新'; workOpen.value=false } catch(e){ err.value=e instanceof Error?e.message:'工时保存失败' }
}
function localInput(d:Date){ const p=(n:number)=>String(n).padStart(2,'0'); return `${d.getFullYear()}-${p(d.getMonth()+1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}` }
const creationTemplate = computed(() => templates.value.find(t => Number(t.id) === Number(createForm.value.templateId)))
function rebuySummary(config: any) {
  if (config?.gameCard?.rebuyQty === 0) return '未启用'
  const chips = config?.chipConfig
  const count = config?.liveEventRules?.rebuyLimit ?? config?.rebuyLimit ?? 0
  const amounts = chips?.rebuyMode === 'LEVELS'
    ? (chips.rebuyTiers || []).map((tier: any) => {
      const levels = tier.fromLevel === tier.toLevel ? tier.fromLevel : `${tier.fromLevel}–${tier.toLevel}`
      return `第 ${levels} 级 ${tier.chips} 码`
    }).join(' · ')
    : chips?.rebuyChips ? `每次 ${chips.rebuyChips} 码` : ''
  return [amounts, count ? `每人最多 ${count} 次` : '次数不限'].filter(Boolean).join(' · ')
}
function openCreate(){
  createErr.value=''
  const now=new Date(); const open=new Date(now); open.setHours(19,0,0,0); if(open.getTime()<=Date.now()) open.setDate(open.getDate()+1)
  const start=new Date(open); start.setHours(open.getHours()+1)
  createForm.value={ templateId:templates.value.find(t=>Number(t.status)===1)?.id||0, roomId:rooms.value.find(r=>r.status!==0)?.id||0, name:'', openTime:localInput(open), startTime:localInput(start) }
  createOpen.value=true
}
async function saveCreate(){
  createErr.value=''
  if(!createForm.value.name.trim()){ createErr.value='请输入比赛名称'; return }
  const toApi=(v:string)=>v? v.replace('T',' ')+(v.length===16?':00':''):v
  try { const r=await http.post<ApiResult<any>>('/v1/battles',{ templateId:Number(createForm.value.templateId), roomIds:[Number(createForm.value.roomId)], name:createForm.value.name.trim(), openTime:toApi(createForm.value.openTime), startTime:toApi(createForm.value.startTime) }); if(r.code!==0) throw new Error(r.message); createOpen.value=false; msg.value='比赛已创建'; await load() } catch(e){ createErr.value=e instanceof Error?e.message:'创建失败' }
}
function closeDetail(){ detailOpen.value=false; detail.value=null }
onMounted(async()=>{
  const cached=getPageCache<BattleRecordsCache>(cacheKey(BATTLE_RECORDS_CACHE))
  const initialStatus=props.initialStatus
  let showCached=false
  if(cached){
    const statusChanged=initialStatus !== undefined && Number(cached.filters?.status ?? '') !== Number(initialStatus)
    if(statusChanged){
      filters.value={...filters.value,...(cached.filters||{}),status:initialStatus}
      page.value=1
    } else {
      filters.value={...cached.filters}
      page.value=Number(cached.page)||1
      rows.value=cached.rows||[]
      total.value=Number(cached.total)||0
      showCached=true
    }
    templates.value=cached.templates||[]
    items.value=cached.items||[]
    rooms.value=cached.rooms||[]
  }
  if(initialStatus !== undefined) filters.value.status = initialStatus
  if(showCached) load(); else await load()
  try { const [t,c,r]=await Promise.all([http.get<ApiResult<any[]>>('/v1/battle-templates'),http.get<ApiResult<any>>('/v1/catalog'),http.get<ApiResult<any[]>>('/v1/rooms')]); if(t.code===0) templates.value=t.data||[]; if(c.code===0) items.value=c.data.items||[]; if(r.code===0) rooms.value=r.data||[]; writeRecordsCache() } catch { /* optional filters */ }
})
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><div><h2>比赛记录</h2><span class="st-tiny">建赛、报名、座位、结算与工时的统一入口</span></div><div class="st-inline"><button class="st-btn ghost sm" @click="refresh">刷新</button><button class="st-btn primary sm" @click="openCreate">+ 新增比赛</button></div></div>
      <div class="filterbar"><select v-model="filters.status" class="st-select"><option value="">全部状态</option><option v-for="s in statusOptions" :key="s.value" :value="s.value">{{ s.label }}</option></select><select v-model="filters.templateId" class="st-select"><option value="">全部模板</option><option v-for="t in templates" :key="t.id" :value="t.id">{{ t.name }}</option></select><select v-model="filters.roomId" class="st-select" aria-label="筛选牌桌"><option value="">全部牌桌</option><option v-for="room in rooms.filter(x=>Number(x.status)===1)" :key="room.id" :value="room.id">{{ room.name }}</option></select><input v-model="filters.battleId" class="st-input small" placeholder="比赛 ID"/><input v-model="filters.playerSid" class="st-input small" placeholder="玩家 SID"/><div class="date-filter"><DateTimePicker v-model="filters.createdFrom" mode="date" placeholder="创建开始"/><span>—</span><DateTimePicker v-model="filters.createdTo" mode="date" placeholder="创建结束"/></div><button class="st-btn primary sm" @click="page=1;load()">查询</button><button class="st-btn ghost sm" @click="reset">重置</button></div>
      <div class="st-table-wrap"><table class="st-table records"><thead><tr><th>比赛Id</th><th>模板名称</th><th>比赛类型</th><th>牌桌名</th><th>状态</th><th>牌桌</th><th>经手人</th><th>创建时间</th><th>报名时间</th><th>预计开局</th><th>实际开局</th><th>结算时间</th><th>实际结束</th><th>未确认</th><th>已确认</th><th>备注</th><th>操作</th></tr></thead><tbody>
        <tr v-for="r in rows" :key="r.id"><td class="st-mono">{{ r.id }}</td><td><b>{{ r.templateName || r.name }}</b></td><td>{{ typeText(r.battleType) }}</td><td>{{ r.roomName || r.tableNames || '—' }}</td><td><span class="st-tag" :class="statusTag(r.status)">{{ statusText(r.status) }}</span></td><td>{{ r.tableNames || r.roomName || '—' }}</td><td>{{ r.createdByName || '—' }}</td><td>{{ fmt(r.createdAt) }}</td><td>{{ fmt(r.openTime) }}</td><td>{{ fmt(r.expectedStartAt) }}</td><td>{{ fmt(r.startTime) }}</td><td>{{ fmt(r.settledAt) }}</td><td>{{ fmt(r.endTime) }}</td><td>{{ r.pendingCount ?? 0 }}</td><td>{{ r.confirmedCount ?? 0 }}</td><td>{{ r.remark || '—' }}</td><td><button class="st-btn link" @click="openDetail(r)">查看</button><button class="st-btn link" @click="openWork(r)">编辑工时</button></td></tr>
      </tbody></table><div v-if="!rows.length && !loading" class="st-empty" style="margin:12px">暂无比赛记录</div></div>
      <div class="st-pagination"><span>Total {{ total }}</span><span>{{ pageSize }}/page</span><button class="st-btn ghost sm" :disabled="page<=1" @click="prev">上一页</button><span>{{ page }} / {{ Math.max(1,Math.ceil(total/pageSize)) }}</span><button class="st-btn ghost sm" :disabled="page*pageSize>=total" @click="next">下一页</button></div>
    </div>

    <div v-if="createOpen" class="st-modal-bg" @click.self="createOpen=false"><div class="st-modal"><div class="st-panel-head"><h2>新增比赛</h2><button class="st-btn ghost sm" @click="createOpen=false">关闭</button></div><div class="form-row"><label>比赛名称</label><input v-model="createForm.name" class="st-input" placeholder="例如：听雨赛"/></div><div class="form-grid"><div class="form-row"><label>比赛模板</label><select v-model.number="createForm.templateId" class="st-select"><option v-for="t in templates.filter(x=>Number(x.status)===1)" :key="t.id" :value="t.id">{{ t.name }}</option></select></div><div class="form-row"><label>牌桌</label><select v-model.number="createForm.roomId" class="st-select"><option v-for="r in rooms.filter(x=>x.status!==0)" :key="r.id" :value="r.id">{{ r.name }} · {{ r.seatCount || 9 }}座</option></select></div></div><div class="form-grid"><div class="form-row"><label>开放报名</label><DateTimePicker v-model="createForm.openTime" mode="datetime" placeholder="选择开放时间"/></div><div class="form-row"><label>预计开局</label><DateTimePicker v-model="createForm.startTime" mode="datetime" placeholder="选择开局时间"/></div></div><div v-if="creationTemplate" class="form-row"><label>Rebuy 规则（模板）</label><p class="st-tiny">{{ rebuySummary(creationTemplate.config) }}</p></div><p v-if="createErr" class="st-notice red" role="alert">{{ createErr }}</p><button class="st-btn primary" style="width:100%" @click="saveCreate">创建比赛</button></div></div>

    <div v-if="detailOpen" class="detail-bg"><div class="detail">
      <div class="detail-head"><div><button class="st-btn ghost sm" @click="closeDetail">← 返回</button><h2>{{ detail?.battle?.name || '比赛详情' }}</h2><span class="st-tiny" v-if="detail">#{{ detail.battle.id }} · {{ detail.battle.templateName }} · {{ statusText(detail.battle.status) }}</span></div><button class="st-btn ghost sm" @click="detail && openDetail(detail.battle)">刷新</button></div>
      <div v-if="detailLoading" class="st-empty">加载中…</div>
      <template v-else-if="detail">
        <div class="meta-grid"><div><span>比赛类型</span><b>{{ typeText(detail.battle.battleType) }}</b></div><div><span>状态</span><b>{{ statusText(detail.battle.status) }}</b></div><div><span>牌桌</span><b>{{ detail.battle.tableNames || detail.battle.roomName || '—' }}</b></div><div><span>经手人</span><b>{{ detail.battle.createdByName || '—' }}</b></div><div><span>玩家</span><b>{{ detail.players?.length || 0 }}</b></div><div><span>创建时间</span><b>{{ fmt(detail.battle.createdAt) }}</b></div><div><span>报名时间</span><b>{{ fmt(detail.battle.openTime) }}</b></div><div><span>预计开局</span><b>{{ fmt(detail.battle.expectedStartAt) }}</b></div><div><span>实际开局</span><b>{{ fmt(detail.battle.startTime) }}</b></div><div><span>结算时间</span><b>{{ fmt(detail.battle.settledAt) }}</b></div><div><span>实际结束</span><b>{{ fmt(detail.battle.endTime) }}</b></div><div><span>备注</span><b>{{ detail.battle.remark || '—' }}</b></div></div>
        <div class="st-panel inner"><div class="st-panel-head"><h3>模板规则</h3><span class="st-tiny">创建比赛时保存的只读快照</span></div><div class="meta-grid"><div><span>模板名称</span><b>{{ detail.battle.templateName }}</b></div><div><span>模板版本</span><b>v{{ detail.battle.templateVersion || '—' }}</b></div><div><span>比赛模式</span><b>{{ detail.config?.tableMode || detail.battle.tableMode || 'single' }}</b></div><div><span>结算模式</span><b>{{ detail.config?.settlementMode || 'auto' }}</b></div><div><span>入场门票</span><b>{{ itemName(entry.displayItemId) }} × {{ entry.displayCount || 1 }}</b></div><div><span>初始筹码</span><b>{{ chip.initial || detail.config?.startingChips || '—' }}</b></div><div><span>Rebuy 档位</span><b>{{ (detail.config?.rebuyOptions||[]).length || 0 }} 档</b></div><div><span>每人 Rebuy 上限</span><b>{{ detail.config?.liveEventRules?.rebuyLimit ?? detail.config?.rebuyLimit ?? 0 }}（0 不限）</b></div><div><span>奖励名次</span><b>{{ detail.config?.rewardRanks || rewards.length || 0 }}</b></div></div></div>
        <div class="st-panel inner" v-if="blind.length"><div class="st-panel-head"><h3>盲注级别</h3></div><table class="st-table"><thead><tr><th>级别</th><th>SB</th><th>BB</th><th>Ante</th><th>时长（分钟）</th></tr></thead><tbody><tr v-for="(b,i) in blind" :key="i"><td>{{ i+1 }}</td><td>{{ b.sb }}</td><td>{{ b.bb }}</td><td>{{ b.ante }}</td><td>{{ b.dur }}</td></tr></tbody></table></div>
        <div class="st-panel inner"><div class="st-panel-head"><h3>名次奖励配置</h3></div><table class="st-table" v-if="rewards.length"><thead><tr><th>名次</th><th>积分</th><th>奖励内容</th></tr></thead><tbody><tr v-for="r in rewards" :key="r.rank"><td>第 {{ r.rank }} 名</td><td>{{ r.score ?? '—' }}</td><td><span v-for="(it,i) in (r.items||[])" :key="'item-'+i">{{ rewardText(it.itemId,it.count) }}<br/></span><span v-if="r.packageItemId">{{ rewardText(r.packageItemId,1) }}<br/></span><span v-if="Number(r.drinkCardQuantity)>0 && r.drinkCardItemId">{{ rewardText(r.drinkCardItemId,r.drinkCardQuantity) }}<br/></span><span v-if="!r.items?.length && !r.packageItemId && !(Number(r.drinkCardQuantity)>0 && r.drinkCardItemId)">{{ r.itemId?rewardText(r.itemId,r.qty||1):'—' }}</span></td></tr></tbody></table><div v-else class="st-tiny">未配置固定名次奖励</div></div>
        <div class="st-panel inner"><div class="st-panel-head"><h3>牌桌座位</h3></div><div class="seat-map"><div v-for="s in seatRows" :key="s.table.id+'-'+s.seatNo" class="seat-cell" :class="{occupied:s.player}"><div class="st-tiny">{{ s.table.tableName }} · {{ s.seatNo }}号位</div><b>{{ s.player ? s.player.name : '空闲' }}</b><span v-if="s.player" class="st-tiny">{{ s.player.sid }} · {{ s.player.rebuyCount }} Rebuy</span></div></div></div>
        <div class="st-panel inner"><div class="st-panel-head"><h3>参赛玩家</h3></div><table class="st-table"><thead><tr><th>排名</th><th>玩家 ID</th><th>玩家</th><th>得分</th><th>门票状态</th><th>座位状态</th><th>Rebuy</th></tr></thead><tbody><tr v-for="p in detail.players" :key="p.id"><td>{{ p.rankNo || '—' }}</td><td class="st-mono">{{ p.sid }}</td><td>{{ p.name }}</td><td>{{ p.score }}</td><td>{{ p.ticketStatus || '—' }}</td><td>{{ p.status===1?'已落座':p.status===0?'已报名':'其他' }}</td><td>{{ p.rebuyCount }}</td></tr></tbody></table><div v-if="!detail.players?.length" class="st-empty">No Data</div></div>
      </template>
    </div></div>

    <div v-if="workOpen" class="st-modal-bg" @click.self="workOpen=false"><div class="st-modal"><div class="st-panel-head"><h2>编辑工时</h2><button class="st-btn ghost sm" @click="workOpen=false">关闭</button></div><div v-if="workLogs.length"><div class="form-grid"><div class="form-row"><label>工时（分钟）</label><input v-model.number="workEdit.minutes" type="number" min="1" class="st-input"/></div><div class="form-row"><label>状态</label><select v-model.number="workEdit.status" class="st-select"><option :value="0">待确认</option><option :value="1">已确认</option></select></div></div><button class="st-btn primary" style="width:100%" @click="saveWork">保存</button></div><div v-else class="st-empty">当前账号暂无工时记录</div></div></div>
  </div>
</template>

<style scoped>
.filterbar{display:flex;gap:6px;align-items:center;flex-wrap:wrap;margin-bottom:10px}.small{width:110px}.date-filter{display:flex;gap:4px;align-items:center}.date-filter .dtp{width:140px}.records th,.records td{white-space:nowrap;font-size:10px;padding:7px 6px}.st-pagination{display:flex;justify-content:flex-end;gap:8px;align-items:center;margin-top:8px;font-size:11px;color:var(--st-muted)}.detail-bg{position:fixed;inset:0;background:#000;z-index:70;overflow:auto}.detail{max-width:1180px;margin:0 auto;padding:18px 20px 50px}.detail-head{display:flex;justify-content:space-between;align-items:flex-start;border-bottom:1px solid var(--st-border);padding-bottom:10px;margin-bottom:12px}.detail-head h2{font-size:20px;margin:8px 0 2px}.meta-grid{display:grid;grid-template-columns:repeat(4,1fr);gap:8px;margin-bottom:10px}.meta-grid div{background:#0d0d0d;border:1px solid var(--st-border);border-radius:5px;padding:7px}.meta-grid span{display:block;font-size:9px;color:var(--st-muted)}.meta-grid b{display:block;font-size:12px;margin-top:2px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.st-panel.inner{padding:10px;margin-bottom:10px}.seat-map{display:grid;grid-template-columns:repeat(3,1fr);gap:7px}.seat-cell{border:1px solid var(--st-border);border-radius:5px;padding:7px;background:#0b0b0b}.seat-cell.occupied{border-color:#7d6535;background:#17130d}.seat-cell b{display:block;font-size:12px;margin:2px 0}.seat-cell .st-tiny{display:block}.st-modal-bg{position:fixed;inset:0;background:#000000d9;z-index:90;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(480px,100%);background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.form-row{margin-bottom:10px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}@media(max-width:900px){.meta-grid{grid-template-columns:1fr 1fr}.seat-map{grid-template-columns:1fr 1fr}.detail{padding:12px}.filterbar .date-filter{width:100%}.filterbar .date-filter .dtp{flex:1}}@media(max-width:600px){.detail-head{gap:10px}.meta-grid{grid-template-columns:1fr}.seat-map{grid-template-columns:1fr}}
</style>
