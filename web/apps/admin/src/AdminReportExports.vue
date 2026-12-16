<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import DateTimePicker from '@somtop/ui/src/DateTimePicker.vue'
import { cacheKey, getPageCache, setPageCache } from './pageCache'

const products = ref<any[]>([])
const tickets = ref<any[]>([])
const reports = ref<any[]>([])
const start = ref(''); const end = ref('')
const selections = ref<Record<string, number[]>>({})
const showRules = ref<Record<string, boolean>>({})
const loading = ref<Record<string, boolean>>({})
const msg = ref(''); const err = ref('')
const REPORTS_CACHE='reports'
type ReportsCache={products:any[];tickets:any[];reports:any[]}
function readReportsCache(){ const c=getPageCache<ReportsCache>(cacheKey(REPORTS_CACHE)); if(!c) return false; products.value=c.products||[]; tickets.value=c.tickets||[]; reports.value=c.reports||[]; return true }
function writeReportsCache(){ setPageCache(cacheKey(REPORTS_CACHE),{products:products.value,tickets:tickets.value,reports:reports.value} as ReportsCache) }
const today=()=>{ const d=new Date(); const p=(x:number)=>String(x).padStart(2,'0'); return `${d.getFullYear()}-${p(d.getMonth()+1)}-${p(d.getDate())}` }
const monthStart=()=>{ const d=new Date(); const p=(x:number)=>String(x).padStart(2,'0'); return `${d.getFullYear()}-${p(d.getMonth()+1)}-01` }
const options=(r:any)=>r.filter==='product'?products.value:r.filter==='ticket'?tickets.value:[]
const selected=(key:string,id:number)=>(selections.value[key]||[]).includes(id)
function toggle(key:string,id:number){ const a=selections.value[key]||[]; selections.value[key]=a.includes(id)?a.filter(x=>x!==id):[...a,id] }
async function load(){ try { const r=await http.get<ApiResult<any>>('/v1/reports'); if(r.code!==0) throw new Error(r.message); products.value=r.data.products||[]; tickets.value=r.data.tickets||[]; reports.value=r.data.reports||[]; writeReportsCache() } catch(e){ err.value=e instanceof Error?e.message:'加载失败' } }
async function exportReport(r:any){
  loading.value[r.key]=true; err.value=''; msg.value=''
  try { const token=sessionStorage.getItem('somtop.accessToken')||''; const q=new URLSearchParams(); if(r.dated){q.set('start',start.value);q.set('end',end.value)}; for(const id of selections.value[r.key]||[]){q.append(r.filter==='product'?'productIds':'ticketIds',String(id))}
    const res=await fetch(`/api/v1/reports/${r.key}/export?${q.toString()}`,{headers:{Authorization:`Bearer ${token}`}})
    if(!res.ok){ let m='导出失败'; try{const j=await res.json();m=j.message||m}catch{}; throw new Error(m) }
    const blob=await res.blob(); if(!blob.size) throw new Error('导出文件为空'); const a=document.createElement('a'); a.href=URL.createObjectURL(blob); a.download=`${r.title}.xlsx`; a.click(); URL.revokeObjectURL(a.href); msg.value=`${r.title} 已导出`
  } catch(e){ err.value=e instanceof Error?e.message:'导出失败' } finally { loading.value[r.key]=false }
}
onMounted(async()=>{start.value=monthStart();end.value=today(); const cached=readReportsCache(); if(cached) load(); else await load()})
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><div><h2>报表导出</h2><span class="st-tiny">听花酒馆（桥南店） · 门店经营与兑付对账</span></div><button class="st-btn ghost sm" @click="load">刷新报表</button></div>
      <div class="intro">按需筛选，一键下载 Excel<br/><span>日期按北京时间计算，包含结束日全天。每份文件的第二个工作表「报表说明」列出筛选条件、统计规则和全部表头释义。</span></div>
      <div class="report-list"><div v-for="(r,i) in reports" :key="r.key" class="report-card">
        <div class="report-top"><div class="num">{{ String(i+1).padStart(2,'0') }}</div><div class="report-title"><h3>{{ r.title }}</h3><p>{{ r.description }}</p></div><span class="xlsx">.XLSX</span></div>
        <div class="report-controls"><template v-if="r.dated"><div class="f"><label>起止日期</label><div class="dates"><DateTimePicker v-model="start" mode="date" placeholder="开始日期"/><span>至</span><DateTimePicker v-model="end" mode="date" placeholder="结束日期"/></div></div></template><div v-else class="snapshot">当前快照 · 统计导出时的库存与有效待兑付数量，无需选择日期</div>
          <div class="f"><label>{{ r.filter==='product'?'奖励商品':'酒水券' }}</label><div class="options"><label v-for="o in options(r)" :key="o.id" class="check"><input type="checkbox" :checked="selected(r.key,o.id)" @change="toggle(r.key,o.id)"/><span>{{ o.name }} (#{{ o.id }})</span><em v-if="o.status===0||o.enabled===0"> · 已停用</em></label><div v-if="!options(r).length" class="st-tiny">暂无可选{{ r.filter==='product'?'奖励商品':'酒水券' }}</div></div><div class="st-tiny">可多选，不选表示全部</div></div>
        </div>
        <div class="report-actions"><button class="st-btn primary sm" :disabled="loading[r.key]" @click="exportReport(r)">{{ loading[r.key]?'导出中…':'导出 Excel' }}</button><button class="st-btn link" @click="showRules[r.key]=!showRules[r.key]">{{ showRules[r.key]?'收起规则':'查看统计规则与 '+(r.columns?.length||0)+' 个表头释义' }}</button></div>
        <div v-if="showRules[r.key]" class="rules"><p>{{ r.rule }}</p><div class="col-list"><div v-for="(c,j) in r.columns" :key="j"><b>{{ c.label }}</b><span>{{ c.description }}</span></div></div></div>
      </div></div>
    </div>
  </div>
</template>

<style scoped>
.intro{font-size:12px;color:var(--st-text-2);border-bottom:1px solid var(--st-border);padding-bottom:12px;margin-bottom:12px;line-height:1.7}.intro span{font-size:10px;color:var(--st-muted)}.report-list{display:flex;flex-direction:column;gap:10px}.report-card{border:1px solid var(--st-border);border-radius:7px;padding:14px;background:#0d0d0d}.report-top{display:flex;align-items:flex-start;gap:12px}.num{width:34px;height:34px;border:1px solid var(--st-border-2);display:grid;place-items:center;border-radius:4px;color:var(--st-muted);font-size:12px;flex:none}.report-title{flex:1}.report-title h3{font-size:15px;margin:0 0 4px}.report-title p{font-size:11px;color:var(--st-muted);margin:0}.xlsx{font-size:10px;color:var(--st-gold,#c9aa6e);border:1px solid #5a4a30;border-radius:3px;padding:3px 6px}.report-controls{display:grid;grid-template-columns:1fr 1.5fr;gap:18px;margin-top:12px}.f label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:5px}.dates{display:flex;align-items:center;gap:6px}.dates .dtp{flex:1}.snapshot{font-size:11px;color:var(--st-muted);padding-top:20px}.options{display:flex;flex-wrap:wrap;gap:5px 10px;max-height:92px;overflow:auto;border:1px solid var(--st-border);border-radius:4px;padding:7px}.check{display:flex;gap:4px;align-items:center;font-size:10px;color:#d8d0c4;white-space:nowrap}.check input{accent-color:var(--st-accent)}.check em{font-style:normal;color:var(--st-muted-2)}.report-actions{display:flex;align-items:center;gap:14px;margin-top:12px}.rules{margin-top:10px;border-top:1px solid var(--st-border);padding-top:8px;font-size:10px;color:var(--st-muted);line-height:1.6}.rules p{margin:0 0 7px}.col-list{display:grid;grid-template-columns:1fr 1fr;gap:3px 14px}.col-list div{display:flex;gap:6px}.col-list b{color:var(--st-text-2);font-weight:500;white-space:nowrap}.col-list span{color:var(--st-muted-2)}@media(max-width:800px){.report-controls{grid-template-columns:1fr}.col-list{grid-template-columns:1fr}}
</style>
