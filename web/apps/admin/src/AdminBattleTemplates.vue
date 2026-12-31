<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import { cacheKey, getPageCache, setPageCache } from './pageCache'

const props = defineProps<{ request?: any }>()
const emit = defineEmits<{ (e:'consumed'): void }>()
const templates = ref<any[]>([])
const rankMode = ref(false); const returnToRank = ref(false)
const items = ref<any[]>([])
const tab = ref<'active'|'disabled'>('active')
const editor = ref(false)
const editId = ref<number | null>(null)
const step = ref<'basic'|'admission'|'rewards'>('basic')
const saving = ref(false)
const msg = ref(''); const err = ref('')
const form = ref<any>({})
const cfg = computed(() => form.value.config || {})
const BATTLE_TEMPLATES_CACHE = 'battle-templates'
type BattleTemplatesCache = { templates:any[]; items:any[]; rankMode:boolean }
function readTemplatesCache(){ const c=getPageCache<BattleTemplatesCache>(cacheKey(BATTLE_TEMPLATES_CACHE)); if(!c) return false; templates.value=c.templates||[]; items.value=c.items||[]; rankMode.value=!!c.rankMode; return true }
function writeTemplatesCache(){ setPageCache(cacheKey(BATTLE_TEMPLATES_CACHE), {templates:templates.value,items:items.value,rankMode:rankMode.value} as BattleTemplatesCache) }

const typeOptions = [
  { value:'SNG', label:'SNG（单桌）', api:3 },
  { value:'MTT', label:'MTT（多桌）', api:1 },
  { value:'LEAGUE', label:'联赛', api:1 },
  { value:'ENTERTAINMENT', label:'娱乐赛', api:3 },
  { value:'HIGH_STAKES', label:'高阶赛', api:4 },
]
const rows = computed(() => templates.value.filter(t => Number(t.status) === (tab.value === 'active' ? 1 : 0)))
const ticketOptions = computed(() => items.value.filter(i => ['TICKET','DRINK_CARD','PRODUCT','PACKAGE'].includes(i.itemType)))
const gameCardOptions = computed(() => items.value.filter(i => i.itemType === 'GAME_CARD' || (i.itemType === 'TICKET' && String(i.name).includes('游戏卡'))))
const defaultGameCardId = computed(() => gameCardOptions.value.find(i => i.name.includes('游戏卡'))?.id || gameCardOptions.value[0]?.id || 0)
const packageOptions = computed(() => items.value.filter(i => i.itemType === 'PACKAGE'))
const drinkCardOptions = computed(() => items.value.filter(i => i.itemType === 'DRINK_CARD'))
const currentType = computed(() => typeOptions.find(t => t.value === form.value.battleType) || typeOptions[0])
const canMulti = computed(() => ['LEAGUE','MTT'].includes(form.value.battleType))
const isNewFormat = computed(() => !!cfg.value.gameCard)
const ranks = computed(() => {
  const n = Math.max(0, Math.min(50, Number(cfg.value.rewardRanks) || 0))
  return Array.from({ length:n }, (_,i)=>i+1)
})
const rewardOptions = computed(() => [
  items.value.find(i => i.itemType === 'DRINK_CARD' && i.name.trim() === '酒卡') || drinkCardOptions.value[0],
  items.value.find(i => i.id === Number(cfg.value.gameCard?.itemId) && i.itemType === 'GAME_CARD' && i.name.includes('游戏卡'))
    || items.value.find(i => i.itemType === 'GAME_CARD' && i.name.includes('游戏卡')),
].filter(Boolean))
const blindLevels = computed(() => (cfg.value.blind || []).filter((level:any)=>level.kind !== 'BREAK').map((_:any,index:number)=>index+1))

function money(v:any){ return v == null ? '—' : `¥${(Number(v)/100).toFixed(2)}` }
function typeLabel(v:any){ return typeOptions.find(t=>t.value===String(v).toUpperCase())?.label || '娱乐赛' }
function modeLabel(v:any){ return String(v).toUpperCase()==='MULTI' ? '多桌' : '单桌' }
function itemName(id:any){ return items.value.find(i=>Number(i.id)===Number(id))?.name || (id ? `#${id}` : '未选择') }
function itemOptions(){ return ticketOptions.value }
function rewardItemOptions(itemId:any){
  const current=items.value.find(i=>Number(i.id)===Number(itemId))
  return current && !rewardOptions.value.some(i=>Number(i.id)===Number(itemId)) ? [...rewardOptions.value,current] : rewardOptions.value
}
function rewardType(item:any){ return item.itemType==='DRINK_CARD'?'酒卡':'游戏卡' }
function isDrinkReward(itemId:any){ return items.value.find(i=>Number(i.id)===Number(itemId))?.itemType==='DRINK_CARD' }
function rewardQuantity(item:any){ return isDrinkReward(item.itemId) ? Number(item.count||0)/1000 : Number(item.count||0) }
function setRewardQuantity(item:any,value:string){ const quantity=Number(value); item.count=isDrinkReward(item.itemId) ? Math.round(quantity*1000) : quantity }
function changeRewardItem(item:any){ item.count=isDrinkReward(item.itemId) ? 1000 : 1 }

const prizeGifts = ref<any[]>([])
async function load(){
  err.value=''
  try {
    const [t,c] = await Promise.all([
      http.get<ApiResult<any[]>>('/v1/battle-templates'),
      http.get<ApiResult<any>>('/v1/catalog'),
    ])
    if (t.code!==0) throw new Error(t.message)
    templates.value = t.data || []
    if (c.code===0) items.value = c.data.items || []
    try { const rs = await http.get<ApiResult<any>>('/v1/rank/system'); rankMode.value = rs.code===0 && rs.data?.store?.currentMode==='RANK' } catch { rankMode.value=false }
    try {
      const g = await http.get<ApiResult<any[]>>('/v1/gifts')
      prizeGifts.value = (g.data || []).filter(x => x.status===1 && x.choice)
    } catch { prizeGifts.value = [] }
    writeTemplatesCache()
  } catch(e){ err.value=e instanceof Error?e.message:'加载失败' }
}
function blankConfig(){
  const first = ticketOptions.value[0]?.id || 0
  return {
    battleType:1,tableMode:'single',enabled:true,settlementMode:'auto',rewardRanks:0,
    modularEnabled:true,
    entryTicket:{displayItemId:first,displayCount:1,deductOrder:first?[{itemId:first,count:1}]:[]},
    gameCard:{itemId:defaultGameCardId.value,entryQty:1,rebuyQty:0,addOnQty:0},
    liveEventRules:{allowLateSeat:false,rebuyLimit:0,addOnLimit:0,rebuyCutoffMinutes:0,addOnCutoffMinutes:0,rebuyCutoffLevel:0,addOnCutoffLevel:0,rebuyCutoffReminderEnabled:false},
    rebuyOptions:[],rewardsByRank:[],
    chipConfig:{name:'标准筹码',initial:20000,rebuyChips:20000,addOnChips:20000,rebuyTiers:[],rebuyTip:''},
    blind:[],
    ticketItemId:first,ticketQty:1,rebuyItemId:null,rebuyQty:1,rebuyLimit:3,rebuyIntervalMinutes:0,allowDebt:false,startingChips:20000,rankRewards:[],
  }
}
function normalize(t:any){
  const c = JSON.parse(JSON.stringify(t.config || {}))
  const type = String(t.battleType || 'ENTERTAINMENT').toUpperCase()
  const first = ticketOptions.value[0]?.id || 0
  c.entryTicket = c.entryTicket || { displayItemId:c.ticketItemId || first, displayCount:c.ticketQty || 1, deductOrder:c.ticketItemId ? [{itemId:c.ticketItemId,count:c.ticketQty || 1}] : [] }
  c.entryTicket.deductOrder = c.entryTicket.deductOrder || []
  c.gameCard = c.gameCard || {itemId:defaultGameCardId.value,entryQty:c.ticketQty || 1,rebuyQty:c.rebuyQty || 0,addOnQty:0}
  c.liveEventRules = { allowLateSeat:false, rebuyLimit:c.rebuyLimit || 0, addOnLimit:0, rebuyCutoffMinutes:0, addOnCutoffMinutes:0, ...(c.liveEventRules || {}) }
  c.rebuyOptions = c.rebuyOptions || []
  c.rewardsByRank = (c.rewardsByRank || []).map((r:any)=>({...r,score:Number(r.score||0),items:r.items||[]}))
  if (!c.rewardsByRank.length && Array.isArray(c.rankRewards)) {
    const by:any = {}
    for (const r of c.rankRewards) { const k=Number(r.rank)||1; by[k]=by[k]||{rank:k,score:0,packageAmount:0,packageItemId:null,drinkCardQuantity:0,items:[]}; by[k].items.push({itemId:r.itemId,count:r.qty||1,expireDays:r.expireDays||0}) }
    c.rewardsByRank=Object.values(by)
  }
  for(const reward of c.rewardsByRank){
    if(Number(reward.drinkCardQuantity)>0 && !reward.drinkCardItemId){
      reward.drinkCardItemId=items.value.find(i=>i.itemType==='DRINK_CARD')?.id||null
    }
  }
  c.liveEventRules = {rebuyCutoffLevel:0,addOnCutoffLevel:0,rebuyCutoffReminderEnabled:false,...(c.liveEventRules||{})}
  c.blind = Array.isArray(c.blind) ? c.blind : []
  if (!c.rewardRanks && Array.isArray(c.rankRewards) && c.rankRewards.length) c.rewardRanks=Math.max(...c.rankRewards.map((r:any)=>Number(r.rank)||1))
  c.chipConfig = c.chipConfig || { name:'标准筹码', initial:c.startingChips || 20000, rebuyTiers:[], rebuyTip:'' }
  c.chipConfig.rebuyTiers = Array.isArray(c.chipConfig.rebuyTiers) ? c.chipConfig.rebuyTiers : []
  c.chipConfig.rebuyChips ??= c.chipConfig.initial
  c.chipConfig.addOnChips ??= c.chipConfig.initial
  c.rewardRanks = Number(c.rewardRanks || 0)
  return { ...c, enabled: Number(t.status)===1 }
}
function openNew(){
  err.value=''
  editId.value=null; step.value='basic'
  form.value = { name:'', battleType:'SNG', tableMode:'SINGLE', status:1, modelId:null, code:'', config:blankConfig() }
  editor.value=true
}
function openEdit(t:any, startStep:'basic'|'admission'|'rewards'='basic'){
  err.value=''
  editId.value=t.id; step.value=startStep
  form.value = { name:t.name, battleType:String(t.battleType||'LEAGUE').toUpperCase(), tableMode:String(t.tableMode||'SINGLE').toUpperCase(), status:Number(t.status)||0, modelId:t.modelId, code:t.code, config:normalize(t) }
  editor.value=true
}
function setType(v:string){
  form.value.battleType=v
  if (!['LEAGUE','MTT'].includes(v)) form.value.tableMode='SINGLE'
  if (cfg.value) cfg.value.battleType = typeOptions.find(x=>x.value===v)?.api || 3
}
function addDeduct(){ const id=ticketOptions.value[0]?.id||0; cfg.value.entryTicket.deductOrder.push({itemId:id,count:1}) }
function removeDeduct(i:number){ if(cfg.value.entryTicket.deductOrder.length>1) cfg.value.entryTicket.deductOrder.splice(i,1) }
function addRebuy(){ cfg.value.rebuyOptions.push({itemId:ticketOptions.value[0]?.id||0,count:1,label:''}) }
function removeRebuy(i:number){ cfg.value.rebuyOptions.splice(i,1) }
function addRank(){
  const used=new Set((cfg.value.rewardsByRank||[]).map((r:any)=>Number(r.rank)))
  let rank=1
  while(used.has(rank)) rank++
  cfg.value.rewardsByRank.push({rank,score:0,items:[]})
}
function addRankItem(r:any){ r.items=r.items||[]; const id=rewardOptions.value[0]?.id||0; r.items.push({itemId:id,count:isDrinkReward(id)?1000:1,expireDays:0}) }
function removeRank(i:number){ cfg.value.rewardsByRank.splice(i,1) }
function removeRankItem(r:any,i:number){ r.items.splice(i,1) }
function addBlind(kind:'BLIND'|'BREAK'){
  const previous=[...(cfg.value.blind||[])].reverse().find((x:any)=>x.kind!=='BREAK')
  cfg.value.blind.push(kind==='BREAK' ? {kind,dur:10,sb:0,bb:0,ante:0} : {kind,dur:20,sb:previous?.sb?Number(previous.sb)*2:100,bb:previous?.bb?Number(previous.bb)*2:200,ante:previous?.ante?Number(previous.ante)*2:0})
}
const tieredRebuy = computed(() => cfg.value.chipConfig?.rebuyMode === 'LEVELS')
const rebuyTiers = computed<{ fromLevel: number; toLevel: number; chips: number }[]>(() => cfg.value.chipConfig?.rebuyTiers || [])
const tierCutoff = computed(() => rebuyTiers.value[rebuyTiers.value.length - 1]?.toLevel || 0)
function addRebuyTier() {
  const next = tierCutoff.value + 1
  if (next > blindLevels.value.length) return
  rebuyTiers.value.push({ fromLevel: next, toLevel: next, chips: Number(cfg.value.chipConfig.rebuyChips) || 20000 })
}
function changeRebuyMode(event: Event) {
  cfg.value.chipConfig.rebuyMode = (event.target as HTMLSelectElement).value
  if (tieredRebuy.value && !rebuyTiers.value.length) addRebuyTier()
}
function validateRebuyTiers() {
  if (!tieredRebuy.value) return ''
  if (!rebuyTiers.value.length) return '请先配置盲注级别并添加至少一档 Rebuy'
  let end = 0
  for (const [index, row] of rebuyTiers.value.entries()) {
    if (!blindLevels.value.includes(row.fromLevel) || !blindLevels.value.includes(row.toLevel) ||
      row.toLevel < row.fromLevel || !Number.isSafeInteger(row.chips) || row.chips <= 0) {
      return `Rebuy 第 ${index + 1} 档须选择有效级别和正整数筹码`
    }
    if (end && row.fromLevel !== end + 1) return `Rebuy 第 ${index} 档和第 ${index + 1} 档必须连续且不能重叠`
    end = row.toLevel
  }
  return ''
}
async function save(){
  if(!form.value.name.trim()){ err.value='请填写模板名称'; return }
  if (isNewFormat.value && (!gameCardOptions.value.some(i => i.id === Number(cfg.value.gameCard?.itemId))
    || !Number.isInteger(Number(cfg.value.gameCard?.entryQty)) || Number(cfg.value.gameCard?.entryQty) < 1
    || !Number.isInteger(Number(cfg.value.gameCard?.rebuyQty)) || Number(cfg.value.gameCard?.rebuyQty) < 0
    || !Number.isInteger(Number(cfg.value.gameCard?.addOnQty)) || Number(cfg.value.gameCard?.addOnQty) < 0
    || !(tieredRebuy.value ? ['initial','addOnChips'] : ['initial','rebuyChips','addOnChips']).every(k => Number.isInteger(Number(cfg.value.chipConfig?.[k])) && Number(cfg.value.chipConfig[k]) > 0)
    || !['rebuyLimit','addOnLimit','rebuyCutoffMinutes','addOnCutoffMinutes'].every(k => Number.isInteger(Number(cfg.value.liveEventRules?.[k])) && Number(cfg.value.liveEventRules[k]) >= 0))) {
    err.value='请完整配置游戏卡、筹码和现场事件规则'; return
  }
  const c = cfg.value
  const rewardRows = c.rewardsByRank || []
  const rewardRanks = rewardRows.map((r:any)=>Number(r.rank))
  if(rewardRanks.some((rank:number)=>!Number.isInteger(rank) || rank<1) || new Set(rewardRanks).size!==rewardRanks.length){
    step.value='rewards'; err.value='奖励名次须为不重复的正整数'; return
  }
  if(rewardRows.some((r:any)=>!Number.isInteger(Number(r.score)) || Number(r.score)<0 || (r.items||[]).some((item:any)=>!item.itemId || !Number.isInteger(Number(item.count)) || Number(item.count)<1))){
    step.value='rewards'; err.value='请填写有效的积分和奖品数量'; return
  }
  if((c.blind||[]).some((level:any)=>!Number.isInteger(Number(level.dur)) || Number(level.dur)<1 || Number(level.dur)>240 || (level.kind!=='BREAK' && (!Number.isInteger(Number(level.sb)) || Number(level.sb)<1 || !Number.isInteger(Number(level.bb)) || Number(level.bb)<Number(level.sb) || !Number.isInteger(Number(level.ante)) || Number(level.ante)<0)))){
    step.value='admission'; err.value='盲注级别须填写有效的小盲、大盲、Ante 和时长'; return
  }
  const tierError = validateRebuyTiers()
  if (tierError) { step.value='admission'; err.value=tierError; return }
  for(const field of tieredRebuy.value ? ['addOnCutoffLevel'] : ['rebuyCutoffLevel','addOnCutoffLevel']){
    const level=Number(c.liveEventRules?.[field])
    if(!Number.isInteger(level) || level<0 || level>blindLevels.value.length){
      step.value='admission'; err.value='截止级别须选择已配置的盲注级别'; return
    }
  }
  if(!(tieredRebuy.value ? tierCutoff.value : c.liveEventRules.rebuyCutoffLevel)) c.liveEventRules.rebuyCutoffReminderEnabled=false
  if (!c.gameCard?.rebuyQty) c.liveEventRules.allowLateSeat = false
  c.rewardRanks = rewardRanks.length ? Math.max(...rewardRanks) : 0
  c.battleType = typeOptions.find(x=>x.value===form.value.battleType)?.api || 3
  c.tableMode = form.value.tableMode === 'MULTI' ? 'multi' : 'single'
  c.enabled = form.value.status === 1
  c.ticketItemId = c.entryTicket?.displayItemId || c.entryTicket?.deductOrder?.[0]?.itemId || null
  c.ticketQty = c.entryTicket?.displayCount || 1
  c.rebuyItemId = c.rebuyOptions?.[0]?.itemId || null
  c.rebuyQty = c.rebuyOptions?.[0]?.count || 1
  c.startingChips = c.chipConfig?.initial || 20000
  c.rankRewards = (c.rewardsByRank||[]).flatMap((r:any) => {
    const rewards = (r.items||[]).map((it:any)=>({rank:r.rank,itemId:it.itemId,qty:it.count,expireDays:it.expireDays||0}))
    if (r.packageItemId) rewards.push({rank:r.rank,itemId:r.packageItemId,qty:1,expireDays:0})
    if (Number(r.drinkCardQuantity)>0 && r.drinkCardItemId) rewards.push({rank:r.rank,itemId:r.drinkCardItemId,qty:Number(r.drinkCardQuantity),expireDays:0})
    return rewards
  })
  const body:any = { name:form.value.name.trim(), code:form.value.code||null, modelId:form.value.modelId||null,
    battleType:form.value.battleType, tableMode:form.value.tableMode, status:form.value.status, config:c }
  saving.value=true; err.value=''
  try {
    const r = editId.value ? await http.patch<ApiResult<any>>(`/v1/battle-templates/${editId.value}`, body) : await http.post<ApiResult<any>>('/v1/battle-templates', body)
    if(r.code!==0) throw new Error(r.message)
    editor.value=false; msg.value='模板已保存'; await load()
  } catch(e){ err.value=e instanceof Error?e.message:'保存失败' } finally { saving.value=false }
}
async function toggle(t:any){
  const enabled = Number(t.status)!==1
  try { const r=await http.patch<ApiResult<any>>(`/v1/battle-templates/${t.id}/status`,{enabled}); if(r.code!==0) throw new Error(r.message); msg.value=enabled?'模板已启用':'模板已停用'; await load() } catch(e){ err.value=e instanceof Error?e.message:'状态修改失败' }
}
async function initDefaults(){
  try { const r=await http.post<ApiResult<any>>('/v1/battle-templates/initialize-defaults'); if(r.code!==0) throw new Error(r.message); msg.value='默认模板已补齐'; await load() } catch(e){ err.value=e instanceof Error?e.message:'初始化失败' }
}
function openRequest(){
  if(!props.request?.id) return
  const t=templates.value.find((x:any)=>Number(x.id)===Number(props.request.id))
  if(t){ returnToRank.value=props.request.from==='rank'; openEdit(t,props.request.tab==='rewards'?'rewards':'basic'); emit('consumed') }
}
function back(){ if(returnToRank.value){ window.dispatchEvent(new CustomEvent('somtop:open-rank-system')) } else { editor.value=false } }
function goRankSystem(){ window.dispatchEvent(new CustomEvent('somtop:open-rank-system')) }
watch(()=>props.request,()=>{ if(editor.value) return; openRequest() },{deep:true})
onMounted(async()=>{ const cached=readTemplatesCache(); if(cached){ openRequest(); load() } else { await load(); openRequest() } })
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><div><h2>比赛配置</h2><span class="st-tiny">管理建赛、Rebuy 和结算共同读取的比赛模板</span></div><div class="st-inline"><button class="st-btn ghost sm" @click="load">刷新</button><button class="st-btn ghost sm" @click="initDefaults">补齐默认模板</button><button class="st-btn primary sm" @click="openNew">+ 新建模板</button></div></div>
      <div class="tabs"><button :class="{on:tab==='active'}" @click="tab='active'">启用中 <b>{{ templates.filter(t=>Number(t.status)===1).length }}</b></button><button :class="{on:tab==='disabled'}" @click="tab='disabled'">已停用 <b>{{ templates.filter(t=>Number(t.status)!==1).length }}</b></button></div>
      <div class="st-table-wrap"><table class="st-table"><thead><tr><th>模板名称</th><th>模板编号</th><th>赛制分类</th><th>桌台模式</th><th>版本</th><th>操作</th></tr></thead><tbody>
        <tr v-for="t in rows" :key="t.id"><td><b>{{ t.name }}</b><div class="st-tiny">ID {{ t.id }}</div></td><td class="st-mono">{{ t.modelId || '—' }}</td><td>{{ typeLabel(t.battleType) }}</td><td>{{ modeLabel(t.tableMode) }}</td><td>v{{ t.version || t.templateVersion }}</td><td><button class="st-btn link" @click="openEdit(t)">编辑</button><button class="st-btn link danger-text" @click="toggle(t)">{{ Number(t.status)===1?'停用':'启用' }}</button></td></tr>
      </tbody></table><div v-if="!rows.length" class="st-empty" style="margin:12px">{{ tab==='active'?'暂无启用中的模板':'暂无已停用的模板' }}</div></div>
    </div>

    <div v-if="editor" class="editor-bg"><div class="editor">
      <div class="editor-head"><div><button class="st-btn ghost sm" @click="back">← 返回</button><h2>{{ editId?'编辑比赛模板':'新建比赛模板' }}</h2><span class="st-tiny">{{ editId?form.name:'创建新的建赛、Rebuy 和结算模板' }}</span></div><button class="st-btn primary" :disabled="saving" @click="save">{{ saving?'保存中…':'保存模板' }}</button></div>
      <p v-if="err" class="st-notice red" role="alert">{{ err }}</p>
      <div class="editor-tabs"><button :class="{on:step==='basic'}" @click="step='basic'">基本信息</button><button :class="{on:step==='admission'}" @click="step='admission'">入场与复活</button><button :class="{on:step==='rewards'}" @click="step='rewards'">名次奖励</button></div>
      <div v-if="step==='basic'" class="editor-body">
        <div class="form-grid"><div class="form-row"><label>模板状态</label><div class="st-inline"><button class="switch" :class="{on:form.status===1}" @click="form.status=form.status===1?0:1"><i></i></button><span class="st-tiny">{{ form.status===1?'已启用':'已关闭' }}</span></div></div><div class="form-row"><label>模板编号</label><input class="st-input readonly" :value="form.modelId || '保存后自动生成'" readonly /></div></div>
        <div class="form-row"><label>模板名称</label><input v-model="form.name" class="st-input" maxlength="80" placeholder="例如：听雨赛" /></div>
        <div class="form-grid"><div class="form-row"><label>赛制分类</label><select class="st-select" :value="form.battleType" @change="setType(($event.target as HTMLSelectElement).value)"><option v-for="t in typeOptions" :key="t.value" :value="t.value">{{ t.label }}</option></select></div><div class="form-row"><label>桌台模式</label><select v-model="form.tableMode" class="st-select" :disabled="!canMulti"><option value="SINGLE">单桌</option><option value="MULTI" :disabled="!canMulti">多桌</option></select></div></div>
        <div class="form-row"><label>结算方式</label><select v-model="cfg.settlementMode" class="st-select"><option value="auto">自动发奖</option><option value="rank">人工按名次</option></select></div>
        <div class="hint">非联赛赛制固定单桌；可在「名次奖励」中逐个添加获奖名次。</div>
      </div>
      <div v-if="step==='admission'" class="editor-body">
        <template v-if="isNewFormat"><div class="section-title">游戏卡消耗（商家配置）</div>
          <div class="form-row"><label>游戏卡道具</label><select v-model.number="cfg.gameCard.itemId" class="st-select"><option v-for="i in gameCardOptions" :key="i.id" :value="i.id">{{ i.name }}（#{{ i.id }}）</option></select></div>
          <div class="form-grid"><div class="form-row"><label>报名（张）</label><input v-model.number="cfg.gameCard.entryQty" type="number" min="1" step="1" class="st-input" /></div><div class="form-row"><label>每次 Rebuy（张，0 为关闭）</label><input v-model.number="cfg.gameCard.rebuyQty" type="number" min="0" step="1" class="st-input" /></div><div class="form-row"><label>每次 Add-on（张，0 为关闭）</label><input v-model.number="cfg.gameCard.addOnQty" type="number" min="0" step="1" class="st-input" /></div></div>
          <div class="form-grid">
            <div class="form-row"><label for="rebuy-mode">Rebuy 发码方式</label><select id="rebuy-mode" class="st-select" :value="cfg.chipConfig.rebuyMode || 'FIXED'" @change="changeRebuyMode"><option value="FIXED">固定发码</option><option value="LEVELS">按盲注级别分段</option></select></div>
            <div v-if="!tieredRebuy" class="form-row"><label for="fixed-rebuy-chips">Rebuy 筹码</label><input id="fixed-rebuy-chips" v-model.number="cfg.chipConfig.rebuyChips" type="number" min="1" step="1" class="st-input" /></div>
            <div class="form-row"><label for="addon-chips">Add-on 筹码</label><input id="addon-chips" v-model.number="cfg.chipConfig.addOnChips" type="number" min="1" step="1" class="st-input" /></div>
          </div>
          <div v-if="tieredRebuy">
            <div v-for="(tier, i) in rebuyTiers" :key="i" class="blind-row">
              <label>起始级别<select v-model.number="tier.fromLevel" class="st-select"><option v-for="level in blindLevels" :key="level" :value="level">第 {{ level }} 级</option></select></label>
              <label>结束级别<select v-model.number="tier.toLevel" class="st-select"><option v-for="level in blindLevels" :key="level" :value="level">第 {{ level }} 级</option></select></label>
              <label>每次发码<input v-model.number="tier.chips" type="number" min="1" step="1" class="st-input" /></label>
              <button type="button" class="st-btn link danger-text" @click="rebuyTiers.splice(i, 1)">删除</button>
            </div>
            <button type="button" class="st-btn ghost sm" :disabled="tierCutoff >= blindLevels.length" @click="addRebuyTier">＋添加区间</button>
            <p v-if="!blindLevels.length" class="st-tiny">先在下方添加盲注级别。</p>
            <p v-else class="st-tiny">起止级别均包含在该档内，相邻档必须连续，休息不占级别。</p>
          </div>
          <div class="section-title">现场事件次数与截止（按本场快照执行）</div>
          <div class="form-row">
            <label><input v-model="cfg.liveEventRules.allowLateSeat" type="checkbox" :disabled="!cfg.gameCard.rebuyQty" /> 允许中途补位</label>
            <small class="st-tiny">开启 Rebuy 后可用。仅限新玩家补入荷官确认掉落的空座，按当时 Rebuy 扣卡和发码，不占用个人 Rebuy 次数。拼桌中或仅剩一人时暂停补位。</small>
          </div>
          <div class="form-grid"><div class="form-row"><label>每人 Rebuy 次数（0 不限）</label><input v-model.number="cfg.liveEventRules.rebuyLimit" type="number" min="0" step="1" class="st-input" /></div><div class="form-row"><label>每人 Add-on 次数（0 不限）</label><input v-model.number="cfg.liveEventRules.addOnLimit" type="number" min="0" step="1" class="st-input" /></div></div>
          <div class="hint">卡数、发码、次数和截止均在建赛时冻结。游戏卡张数为 0 表示关闭对应事件；Rebuy 须先记录筹码归零，Add-on 不改变在场人数。两者均不单独收 POS 现金。</div>
        </template>
        <template v-else>
        <div class="section-title">入场券</div>
        <div class="form-grid"><div class="form-row"><label>创建页展示</label><select v-model.number="cfg.entryTicket.displayItemId" class="st-select"><option v-for="i in itemOptions()" :key="i.id" :value="i.id">{{ i.name }}（#{{ i.id }}）</option></select></div><div class="form-row"><label>展示数量</label><input v-model.number="cfg.entryTicket.displayCount" type="number" min="1" class="st-input" /></div></div>
        <div class="form-row"><label>扣减顺序</label><div v-for="(d,i) in cfg.entryTicket.deductOrder" :key="i" class="row-line"><span class="idx">{{ i+1 }}</span><select v-model.number="d.itemId" class="st-select"><option v-for="x in itemOptions()" :key="x.id" :value="x.id">{{ x.name }}</option></select><input v-model.number="d.count" type="number" min="1" class="st-input tiny" /><button class="st-btn link danger-text" @click="removeDeduct(i)">删除</button></div><button class="st-btn ghost sm" @click="addDeduct">+ 增加入场票项</button></div>
        <div class="section-title">Rebuy 规则</div>
        <div class="form-grid"><div class="form-row"><label>Rebuy 次数上限</label><input v-model.number="cfg.rebuyLimit" type="number" min="0" class="st-input" /></div><div class="form-row"><label>允许欠费</label><label class="st-tiny"><input v-model="cfg.allowDebt" type="checkbox"/> 支持欠费报名/Rebuy</label></div></div>
        <div v-for="(r,i) in cfg.rebuyOptions" :key="i" class="row-line"><input v-model="r.label" class="st-input" placeholder="裁判端显示名称"/><select v-model.number="r.itemId" class="st-select"><option v-for="x in itemOptions()" :key="x.id" :value="x.id">{{ x.name }}</option></select><input v-model.number="r.count" type="number" min="1" class="st-input tiny"/><button class="st-btn link danger-text" @click="removeRebuy(i)">删除</button></div>
        <button class="st-btn ghost sm" @click="addRebuy">+ 增加 Rebuy 选项</button>
        </template>
        <div class="form-grid" style="margin-top:10px"><div class="form-row"><label>筹码名称</label><input v-model="cfg.chipConfig.name" class="st-input"/></div><div class="form-row"><label>起始筹码</label><input v-model.number="cfg.chipConfig.initial" type="number" class="st-input"/></div></div>
        <div class="section-title">公共盲注时钟</div>
        <div v-for="(level,i) in cfg.blind" :key="i" class="blind-row">
          <span class="blind-index">{{ level.kind==='BREAK' ? '休息' : '第 '+(cfg.blind.slice(0,i+1).filter((row:any)=>row.kind!=='BREAK').length)+' 级' }}</span>
          <select v-model="level.kind" class="st-select" aria-label="级别类型"><option value="BLIND">盲注</option><option value="BREAK">休息</option></select>
          <label v-if="level.kind!=='BREAK'">小盲（SB）<input v-model.number="level.sb" type="number" min="1" class="st-input" /></label>
          <label v-if="level.kind!=='BREAK'">大盲（BB）<input v-model.number="level.bb" type="number" min="1" class="st-input" /></label>
          <label v-if="level.kind!=='BREAK'">Ante<input v-model.number="level.ante" type="number" min="0" class="st-input" /></label>
          <label>时间（分钟）<input v-model.number="level.dur" type="number" min="1" max="240" class="st-input" /></label>
          <button type="button" class="st-btn link danger-text" @click="cfg.blind.splice(i,1)">删除</button>
        </div>
        <div class="st-inline"><button type="button" class="st-btn ghost sm" @click="addBlind('BLIND')">＋盲注级别</button><button type="button" class="st-btn ghost sm" @click="addBlind('BREAK')">＋休息</button></div>
        <div class="section-title">Rebuy / Add-on 截止</div>
        <div class="form-grid">
          <div v-if="!tieredRebuy" class="form-row"><label>Rebuy 截止</label><select v-model.number="cfg.liveEventRules.rebuyCutoffLevel" class="st-select"><option :value="0">不限级别</option><option v-for="level in blindLevels" :key="level" :value="level">第 {{ level }} 级结束后</option></select></div>
          <div v-else class="form-row"><label>Rebuy 截止</label><p class="st-tiny">{{ tierCutoff ? `第 ${tierCutoff} 级结束后` : '请配置 Rebuy 区间' }}</p></div>
          <div class="form-row"><label>Add-on 截止</label><select v-model.number="cfg.liveEventRules.addOnCutoffLevel" class="st-select"><option :value="0">不限级别</option><option v-for="level in blindLevels" :key="level" :value="level">第 {{ level }} 级结束后</option></select></div>
        </div>
        <label class="reminder-option"><input v-model="cfg.liveEventRules.rebuyCutoffReminderEnabled" type="checkbox" :disabled="!(tieredRebuy ? tierCutoff : cfg.liveEventRules.rebuyCutoffLevel)" /> 在 Rebuy 截止级别的最后 1 分钟提醒</label>
        <p class="st-tiny">例如选择第 9 级：第 9 级剩余 1 分钟时提示「Rebuy 即将截止」，该级结束后停止 Rebuy。休息不计入级别。提醒规则会保存到模板，待公共时钟接入后生效。</p>
      </div>
      <div v-if="step==='rewards'" class="editor-body">
        <div v-if="rankMode" class="rank-banner"><div>当前为段位模式。段位积分规则仍在段位系统配置；本页名次奖励先保存到比赛模板。</div><button class="st-btn ghost sm" @click="goRankSystem">前往段位积分配置 →</button></div>
        <div class="reward-intro">按需添加获奖名次。每个名次可设置积分、酒卡、游戏卡和自选礼包；没有奖励的名次无需添加。结算按创建比赛时保存的模板只读快照执行；修改模板只影响之后新建的比赛，不会回溯改变已经创建/已结算比赛的名次奖励。</div>
        <div v-for="(reward,index) in cfg.rewardsByRank" :key="index" class="rank-card">
          <div class="rank-head"><label>获奖名次 <input v-model.number="reward.rank" type="number" min="1" step="1" class="st-input rank-number" /></label><button type="button" class="st-btn link danger-text" @click="removeRank(index)">删除名次</button></div>
          <div class="form-row"><label>积分</label><input v-model.number="reward.score" type="number" min="0" step="1" class="st-input score-input" /></div>
          <div class="other-head"><b>奖品</b><button type="button" class="st-btn ghost sm" :disabled="!rewardOptions.length" @click="addRankItem(reward)">＋添加酒卡 / 游戏卡</button></div>
          <div v-for="(item,itemIndex) in reward.items" :key="itemIndex" class="reward-item-row">
            <div class="form-row"><label>奖品</label><select v-model.number="item.itemId" class="st-select" @change="changeRewardItem(item)"><option v-for="option in rewardItemOptions(item.itemId)" :key="option.id" :value="option.id" :disabled="!rewardOptions.some(i=>i.id===option.id)">{{ rewardOptions.some(i=>i.id===option.id) ? rewardType(option) : '原有奖品（保留）' }}</option></select></div>
            <div class="form-row"><label>{{ isDrinkReward(item.itemId) ? '酒卡（张）' : '游戏卡（张）' }}</label><input :value="rewardQuantity(item)" @input="setRewardQuantity(item,($event.target as HTMLInputElement).value)" type="number" :min="isDrinkReward(item.itemId) ? 0.5 : 1" :step="isDrinkReward(item.itemId) ? 0.5 : 1" class="st-input" /></div>
            <button type="button" class="st-btn link danger-text" @click="removeRankItem(reward,itemIndex)">删除奖品</button>
          </div>
          <div class="form-row"><label>自选礼包（1 份）</label><select class="st-select" v-model="reward.giftId">
            <option :value="null">不发礼包</option><option v-if="reward.giftId && !prizeGifts.some(g=>g.id===reward.giftId)" :value="reward.giftId">原礼包 #{{ reward.giftId }}</option><option v-for="g in prizeGifts" :key="g.id" :value="g.id">{{ g.name }}</option>
          </select></div>
          <div v-if="!reward.giftId && !reward.items?.length" class="st-tiny">当前名次只设置积分。</div>
        </div>
        <button type="button" class="st-btn ghost" @click="addRank">＋添加获奖名次</button>
        <div v-if="!cfg.rewardsByRank.length" class="st-empty">暂未设置名次奖励。</div>
      </div>
    </div></div>
  </div>
</template>

<style scoped>
.tabs{display:flex;gap:4px;border-bottom:1px solid var(--st-border);margin-bottom:12px}.tabs button{border:0;background:transparent;color:var(--st-muted);padding:8px 14px;border-bottom:2px solid transparent;font-size:12px}.tabs button.on{color:var(--st-text);border-bottom-color:var(--st-accent)}.tabs b{font-size:10px;margin-left:4px;color:var(--st-muted-2)}.danger-text{color:#f08a8f!important}.st-mono{font-family:var(--st-font-mono,monospace)}.editor-bg{position:fixed;inset:0;background:#000;z-index:70;overflow:auto}.editor{max-width:1080px;margin:0 auto;padding:18px 20px 50px}.editor-head{display:flex;justify-content:space-between;align-items:flex-start;border-bottom:1px solid var(--st-border);padding-bottom:12px;margin-bottom:12px;gap:12px}.editor-head h2{font-size:20px;margin:8px 0 3px}.editor-tabs{display:flex;gap:4px;border-bottom:1px solid var(--st-border);margin-bottom:14px}.editor-tabs button{border:0;background:transparent;color:var(--st-muted);padding:8px 14px;border-bottom:2px solid transparent;font-size:12px}.editor-tabs button.on{color:var(--st-text);border-bottom-color:var(--st-accent)}.editor-body{max-width:900px}.form-row{margin-bottom:10px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}.st-input.readonly{color:var(--st-muted);background:#0a0a0a}.row-line{display:flex;gap:6px;align-items:center;margin-bottom:6px}.row-line .st-input{flex:1}.row-line .st-select{flex:1.4}.row-line .tiny{width:80px;flex:none}.idx{width:16px;color:var(--st-muted-2);font-size:10px}.section-title{font-size:11px;color:var(--st-gold,#c9aa6e);margin:14px 0 8px;border-left:2px solid var(--st-gold,#c9aa6e);padding-left:7px}.hint{font-size:10px;color:var(--st-muted);background:#0d0d0d;border:1px dashed var(--st-border);padding:8px;border-radius:5px;margin-top:12px;line-height:1.7}.rank-card{border:1px solid var(--st-border);border-radius:7px;padding:10px;margin-bottom:8px;background:#0d0d0d}.rank-head{display:flex;justify-content:space-between;margin-bottom:7px}.switch{width:34px;height:18px;border-radius:99px;background:#2a2521;border:1px solid #3a332c;position:relative;padding:0}.switch i{position:absolute;left:2px;top:2px;width:12px;height:12px;border-radius:50%;background:#897f73}.switch.on{background:#b52a32;border-color:#b52a32}.switch.on i{left:18px;background:#fff}.rank-banner{display:flex;justify-content:space-between;gap:14px;align-items:center;background:#1d0f10;border:1px solid #5b2025;color:#e8a2a2;border-radius:5px;padding:10px;font-size:11px;line-height:1.7;margin-bottom:10px}.reward-intro{font-size:11px;color:#b08a8a;margin-bottom:10px}.rank-card{border:1px solid var(--st-border);border-radius:6px;padding:10px;margin-bottom:8px;background:#0d0d0d}.rank-head{display:flex;justify-content:space-between;align-items:center;margin-bottom:8px}.reward-grid{display:grid;grid-template-columns:1fr 1.5fr 1fr;gap:10px}.other-head{display:flex;justify-content:space-between;align-items:center;border-top:1px solid var(--st-border);margin-top:6px;padding-top:8px;font-size:11px}.reward-item-row{display:grid;grid-template-columns:2fr .6fr .7fr auto;gap:8px;align-items:end;margin-top:6px}.reward-item-row .form-row{margin-bottom:0}.tiny-field{width:80px}.unlimited{font-size:10px;color:var(--st-muted);display:flex;align-items:center;gap:5px;padding:5px 7px;border:1px solid var(--st-border);background:#0b0b0b;border-radius:4px;cursor:pointer}.unlimited i{width:14px;height:14px;border-radius:50%;background:#635a50;display:block}.unlimited.on{color:#f1cf78;border-color:#7d6535}.unlimited.on i{background:#e6b96d}.stepper{display:flex;align-items:center}.stepper button{width:30px;height:34px;border:1px solid var(--st-border);background:#0b0b0b;color:var(--st-muted);cursor:pointer}.stepper input{width:70px;height:34px;border:1px solid var(--st-border);border-left:0;border-right:0;background:#0b0b0b;color:var(--st-text);text-align:center;font-size:13px}.danger-text{color:#f08a8f!important}@media(max-width:800px){.reward-grid{grid-template-columns:1fr}.reward-item-row{grid-template-columns:1fr}.rank-banner{flex-direction:column;align-items:flex-start}}@media(max-width:800px){.form-grid{grid-template-columns:1fr}.editor{padding:12px}.row-line{flex-wrap:wrap}}
.blind-row{display:flex;align-items:end;gap:7px;flex-wrap:wrap;margin:8px 0;padding:9px;border:1px solid var(--st-border);border-radius:6px}.blind-row label{display:flex;flex-direction:column;gap:4px;min-width:105px;flex:1;color:#c9c2b9;font-size:11px}.blind-row .st-select{width:90px}.blind-index{min-width:45px;font-size:11px;color:#d9bc80;align-self:center}.reminder-option{display:flex;gap:8px;align-items:center;font-size:12px;margin:7px 0;color:var(--st-text)}.rank-head label{display:flex;align-items:center;gap:8px;font-size:12px}.rank-number{width:90px}.score-input{max-width:170px}.reward-item-row{grid-template-columns:minmax(200px,2fr) 120px auto}.reward-item-row .st-input{width:100%}@media(max-width:700px){.blind-row label{min-width:calc(50% - 7px)}.reward-item-row{grid-template-columns:1fr 1fr}.reward-item-row button{grid-column:1/-1}}</style>
