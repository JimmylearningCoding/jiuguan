<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'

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

const typeOptions = [
  { value:'SNG', label:'SNG（单桌）', api:3 },
  { value:'MTT', label:'MTT（多桌）', api:1 },
  { value:'LEAGUE', label:'联赛', api:1 },
  { value:'ENTERTAINMENT', label:'娱乐赛', api:3 },
  { value:'HIGH_STAKES', label:'高阶赛', api:4 },
]
const rows = computed(() => templates.value.filter(t => Number(t.status) === (tab.value === 'active' ? 1 : 0)))
const ticketOptions = computed(() => items.value.filter(i => ['TICKET','DRINK_CARD','PRODUCT','PACKAGE'].includes(i.itemType)))
const gameCardOptions = computed(() => items.value.filter(i => i.itemType === 'TICKET'))
const packageOptions = computed(() => items.value.filter(i => i.itemType === 'PACKAGE'))
const drinkCardOptions = computed(() => items.value.filter(i => i.itemType === 'DRINK_CARD'))
const currentType = computed(() => typeOptions.find(t => t.value === form.value.battleType) || typeOptions[0])
const canMulti = computed(() => ['LEAGUE','MTT'].includes(form.value.battleType))
const isNewFormat = computed(() => ['SNG','MTT'].includes(form.value.battleType))
const ranks = computed(() => {
  const n = Math.max(0, Math.min(50, Number(cfg.value.rewardRanks) || 0))
  return Array.from({ length:n }, (_,i)=>i+1)
})

function money(v:any){ return v == null ? '—' : `¥${(Number(v)/100).toFixed(2)}` }
function typeLabel(v:any){ return typeOptions.find(t=>t.value===String(v).toUpperCase())?.label || '娱乐赛' }
function modeLabel(v:any){ return String(v).toUpperCase()==='MULTI' ? '多桌' : '单桌' }
function itemName(id:any){ return items.value.find(i=>Number(i.id)===Number(id))?.name || (id ? `#${id}` : '未选择') }
function itemOptions(){ return ticketOptions.value }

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
  } catch(e){ err.value=e instanceof Error?e.message:'加载失败' }
}
function blankConfig(){
  const first = ticketOptions.value[0]?.id || 0
  return {
    battleType:1,tableMode:'single',enabled:true,settlementMode:'auto',rewardRanks:0,
    modularEnabled:true,
    entryTicket:{displayItemId:first,displayCount:1,deductOrder:first?[{itemId:first,count:1}]:[]},
    gameCard:{itemId:gameCardOptions.value[0]?.id || 0,entryQty:1,rebuyQty:0,addOnQty:0},
    liveEventRules:{rebuyLimit:0,addOnLimit:0,rebuyCutoffMinutes:0,addOnCutoffMinutes:0},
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
  c.gameCard = c.gameCard || {itemId:c.entryTicket.displayItemId || gameCardOptions.value[0]?.id || 0,entryQty:c.entryTicket.displayCount || 1,rebuyQty:0,addOnQty:0}
  c.liveEventRules = { rebuyLimit:0, addOnLimit:0, rebuyCutoffMinutes:0, addOnCutoffMinutes:0, ...(c.liveEventRules || {}) }
  c.rebuyOptions = c.rebuyOptions || []
  c.rewardsByRank = c.rewardsByRank || []
  if (!c.rewardsByRank.length && Array.isArray(c.rankRewards)) {
    const by:any = {}
    for (const r of c.rankRewards) { const k=Number(r.rank)||1; by[k]=by[k]||{rank:k,score:0,packageAmount:0,packageItemId:null,drinkCardQuantity:0,items:[]}; by[k].items.push({itemId:r.itemId,count:r.qty||1,expireDays:r.expireDays||0}) }
    c.rewardsByRank=Object.values(by)
  }
  if (!c.rewardRanks && Array.isArray(c.rankRewards) && c.rankRewards.length) c.rewardRanks=Math.max(...c.rankRewards.map((r:any)=>Number(r.rank)||1))
  c.chipConfig = c.chipConfig || { name:'标准筹码', initial:c.startingChips || 20000, rebuyTiers:[], rebuyTip:'' }
  c.chipConfig.rebuyChips ??= c.chipConfig.initial
  c.chipConfig.addOnChips ??= c.chipConfig.initial
  c.rewardRanks = Number(c.rewardRanks || 0)
  return { ...c, enabled: Number(t.status)===1 }
}
function openNew(){
  editId.value=null; step.value='basic'
  form.value = { name:'', battleType:'SNG', tableMode:'SINGLE', status:1, modelId:null, code:'', config:blankConfig() }
  editor.value=true
}
function openEdit(t:any, startStep:'basic'|'admission'|'rewards'='basic'){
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
function rankRow(rank:number){
  let r=cfg.value.rewardsByRank.find((x:any)=>Number(x.rank)===rank)
  if(!r){ r={rank,score:0,packageAmount:0,packageItemId:null,drinkCardQuantity:0,items:[]}; cfg.value.rewardsByRank.push(r) }
  return r
}
function adjust(obj:any,key:string,delta:number,min=0){ obj[key]=Math.max(min,Number(obj[key]||0)+delta) }
function addRankItem(r:any){ r.items=r.items||[]; r.items.push({itemId:ticketOptions.value[0]?.id||0,count:1,expireDays:0}) }
function removeRank(rank:number){ cfg.value.rewardRanks=Math.max(0,(Number(cfg.value.rewardRanks)||0)-1); cfg.value.rewardsByRank=(cfg.value.rewardsByRank||[]).filter((x:any)=>Number(x.rank)!==rank) }
function removeRankItem(r:any,i:number){ r.items.splice(i,1) }
async function save(){
  if(!form.value.name.trim()){ err.value='请填写模板名称'; return }
  if (isNewFormat.value && (!gameCardOptions.value.some(i => i.id === Number(cfg.value.gameCard?.itemId))
    || !Number.isInteger(Number(cfg.value.gameCard?.entryQty)) || Number(cfg.value.gameCard?.entryQty) < 1
    || !Number.isInteger(Number(cfg.value.gameCard?.rebuyQty)) || Number(cfg.value.gameCard?.rebuyQty) < 0
    || !Number.isInteger(Number(cfg.value.gameCard?.addOnQty)) || Number(cfg.value.gameCard?.addOnQty) < 0
    || !['initial','rebuyChips','addOnChips'].every(k => Number.isInteger(Number(cfg.value.chipConfig?.[k])) && Number(cfg.value.chipConfig[k]) > 0)
    || !['rebuyLimit','addOnLimit','rebuyCutoffMinutes','addOnCutoffMinutes'].every(k => Number.isInteger(Number(cfg.value.liveEventRules?.[k])) && Number(cfg.value.liveEventRules[k]) >= 0))) {
    err.value='请完整配置游戏卡、筹码、现场事件次数和开局后截止分钟数'; return
  }
  const c = cfg.value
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
    if (Number(r.drinkCardQuantity)>0 && drinkCardOptions.value[0]) rewards.push({rank:r.rank,itemId:drinkCardOptions.value[0].id,qty:Number(r.drinkCardQuantity),expireDays:0})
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
onMounted(async()=>{ await load(); openRequest() })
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
      <div class="editor-tabs"><button :class="{on:step==='basic'}" @click="step='basic'">基本信息</button><button :class="{on:step==='admission'}" @click="step='admission'">入场与复活</button><button :class="{on:step==='rewards'}" @click="step='rewards'">名次奖励</button></div>
      <div v-if="step==='basic'" class="editor-body">
        <div class="form-grid"><div class="form-row"><label>模板状态</label><div class="st-inline"><button class="switch" :class="{on:form.status===1}" @click="form.status=form.status===1?0:1"><i></i></button><span class="st-tiny">{{ form.status===1?'已启用':'已关闭' }}</span></div></div><div class="form-row"><label>模板编号</label><input class="st-input readonly" :value="form.modelId || '保存后自动生成'" readonly /></div></div>
        <div class="form-row"><label>模板名称</label><input v-model="form.name" class="st-input" maxlength="80" placeholder="例如：听雨赛" /></div>
        <div class="form-grid"><div class="form-row"><label>赛制分类</label><select class="st-select" :value="form.battleType" @change="setType(($event.target as HTMLSelectElement).value)"><option v-for="t in typeOptions" :key="t.value" :value="t.value">{{ t.label }}</option></select></div><div class="form-row"><label>桌台模式</label><select v-model="form.tableMode" class="st-select" :disabled="!canMulti"><option value="SINGLE">单桌</option><option value="MULTI" :disabled="!canMulti">多桌</option></select></div></div>
        <div class="form-grid"><div class="form-row"><label>结算方式</label><select v-model="cfg.settlementMode" class="st-select"><option value="auto">自动发奖</option><option value="rank">人工按名次</option></select></div><div class="form-row"><label>奖励名次</label><input v-model.number="cfg.rewardRanks" type="number" min="0" max="50" class="st-input" /></div></div>
        <div class="hint">SNG 固定单桌，MTT 可选多桌；旧模板保持原桌台规则。奖励名次为 0 表示不发名次奖励。</div>
      </div>
      <div v-if="step==='admission'" class="editor-body">
        <template v-if="isNewFormat"><div class="section-title">游戏卡消耗（商家配置）</div>
          <div class="form-row"><label>游戏卡道具</label><select v-model.number="cfg.gameCard.itemId" class="st-select"><option v-for="i in gameCardOptions" :key="i.id" :value="i.id">{{ i.name }}（#{{ i.id }}）</option></select></div>
          <div class="form-grid"><div class="form-row"><label>报名（张）</label><input v-model.number="cfg.gameCard.entryQty" type="number" min="1" step="1" class="st-input" /></div><div class="form-row"><label>每次 Rebuy（张，0 为关闭）</label><input v-model.number="cfg.gameCard.rebuyQty" type="number" min="0" step="1" class="st-input" /></div><div class="form-row"><label>每次 Add-on（张，0 为关闭）</label><input v-model.number="cfg.gameCard.addOnQty" type="number" min="0" step="1" class="st-input" /></div></div>
          <div class="form-grid"><div class="form-row"><label>Rebuy 筹码</label><input v-model.number="cfg.chipConfig.rebuyChips" type="number" min="1" step="1" class="st-input" /></div><div class="form-row"><label>Add-on 筹码</label><input v-model.number="cfg.chipConfig.addOnChips" type="number" min="1" step="1" class="st-input" /></div></div>
          <div class="section-title">现场事件次数与截止（按本场快照执行）</div>
          <div class="form-grid"><div class="form-row"><label>每人 Rebuy 次数（0 不限）</label><input v-model.number="cfg.liveEventRules.rebuyLimit" type="number" min="0" step="1" class="st-input" /></div><div class="form-row"><label>每人 Add-on 次数（0 不限）</label><input v-model.number="cfg.liveEventRules.addOnLimit" type="number" min="0" step="1" class="st-input" /></div></div>
          <div class="form-grid"><div class="form-row"><label>Rebuy 截止（实际开局后分钟，0 不限）</label><input v-model.number="cfg.liveEventRules.rebuyCutoffMinutes" type="number" min="0" step="1" class="st-input" /></div><div class="form-row"><label>Add-on 截止（实际开局后分钟，0 不限）</label><input v-model.number="cfg.liveEventRules.addOnCutoffMinutes" type="number" min="0" step="1" class="st-input" /></div></div>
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
        <div class="form-row"><label>Rebuy 提示</label><input v-model="cfg.chipConfig.rebuyTip" class="st-input"/></div>
      </div>
      <div v-if="step==='rewards'" class="editor-body">
        <div v-if="rankMode" class="rank-banner"><div>当前为段位模式，排位积分配置将不起作用。名次对应的段位积分请前往段位系统进行配置；名次套餐、酒卡及其他道具奖励仍然生效。</div><button class="st-btn ghost sm" @click="goRankSystem">前往段位积分配置 →</button></div>
        <div class="reward-intro">奖励名次在基本信息中统一设置。套餐奖励、酒卡和其他道具均按每个名次单独配置。</div>
        <div v-for="rank in ranks" :key="rank" class="rank-card">
          <div class="rank-head"><b>第 {{ rank }} 名</b><button class="st-btn link danger-text" @click="removeRank(rank)">删除</button></div>
          <div class="reward-grid"><div class="form-row"><label>排位积分</label><div class="stepper"><button type="button" @click="adjust(rankRow(rank),'score',-1)">−</button><input v-model.number="rankRow(rank).score" type="number" min="0"/><button type="button" @click="adjust(rankRow(rank),'score',1)">+</button></div></div><div class="form-row"><label>套餐奖励</label><select v-model.number="rankRow(rank).packageItemId" class="st-select"><option :value="null">不发放套餐奖励</option><option v-for="p in packageOptions" :key="p.id" :value="p.id">{{ p.name }}</option></select></div><div class="form-row"><label>酒卡(张)</label><div class="stepper"><button type="button" @click="adjust(rankRow(rank),'drinkCardQuantity',-1)">−</button><input v-model.number="rankRow(rank).drinkCardQuantity" type="number" min="0" step="0.5"/><button type="button" @click="adjust(rankRow(rank),'drinkCardQuantity',1)">+</button></div></div></div>
          <div class="other-head"><b>其他道具</b><button class="st-btn link" @click="addRankItem(rankRow(rank))">+ 添加道具</button></div>
          <div v-for="(it,i) in rankRow(rank).items" :key="i" class="reward-item-row"><div class="form-row"><label>道具</label><select v-model.number="it.itemId" class="st-select"><option v-for="x in itemOptions()" :key="x.id" :value="x.id">{{ x.name }}（#{{ x.id }}）</option></select></div><div class="form-row tiny-field"><label>数量</label><div class="stepper"><button type="button" @click="adjust(it,'count',-1,1)">−</button><input v-model.number="it.count" type="number" min="1"/><button type="button" @click="adjust(it,'count',1,1)">+</button></div></div><button type="button" class="unlimited" :class="{on:!it.expireDays}" @click="it.expireDays = it.expireDays ? 0 : 30"><i></i> 无限期</button><button class="st-btn link danger-text" @click="removeRankItem(rankRow(rank),i)">删除</button></div>
          <div v-if="!rankRow(rank).items?.length" class="st-tiny">暂无其他道具</div>
        </div>
        <div v-if="!ranks.length" class="st-empty">未配置奖励名次，请先在基本信息填写奖励名次。</div>
      </div>
    </div></div>
  </div>
</template>

<style scoped>
.tabs{display:flex;gap:4px;border-bottom:1px solid var(--st-border);margin-bottom:12px}.tabs button{border:0;background:transparent;color:var(--st-muted);padding:8px 14px;border-bottom:2px solid transparent;font-size:12px}.tabs button.on{color:var(--st-text);border-bottom-color:var(--st-accent)}.tabs b{font-size:10px;margin-left:4px;color:var(--st-muted-2)}.danger-text{color:#f08a8f!important}.st-mono{font-family:var(--st-font-mono,monospace)}.editor-bg{position:fixed;inset:0;background:#000;z-index:70;overflow:auto}.editor{max-width:1080px;margin:0 auto;padding:18px 20px 50px}.editor-head{display:flex;justify-content:space-between;align-items:flex-start;border-bottom:1px solid var(--st-border);padding-bottom:12px;margin-bottom:12px;gap:12px}.editor-head h2{font-size:20px;margin:8px 0 3px}.editor-tabs{display:flex;gap:4px;border-bottom:1px solid var(--st-border);margin-bottom:14px}.editor-tabs button{border:0;background:transparent;color:var(--st-muted);padding:8px 14px;border-bottom:2px solid transparent;font-size:12px}.editor-tabs button.on{color:var(--st-text);border-bottom-color:var(--st-accent)}.editor-body{max-width:900px}.form-row{margin-bottom:10px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}.st-input.readonly{color:var(--st-muted);background:#0a0a0a}.row-line{display:flex;gap:6px;align-items:center;margin-bottom:6px}.row-line .st-input{flex:1}.row-line .st-select{flex:1.4}.row-line .tiny{width:80px;flex:none}.idx{width:16px;color:var(--st-muted-2);font-size:10px}.section-title{font-size:11px;color:var(--st-gold,#c9aa6e);margin:14px 0 8px;border-left:2px solid var(--st-gold,#c9aa6e);padding-left:7px}.hint{font-size:10px;color:var(--st-muted);background:#0d0d0d;border:1px dashed var(--st-border);padding:8px;border-radius:5px;margin-top:12px;line-height:1.7}.rank-card{border:1px solid var(--st-border);border-radius:7px;padding:10px;margin-bottom:8px;background:#0d0d0d}.rank-head{display:flex;justify-content:space-between;margin-bottom:7px}.switch{width:34px;height:18px;border-radius:99px;background:#2a2521;border:1px solid #3a332c;position:relative;padding:0}.switch i{position:absolute;left:2px;top:2px;width:12px;height:12px;border-radius:50%;background:#897f73}.switch.on{background:#b52a32;border-color:#b52a32}.switch.on i{left:18px;background:#fff}.rank-banner{display:flex;justify-content:space-between;gap:14px;align-items:center;background:#1d0f10;border:1px solid #5b2025;color:#e8a2a2;border-radius:5px;padding:10px;font-size:11px;line-height:1.7;margin-bottom:10px}.reward-intro{font-size:11px;color:#b08a8a;margin-bottom:10px}.rank-card{border:1px solid var(--st-border);border-radius:6px;padding:10px;margin-bottom:8px;background:#0d0d0d}.rank-head{display:flex;justify-content:space-between;align-items:center;margin-bottom:8px}.reward-grid{display:grid;grid-template-columns:1fr 1.5fr 1fr;gap:10px}.other-head{display:flex;justify-content:space-between;align-items:center;border-top:1px solid var(--st-border);margin-top:6px;padding-top:8px;font-size:11px}.reward-item-row{display:grid;grid-template-columns:2fr .6fr .7fr auto;gap:8px;align-items:end;margin-top:6px}.reward-item-row .form-row{margin-bottom:0}.tiny-field{width:80px}.unlimited{font-size:10px;color:var(--st-muted);display:flex;align-items:center;gap:5px;padding:5px 7px;border:1px solid var(--st-border);background:#0b0b0b;border-radius:4px;cursor:pointer}.unlimited i{width:14px;height:14px;border-radius:50%;background:#635a50;display:block}.unlimited.on{color:#f1cf78;border-color:#7d6535}.unlimited.on i{background:#e6b96d}.stepper{display:flex;align-items:center}.stepper button{width:30px;height:34px;border:1px solid var(--st-border);background:#0b0b0b;color:var(--st-muted);cursor:pointer}.stepper input{width:70px;height:34px;border:1px solid var(--st-border);border-left:0;border-right:0;background:#0b0b0b;color:var(--st-text);text-align:center;font-size:13px}.danger-text{color:#f08a8f!important}@media(max-width:800px){.reward-grid{grid-template-columns:1fr}.reward-item-row{grid-template-columns:1fr}.rank-banner{flex-direction:column;align-items:flex-start}}@media(max-width:800px){.form-grid{grid-template-columns:1fr}.editor{padding:12px}.row-line{flex-wrap:wrap}}
</style>
