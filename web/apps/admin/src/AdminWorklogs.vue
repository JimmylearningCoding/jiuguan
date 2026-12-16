<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import DateTimePicker from '@somtop/ui/src/DateTimePicker.vue'
import { cacheKey, getPageCache, setPageCache } from './pageCache'

const rows = ref<any[]>([]); const total = ref(0); const page = ref(1); const pageSize = 20
const admins = ref<any[]>([])
const filter = ref<any>({ battleId:'', battleType:'', status:'', gmId:'', start:'', end:'' })
const loading = ref(false); const err = ref(''); const msg = ref(''); const editErr = ref('')
const editing = ref(false); const battle = ref<any>(null); const workRows = ref<any[]>([]); const totalMinutes = ref<number|null>(null); const canEdit = ref(false); const saving = ref(false)
const WORKLOGS_CACHE='worklogs'
type WorklogsCache={filter:any;page:number;rows:any[];total:number;admins:any[]}
function readWorklogsCache(){ const c=getPageCache<WorklogsCache>(cacheKey(WORKLOGS_CACHE)); if(!c) return false; filter.value={...emptyFilter(),...(c.filter||{})}; page.value=Number(c.page)||1; rows.value=c.rows||[]; total.value=Number(c.total)||0; admins.value=c.admins||[]; return true }
function emptyFilter(){ return { battleId:'', battleType:'', status:'', gmId:'', start:'', end:'' } }
function writeWorklogsCache(){ setPageCache(cacheKey(WORKLOGS_CACHE),{filter:{...filter.value},page:page.value,rows:rows.value,total:total.value,admins:admins.value} as WorklogsCache) }
const typeLabel=(t:any)=>String(t).toUpperCase()==='LEAGUE'?'联赛':String(t).toUpperCase()==='HIGH_STAKES'?'高阶赛':String(t).toUpperCase()==='ENTERTAINMENT'?'娱乐赛':(t||'—')
const statusLabel=(s:any)=>Number(s)===1?'已完成':Number(s)===2?'已作废':'进行中'
const statusTag=(s:any)=>Number(s)===1?'green':Number(s)===2?'gray':'gold'
const duration=(m:any)=>{ const n=Number(m)||0; if(!n)return '—'; const h=Math.floor(n/60), d=n%60; return h?`${h}小时${String(d).padStart(2,'0')}分`:`${d}分` }
const fmt=(s:any)=>s?String(s).replace('T',' ').slice(0,16):'—'
async function load(){
  loading.value=true; err.value=''
  try { const params:any={page:page.value,pageSize}; for(const k of ['battleId','battleType','status','gmId','start','end']) if(filter.value[k]!=='') params[k]=filter.value[k]
    const r=await http.get<ApiResult<any>>('/v1/dealer-work-logs',{params}); if(r.code!==0) throw new Error(r.message); rows.value=r.data.rows||[]; total.value=r.data.total||0; admins.value=r.data.administrators||[]; writeWorklogsCache()
  } catch(e){ err.value=e instanceof Error?e.message:'加载失败' } finally { loading.value=false }
}
function reset(){ filter.value={battleId:'',battleType:'',status:'',gmId:'',start:'',end:''}; page.value=1; load() }
async function openEdit(r:any){
  editing.value=true; battle.value=r; workRows.value=[]; totalMinutes.value=null; canEdit.value=false; editErr.value=''
  try { const x=await http.get<ApiResult<any>>(`/v1/battles/${r.battleId}/dealer-work-hours`); if(x.code!==0) throw new Error(x.message); battle.value={...r,...x.data}; totalMinutes.value=x.data.totalDurationMinutes; canEdit.value=!!x.data.canEdit; workRows.value=(x.data.rows||[]).map((v:any)=>({...v,durationMinutes:Number(v.durationMinutes)||0})); if(!workRows.value.length) workRows.value.push({dealerId:r.startGmId||null,durationMinutes:0}); if(!canEdit.value) editErr.value='该比赛无法计算总工时，暂不能编辑'
  } catch(e){ editErr.value=e instanceof Error?e.message:'工时加载失败' }
}
function addRow(){ const used=new Set(workRows.value.map(r=>r.dealerId)); const d=(battle.value?.dealers||[]).find((x:any)=>!used.has(x.id)); workRows.value.push({dealerId:d?.id||null,durationMinutes:0}) }
function removeRow(i:number){ if(workRows.value.length>1) workRows.value.splice(i,1) }
const minuteSum=computed(()=>workRows.value.reduce((s,r)=>s+(Number(r.durationMinutes)||0),0))
async function save(){
  if(!canEdit.value) return
  if(minuteSum.value!==Number(totalMinutes.value)){ editErr.value='裁判员工时总和必须等于比赛总时长'; return }
  if(workRows.value.some(r=>!r.dealerId)){ editErr.value='请选择裁判员'; return }
  saving.value=true; editErr.value=''
  try { const r=await http.put<ApiResult<any>>(`/v1/battles/${battle.value.battleId}/dealer-work-hours`,{totalDurationMinutes:Number(totalMinutes.value),rows:workRows.value.map(x=>({dealerId:Number(x.dealerId),durationMinutes:Number(x.durationMinutes)||0}))}); if(r.code!==0) throw new Error(r.message); editing.value=false; msg.value='工时已更新'; await load() } catch(e){ editErr.value=e instanceof Error?e.message:'保存失败' } finally { saving.value=false }
}
onMounted(async()=>{ const cached=readWorklogsCache(); if(cached) load(); else await load() })
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><div><h2>工时明细</h2><span class="st-tiny">按比赛、赛制、裁判员和日期核对实际工时</span></div><button class="st-btn ghost sm" @click="load">刷新</button></div>
      <div class="filters"><input v-model="filter.battleId" class="st-input small" placeholder="比赛 ID"/><select v-model="filter.battleType" class="st-select"><option value="">全部比赛类型</option><option value="LEAGUE">联赛</option><option value="ENTERTAINMENT">娱乐赛</option><option value="HIGH_STAKES">高阶赛</option></select><select v-model="filter.status" class="st-select"><option value="">全部状态</option><option :value="0">进行中</option><option :value="1">已完成</option><option :value="2">已作废</option></select><select v-model="filter.gmId" class="st-select"><option value="">全部管理员</option><option v-for="a in admins" :key="a.id" :value="a.id">{{ a.name }}</option></select><div class="dates"><DateTimePicker v-model="filter.start" mode="date" placeholder="开始日期"/><span>至</span><DateTimePicker v-model="filter.end" mode="date" placeholder="结束日期"/></div><button class="st-btn primary sm" @click="page=1;load()">查询</button><button class="st-btn ghost sm" @click="reset">重置</button></div>
      <div class="st-table-wrap"><table class="st-table"><thead><tr><th>比赛 ID</th><th>比赛名</th><th>类型</th><th>开始时间</th><th>结束时间</th><th>裁判员</th><th>工作时长</th><th>状态</th><th>操作</th></tr></thead><tbody><tr v-for="r in rows" :key="r.id"><td class="st-mono">{{ r.battleId }}</td><td><b>{{ r.roomName }}</b></td><td>{{ typeLabel(r.battleType) }}</td><td :title="r.startTime ? String(r.startTime).replace('T',' ') : ''">{{ fmt(r.startTime) }}</td><td :title="r.endTime ? String(r.endTime).replace('T',' ') : ''">{{ fmt(r.endTime) }}</td><td>{{ r.startGmName || '—' }} <span class="st-tiny">{{ r.startGmId?`(${r.startGmId})`:'' }}</span></td><td>{{ duration(r.durationMinutes) }}</td><td><span class="st-tag" :class="statusTag(r.status)">{{ statusLabel(r.status) }}</span></td><td><button class="st-btn link" @click="openEdit(r)">编辑</button></td></tr></tbody></table><div v-if="!rows.length&&!loading" class="st-empty" style="margin:12px">暂无工时记录</div></div>
      <div class="st-pagination"><span>Total {{ total }}</span><span>{{ pageSize }}/page</span><button class="st-btn ghost sm" :disabled="page<=1" @click="page--;load()">上一页</button><span>{{ page }} / {{ Math.max(1,Math.ceil(total/pageSize)) }}</span><button class="st-btn ghost sm" :disabled="page*pageSize>=total" @click="page++;load()">下一页</button></div>
    </div>

    <div v-if="editing" class="st-modal-bg" @click.self="editing=false"><div class="st-modal"><div class="st-panel-head"><div><h2>编辑裁判员工时</h2><span class="st-tiny">{{ battle?.roomName }}</span></div><button class="st-btn ghost sm" @click="editing=false">关闭</button></div><div class="hint">每名裁判员单独填写实际工作时长（分钟），可点击增加裁判员新增一行。</div><p v-if="editErr" class="st-notice red" role="alert" style="margin:0 0 9px">{{ editErr }}</p><div class="battle-id">比赛 ID <b>{{ battle?.battleId }}</b></div><div class="work-rows"><div v-for="(r,i) in workRows" :key="i" class="work-row"><span>裁判员</span><select v-model.number="r.dealerId" class="st-select"><option v-for="d in battle?.dealers||[]" :key="d.id" :value="d.id">{{ d.name }} ({{ d.id }})</option></select><span>工作时长</span><input v-model.number="r.durationMinutes" type="number" min="0" class="st-input small" aria-label="工作时长（分钟）"/><span class="unit">分钟</span><button class="st-btn link danger-text" @click="removeRow(i)" :disabled="workRows.length<=1">删除</button></div><button class="st-btn ghost sm" @click="addRow">+ 增加裁判员</button></div><div class="sum">比赛总时长 {{ duration(totalMinutes) }} · 已分配 {{ duration(minuteSum) }}</div><div class="st-inline" style="justify-content:flex-end;margin-top:12px"><button class="st-btn ghost" @click="editing=false">取消</button><button class="st-btn primary" :disabled="!canEdit||saving" @click="save">{{ saving?'保存中…':'保存' }}</button></div></div></div>
  </div>
</template>

<style scoped>
.filters{display:flex;gap:6px;align-items:center;flex-wrap:wrap;margin-bottom:10px}.small{width:110px}.dates{display:flex;align-items:center;gap:4px}.dates .dtp{width:140px}.st-modal-bg{position:fixed;inset:0;background:#000000d9;z-index:90;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(680px,100%);max-height:90vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.hint{font-size:11px;color:#9fa7b4;background:#101821;border:1px solid #263443;border-radius:4px;padding:8px;margin-bottom:9px}.battle-id{font-size:11px;color:var(--st-muted);margin-bottom:8px}.work-rows{display:flex;flex-direction:column;gap:6px}.work-row{display:flex;gap:6px;align-items:center;font-size:10px;color:var(--st-muted)}.work-row .st-select{flex:1}.work-row .small{width:110px}.work-row .unit{white-space:nowrap;color:var(--st-muted)}.sum{font-size:11px;color:var(--st-gold,#c9aa6e);border-top:1px solid var(--st-border);margin-top:10px;padding-top:8px}.danger-text{color:#f08a8f!important}@media(max-width:800px){.dates{width:100%}.dates .dtp{flex:1}.work-row{flex-wrap:wrap}}
</style>
