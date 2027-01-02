<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import { cacheKey, getPageCache, setPageCache } from './pageCache'
const tab = ref<'gifts'|'rewards'>('gifts')
const cat = ref<'active'|'disabled'>('active')
const category = ref('')
const gifts = ref<any[]>([])
const products = ref<any[]>([])
const items = ref<any[]>([])
const modal = ref(false); const editing = ref<any>(null)
const panel = ref<'holdings'|'records'|null>(null)
const page = ref(1); const total = ref(0); const pageSize = 20
const filter = ref<any>({ playerSid:'', giftId:'', status:'', action:'' })
const rows = ref<any[]>([])
const form = ref<any>({ name:'',category:'GENERAL',description:'',iconUrl:'',unit:'份',status:1,contents:[] })
const msg = ref(''); const err = ref(''); const formErr = ref('')
const operationBusy = ref(0)
const rewardModal = ref(false); const editingProduct = ref<any>(null); const productSaving = ref(false); const productErr = ref('')
const productForm = ref<any>({ name:'', unit:'枚', stock:0, allowRedeem:1, status:1 })
const fileInput = ref<HTMLInputElement|null>(null)
const GIFTS_CACHE='gifts'
type GiftsCache={gifts:any[];products:any[];items:any[]}
function readGiftsCache(){ const c=getPageCache<GiftsCache>(cacheKey(GIFTS_CACHE)); if(!c) return false; gifts.value=c.gifts||[]; products.value=c.products||[]; items.value=c.items||[]; return true }
function writeGiftsCache(){ setPageCache(cacheKey(GIFTS_CACHE),{gifts:gifts.value,products:products.value,items:items.value} as GiftsCache) }
const categoryLabel = (c:any) => c==='MATCH'?'比赛':c==='MEMBER'?'会员':'通用'
const typeLabel = (t:any) => ({GAME_CARD:'游戏卡',DRINK_CARD:'酒卡',PHYSICAL:'实物',TICKET:'旧券',PACKAGE:'套餐',PRODUCT:'商品'} as any)[t] || t
const contentTypes = [['GAME_CARD','游戏卡'],['DRINK_CARD','酒卡'],['PHYSICAL','实物']] as const
const giftUnitOptions = computed(()=>{ const base=['份','个','套','盒','张','枚','瓶']; const u=form.value.unit; return u && !base.includes(u) ? [...base,u] : base })
const productUnitOptions = computed(()=>{ const base=['枚','个','份','瓶','盒','张','件','套']; const u=productForm.value.unit; return u && !base.includes(u) ? [...base,u] : base })
const giftRows = computed(()=>gifts.value.filter(g=>Number(g.status)===(cat.value==='active'?1:0) && (!category.value || (g.category||'GENERAL')===category.value)))
function contentOptions(type:string){ if(type==='PHYSICAL') return products.value.map(p=>({value:p.id,label:`${p.name}（${p.unit||'件'}）`})); return items.value.filter(i=>i.itemType===type).map(i=>({value:i.id,label:i.name})) }
function contentUnit(c:any){ if(c.rewardType==='GAME_CARD') return '张'; if(c.rewardType==='DRINK_CARD') return 'Units'; if(c.rewardType==='PHYSICAL') return products.value.find(p=>Number(p.id)===Number(c.rewardItemId))?.unit || '件'; return '' }
function contentQty(c:any,qty:any){ const n=Number(qty)||0; if(c.rewardType==='DRINK_CARD') return `${(n/1000).toFixed(2)} 张`; if(c.rewardType==='GAME_CARD') return `${n.toLocaleString('zh-CN')} 张`; return `${n.toLocaleString('zh-CN')} ${contentUnit(c)}` }
function contentItemName(c:any){ if(c.rewardType==='PHYSICAL') return products.value.find(p=>Number(p.id)===Number(c.rewardItemId))?.name || '—'; return items.value.find(i=>Number(i.id)===Number(c.rewardItemId))?.name || '—' }
function giftContentSummary(g:any){ if(g.choice) return g.choice.options.join(" / ") + "（任选 " + g.choice.count + " 件）"; return (g.contents||[]).length ? (g.contents||[]).map((c:any)=>`${contentItemName(c)}×${contentQty(c,c.quantity)}`).join(' / ') : '—' }
const defaultContentQuantity=(type:string)=>type==='DRINK_CARD' ? 1000 : 1
function onContentTypeChange(c:any){ const opts=contentOptions(c.rewardType); c.rewardItemId=opts[0]?.value ?? null; c.quantity = defaultContentQuantity(c.rewardType) }
async function load(){
  err.value=''
  try { const [g,p,c]=await Promise.all([http.get<ApiResult<any[]>>('/v1/gifts'),http.get<ApiResult<any[]>>('/v1/gifts/reward-products'),http.get<ApiResult<any>>('/v1/catalog')]); if(g.code!==0) throw new Error(g.message); gifts.value=g.data||[]; products.value=p.code===0?p.data||[]:[]; items.value=c.code===0?c.data.items||[]:[]; writeGiftsCache() } catch(e){ err.value=e instanceof Error?e.message:'加载失败' }
}
async function loadPanel(kind:'holdings'|'records'){
  panel.value=kind; page.value=1; await queryPanel()
}
async function queryPanel(){
  if(!panel.value) return
  err.value=''
  try {
    const params:any={ page:page.value, pageSize }
    for(const k of ['playerSid','giftId','status','action']) if(filter.value[k]!=='') params[k]=filter.value[k]
    const r=await http.get<ApiResult<any>>(`/v1/gifts/${panel.value}`,{params})
    if(r.code!==0) throw new Error(r.message)
    rows.value=r.data.rows||[]; total.value=r.data.total||0
  } catch(e){ err.value=e instanceof Error?e.message:'查询失败' }
}
function closePanel(){ panel.value=null; filter.value={playerSid:'',giftId:'',status:'',action:''}; page.value=1; rows.value=[]; total.value=0 }
function prev(){ if(page.value>1){ page.value--; queryPanel() } }
function next(){ if(page.value*pageSize<total.value){ page.value++; queryPanel() } }
function openNew(){ editing.value=null; formErr.value=''; form.value={choiceMode:true, choiceOptions:[''], pickCount:1,name:'',category:'GENERAL',description:'',iconUrl:'',unit:'份',status:Number(cat.value==='active'),contents:[]}; modal.value=true }
function openEdit(g:any){ editing.value=g; formErr.value=''; form.value={choiceMode:!!g.choice, choiceOptions:[...(g.choice?.options||[]), ''], pickCount:g.choice?.count||1,name:g.name,category:g.category||'GENERAL',description:g.description||'',iconUrl:g.iconUrl||'',unit:g.unit||'份',status:Number(g.status)||0,contents:(g.contents||[]).map((c:any)=>({...c,quantity:c.quantity ?? defaultContentQuantity(c.rewardType)}))}; modal.value=true }
function addContent(){ const opts=contentOptions('GAME_CARD'); form.value.contents.push({rewardType:'GAME_CARD',rewardItemId:opts[0]?.value ?? null,quantity:defaultContentQuantity('GAME_CARD'),expireDays:30}) }
function removeContent(i:number){ form.value.contents.splice(i,1) }
function chooseIcon(){ fileInput.value?.click() }
async function onFile(e:Event){ const f=(e.target as HTMLInputElement).files?.[0]; if(!f)return; const fd=new FormData(); fd.append('file',f); try { const token=sessionStorage.getItem('somtop.accessToken')||''; const res=await fetch('/api/v1/files',{method:'POST',headers:{Authorization:`Bearer ${token}`},body:fd}); const j=await res.json(); if(j.code!==0) throw new Error(j.message); form.value.iconUrl=j.data.url; msg.value='图标已上传' } catch(e){ formErr.value=e instanceof Error?e.message:'上传失败' } }
async function save(){
  formErr.value=''
  if(!form.value.name.trim()){formErr.value='请输入礼包名称';return}
  if(!form.value.unit){formErr.value='请选择单位';return}
  const options = (form.value.choiceOptions || []).map((s:string)=>s.trim()).filter(Boolean)
  const choice = form.value.choiceMode ? {count:Number(form.value.pickCount),options} : null
  if(choice && (!Number.isInteger(choice.count) || choice.count<1 || choice.count>options.length || new Set(options).size!==options.length)){
    formErr.value='请每行填写不同的礼品，并设置有效的可选件数';return
  }
  if(!choice && !form.value.contents.length){formErr.value='至少添加一项礼包内容';return}
  for(const [i,c] of (choice ? [] : form.value.contents).entries()){
    if(!c.rewardType || !c.rewardItemId){formErr.value=`第 ${i+1} 项奖励物品未选择完整`;return}
    if(!Number.isFinite(Number(c.quantity)) || Number(c.quantity)<=0){formErr.value=`第 ${i+1} 项奖励数量必须大于 0`;return}
    if(c.expireDays !== '' && c.expireDays !== null && c.expireDays !== undefined && (Number(c.expireDays)<0 || !Number.isFinite(Number(c.expireDays)))){formErr.value=`第 ${i+1} 项有效天数不合法`;return}
  }
  const body={...form.value,choice,contents:(choice ? [] : form.value.contents).map((c:any)=>({rewardType:c.rewardType,rewardItemId:Number(c.rewardItemId),quantity:Number(c.quantity),expireDays:Number(c.expireDays||0)}))}
  try { const r=editing.value?await http.put<ApiResult<any>>(`/v1/gifts/${editing.value.id}`,body):await http.post<ApiResult<any>>('/v1/gifts',body); if(r.code!==0) throw new Error(r.message); modal.value=false; msg.value='礼包已保存'; await load() } catch(e){ formErr.value=e instanceof Error?e.message:'保存失败' }
}
async function toggleGift(g:any){
  if(operationBusy.value) return
  operationBusy.value=Number(g.id); msg.value=''; err.value=''
  try {
    const enabled=Number(g.status)!==1
    const r=await http.patch<ApiResult<any>>(`/v1/gifts/${g.id}/status`,{enabled})
    if(r.code!==0) throw new Error(r.message)
    msg.value=enabled?'礼包已启用':'礼包已停用，已发放礼包仍可核销'
    await load()
  } catch(e){ err.value=e instanceof Error?e.message:'状态更新失败' }
  finally { operationBusy.value=0 }
}
async function removeGift(g:any){
  if(operationBusy.value || !window.confirm(`确认删除「${g.name}」？仅无玩家持有、无核销历史且未被比赛模板引用的礼包可删除。`)) return
  operationBusy.value=Number(g.id); msg.value=''; err.value=''
  try {
    const r=await http.delete<ApiResult<any>>(`/v1/gifts/${g.id}`)
    if(r.code!==0) throw new Error(r.message)
    msg.value='礼包已删除'; await load()
  } catch(e){ err.value=e instanceof Error?e.message:'删除失败' }
  finally { operationBusy.value=0 }
}
function openProductModal(p?:any){ editingProduct.value=p||null; productErr.value=''; productForm.value=p?{name:p.name,unit:p.unit||'枚',stock:Number(p.stock)||0,allowRedeem:Number(p.allowRedeem)===1?1:0,status:Number(p.status)===1?1:0}:{name:'',unit:'枚',stock:0,allowRedeem:1,status:1}; rewardModal.value=true }
function closeProductModal(){ if(productSaving.value) return; rewardModal.value=false; productErr.value='' }
async function saveProduct(){
  if(productSaving.value) return
  productErr.value=''
  if(!productForm.value.name.trim()){productErr.value='请输入奖励物品名称';return}
  if(!productForm.value.unit){productErr.value='请选择单位';return}
  const stock=Number(productForm.value.stock)
  if(!Number.isInteger(stock) || stock<0){productErr.value='库存必须为不小于 0 的整数';return}
  productSaving.value=true
  try {
    const body={...productForm.value,stock,allowRedeem:Number(productForm.value.allowRedeem),status:Number(productForm.value.status)}
    const r=editingProduct.value?await http.put<ApiResult<any>>(`/v1/gifts/reward-products/${editingProduct.value.id}`,body):await http.post<ApiResult<any>>('/v1/gifts/reward-products',body)
    if(r.code!==0) throw new Error(r.message)
    rewardModal.value=false; msg.value='奖励物品已保存'; await load()
  } catch(e){ productErr.value=e instanceof Error?e.message:'保存失败' }
  finally { productSaving.value=false }
}
onMounted(async()=>{ const cached=readGiftsCache(); if(cached) load(); else await load() })
</script>

<template>
  <div>
    <input ref="fileInput" type="file" accept="image/png,image/jpeg,image/webp" style="display:none" @change="onFile"/>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><div><h2>礼包管理</h2><span class="st-tiny">管理礼包内容、奖励物品与库存</span></div><div class="st-inline"><button class="st-btn ghost sm" @click="load">刷新</button><button v-if="tab==='gifts'" class="st-btn ghost sm" @click="loadPanel('holdings')">持有明细</button><button v-if="tab==='gifts'" class="st-btn ghost sm" @click="loadPanel('records')">变动记录</button><button v-if="tab==='gifts'" class="st-btn primary sm" @click="openNew">+ 新增礼包</button><button v-if="tab==='rewards'" class="st-btn primary sm" @click="openProductModal()">+ 新增奖励物品</button></div></div>
      <div class="tabs"><button :class="{on:tab==='gifts'}" @click="tab='gifts'">礼包</button><button :class="{on:tab==='rewards'}" @click="tab='rewards'">奖励物品</button></div>
      <template v-if="tab==='gifts'"><div class="st-inline sub"><button :class="{on:cat==='active'}" @click="cat='active'">启用中 {{ gifts.filter(g=>Number(g.status)===1).length }}</button><button :class="{on:cat==='disabled'}" @click="cat='disabled'">已停用 {{ gifts.filter(g=>Number(g.status)!==1).length }}</button><span class="st-spacer"/><select v-model="category" class="st-select"><option value="">全部分类</option><option value="GENERAL">通用</option><option value="MATCH">比赛</option><option value="MEMBER">会员</option></select></div>
        <div class="st-table-wrap"><table class="st-table gift-table"><colgroup><col style="width:150px"/><col style="width:70px"/><col style="width:250px"/><col style="width:250px"/><col style="width:56px"/><col style="width:80px"/><col style="width:80px"/><col style="width:64px"/><col style="width:180px"/></colgroup><thead><tr><th>名称</th><th>分类</th><th>简介</th><th>礼包内容</th><th>单位</th><th>持有人数</th><th>持有份数</th><th>状态</th><th>操作</th></tr></thead><tbody>
          <tr v-for="g in giftRows" :key="g.id"><td><div class="gift-name"><img v-if="g.iconUrl" :src="g.iconUrl" alt=""/><b>{{ g.name }}</b></div></td><td>{{ categoryLabel(g.category) }}</td><td class="gift-desc">{{ g.description || '—' }}</td><td class="gift-contents">{{ giftContentSummary(g) }}</td><td>{{ g.unit || '—' }}</td><td>{{ g.holderCount || 0 }}</td><td>{{ g.heldQuantity || 0 }}</td><td><span class="st-tag" :class="Number(g.status)===1?'green':'gray'">{{ Number(g.status)===1?'启用':'停用' }}</span></td><td><div class="gift-actions"><button class="st-btn link" :disabled="operationBusy===g.id" @click="openEdit(g)">编辑</button><button class="st-btn link" :disabled="operationBusy===g.id" @click="toggleGift(g)">{{ Number(g.status)===1?'停用':'启用' }}</button><button class="st-btn link danger-text" :disabled="operationBusy===g.id" @click="removeGift(g)">删除</button></div></td></tr>
        </tbody></table><div v-if="!giftRows.length" class="st-empty" style="margin:12px">暂无礼包</div></div>
      </template>
      <template v-else><div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>名称</th><th>单位</th><th>库存</th><th>允许兑换</th><th>状态</th><th>操作</th></tr></thead><tbody><tr v-for="p in products" :key="p.id"><td>{{ p.id }}</td><td><b>{{ p.name }}</b></td><td>{{ p.unit || '—' }}</td><td>{{ p.stock }}</td><td>{{ p.allowRedeem===1?'是':'否' }}</td><td><span class="st-tag" :class="p.status===1?'green':'gray'">{{ p.status===1?'启用':'停用' }}</span></td><td><button class="st-btn link" @click="openProductModal(p)">编辑</button></td></tr></tbody></table><div v-if="!products.length" class="st-empty" style="margin:12px">暂无奖励物品</div></div></template>
    </div>

    <div v-if="modal" class="st-modal-bg" @click.self="modal=false"><div class="st-modal"><div class="st-panel-head"><h2>{{ editing?'编辑礼包':'新增礼包' }}</h2><button class="st-btn ghost sm" @click="modal=false">关闭</button></div>
      <div class="form-grid"><div class="form-row"><label>名称</label><input v-model="form.name" class="st-input" maxlength="80"/></div><div class="form-row"><label>分类</label><select v-model="form.category" class="st-select"><option value="GENERAL">通用</option><option value="MATCH">比赛</option><option value="MEMBER">会员</option></select></div></div>
      <div class="form-row"><label>简介</label><textarea v-model="form.description" class="st-input" style="height:54px;width:100%;padding:7px" maxlength="255"></textarea></div>
      <div class="form-grid"><div class="form-row"><label>单位</label><select v-model="form.unit" class="st-select"><option v-for="u in giftUnitOptions" :key="u" :value="u">{{ u }}</option></select></div><div class="form-row"><label>状态</label><select v-model.number="form.status" class="st-select"><option :value="1">启用</option><option :value="0">停用</option></select></div></div>
      <div class="form-row"><label>图标</label><div class="st-inline"><input v-model="form.iconUrl" class="st-input" placeholder="图片 URL"/><button class="st-btn ghost sm" @click="chooseIcon">上传图片</button></div></div>
      <div class="form-row"><label>领取方式</label><select class="st-select" v-model="form.choiceMode"><option :value="true">自选礼品</option><option :value="false">全部发放</option></select></div>
      <template v-if="form.choiceMode"><div class="form-row"><label>礼品名称</label><div v-for="(option, index) in form.choiceOptions" :key="index" class="st-inline" style="margin-bottom:8px"><input class="st-input" v-model="form.choiceOptions[index]" :placeholder="`礼品 ${index + 1}`" maxlength="80" /><button type="button" class="st-btn ghost sm" @click="form.choiceOptions.splice(index,1)" :disabled="form.choiceOptions.length===1">删除</button></div><button type="button" class="st-btn ghost sm" @click="form.choiceOptions.push('')">＋ 添加礼品</button></div>
        <div class="form-row"><label>可选几件</label><input class="st-input" type="number" min="1" step="1" v-model.number="form.pickCount" /></div></template>
      <template v-else><div class="contents-title"><b>礼包内容（核销时全部发放）</b><button class="st-btn ghost sm" @click="addContent">+ 添加奖励</button></div>
      <div class="content-head"><span>类型</span><span>奖励物品</span><span>数量</span><span>单位</span><span>有效天数</span><span></span></div>
      <div v-for="(c,i) in form.contents" :key="i" class="content-row">
        <select v-model="c.rewardType" class="st-select" @change="onContentTypeChange(c)"><option v-for="t in contentTypes" :key="t[0]" :value="t[0]">{{ t[1] }}</option><option v-if="!contentTypes.some(t=>t[0]===c.rewardType)" :value="c.rewardType">{{ typeLabel(c.rewardType) }}（历史）</option></select>
        <select v-model.number="c.rewardItemId" class="st-select wide"><option :value="null">请选择</option><option v-for="o in contentOptions(c.rewardType)" :key="o.value" :value="o.value">{{ o.label }}</option></select>
        <input v-model.number="c.quantity" type="number" :min="c.rewardType==='DRINK_CARD'?50:1" :step="c.rewardType==='DRINK_CARD'?50:1" class="st-input tiny" placeholder="数量" :title="c.rewardType==='DRINK_CARD'?'酒卡数量按 Units，步频 50 Units':'数量步频 1'"/>
        <span class="content-unit">{{ contentUnit(c) }}<small v-if="c.rewardType==='DRINK_CARD'"> ≈ {{ contentQty(c,c.quantity) }}</small></span>
        <input v-model.number="c.expireDays" type="number" min="0" step="1" class="st-input tiny" placeholder="有效天数"/>
        <button class="st-btn link danger-text" @click="removeContent(i)">删除</button>
      </div>
      <div v-if="!form.contents.length" class="st-tiny" style="margin-bottom:8px">尚未添加奖励内容</div>
      <p class="contents-hint">游戏卡按张填写；酒卡按 Units 填写（1000 Units = 1 张，新增/切换默认 1000 Units）；已有礼包保留原数量；实物数量单位取自奖励物品。</p>
      </template><p v-if="formErr" class="st-notice red" role="alert">{{ formErr }}</p>
      <button class="st-btn primary" style="width:100%;margin-top:8px" @click="save">保存</button>
    </div></div>

    <div v-if="rewardModal" class="st-modal-bg" @click.self="closeProductModal"><div class="st-modal reward-modal">
      <div class="st-panel-head"><h2>{{ editingProduct?'编辑奖励物品':'新增奖励物品' }}</h2><button class="st-btn ghost sm" :disabled="productSaving" @click="closeProductModal">关闭</button></div>
      <div class="form-row"><label>名称</label><input v-model="productForm.name" class="st-input" maxlength="80" placeholder="例如：限定徽章"/></div>
      <div class="form-grid"><div class="form-row"><label>单位</label><select v-model="productForm.unit" class="st-select"><option v-for="u in productUnitOptions" :key="u" :value="u">{{ u }}</option></select></div><div class="form-row"><label>库存</label><input v-model.number="productForm.stock" type="number" min="0" step="1" class="st-input"/></div></div>
      <div class="form-grid"><div class="form-row"><label>允许兑换</label><select v-model.number="productForm.allowRedeem" class="st-select"><option :value="1">允许</option><option :value="0">关闭</option></select></div><div class="form-row"><label>状态</label><select v-model.number="productForm.status" class="st-select"><option :value="1">启用</option><option :value="0">停用</option></select></div></div>
      <p class="st-tiny">修改库存会写入奖励物品库存调整流水；库存为 0 时礼包无法兑换该实物。</p>
      <p v-if="productErr" class="st-notice red" role="alert">{{ productErr }}</p>
      <div class="reward-actions"><button class="st-btn ghost" :disabled="productSaving" @click="closeProductModal">取消</button><button class="st-btn primary" :disabled="productSaving" @click="saveProduct">{{ productSaving?'保存中…':'保存' }}</button></div>
    </div></div>

    <div v-if="panel" class="st-modal-bg" @click.self="closePanel"><div class="st-modal wide"><div class="st-panel-head"><h2>{{ panel==='holdings'?'礼包持有明细':'礼包变动记录' }}</h2><button class="st-btn ghost sm" @click="closePanel">关闭</button></div>
      <div class="st-inline panel-filter"><input v-model="filter.playerSid" class="st-input" placeholder="玩家 SID"/><select v-model="filter.giftId" class="st-select"><option value="">全部礼包</option><option v-for="g in gifts" :key="g.id" :value="g.id">{{ g.name }}</option></select><select v-if="panel==='holdings'" v-model="filter.status" class="st-select"><option value="">全部状态</option><option :value="0">当前持有</option><option :value="1">已开启</option><option :value="2">已过期</option><option :value="3">已作废</option></select><select v-else v-model="filter.action" class="st-select"><option value="">全部变动</option><option value="获得">获得</option><option value="核销">核销</option></select><button class="st-btn primary sm" @click="page=1;queryPanel()">查询</button><button class="st-btn ghost sm" @click="filter={playerSid:'',giftId:'',status:'',action:''};page=1;queryPanel()">重置</button></div>
      <div v-if="panel==='holdings'" class="st-table-wrap"><table class="st-table"><thead><tr><th>玩家 SID</th><th>玩家</th><th>礼包</th><th>当前持有</th><th>已开启</th><th>已过期</th><th>已作废</th><th>累计获得</th><th>最近到期</th></tr></thead><tbody><tr v-for="r in rows" :key="r.playerId+'-'+r.giftId"><td class="st-mono">{{ r.sid }}</td><td>{{ r.playerName }}</td><td>{{ r.giftName }}</td><td>{{ r.activeQuantity }} {{ r.unit }}</td><td>{{ r.openedQuantity }}</td><td>{{ r.expiredQuantity }}</td><td>{{ r.voidedQuantity }}</td><td>{{ r.totalQuantity }}</td><td>{{ r.expireAt ? String(r.expireAt).replace('T',' ').slice(0,16) : '—' }}</td></tr></tbody></table><div v-if="!rows.length" class="st-empty" style="margin:12px">暂无持有记录</div></div>
      <div v-else class="st-table-wrap"><table class="st-table"><thead><tr><th>玩家 SID</th><th>玩家</th><th>礼包</th><th>变动</th><th>数量</th><th>操作人</th><th>时间</th><th>说明</th></tr></thead><tbody><tr v-for="r in rows" :key="r.recordId+'-'+r.action"><td class="st-mono">{{ r.sid }}</td><td>{{ r.playerName }}</td><td>{{ r.giftName }}</td><td>{{ r.action }}</td><td :class="{minus:Number(r.quantity)<0}">{{ Number(r.quantity)>0?'+':'' }}{{ r.quantity }} {{ r.unit }}</td><td>{{ r.operatorName || '—' }}</td><td>{{ r.createdAt ? String(r.createdAt).replace('T',' ').slice(0,16) : '—' }}</td><td>{{ r.remark || '—' }}</td></tr></tbody></table><div v-if="!rows.length" class="st-empty" style="margin:12px">暂无变动记录</div></div>
      <div class="st-pagination"><span>Total {{ total }}</span><button class="st-btn ghost sm" :disabled="page<=1" @click="prev">上一页</button><span>{{ page }} / {{ Math.max(1,Math.ceil(total/pageSize)) }}</span><button class="st-btn ghost sm" :disabled="page*pageSize>=total" @click="next">下一页</button></div>
    </div></div>
  </div>
</template>

<style scoped>
.tabs{display:flex;gap:4px;border-bottom:1px solid var(--st-border);margin-bottom:10px}.tabs button{border:0;background:transparent;color:var(--st-muted);padding:8px 14px;border-bottom:2px solid transparent;font-size:12px}.tabs button.on{color:var(--st-text);border-bottom-color:var(--st-accent)}.sub{display:flex;gap:6px;align-items:center;margin-bottom:10px;font-size:11px}.sub button{border:1px solid var(--st-border);background:transparent;color:var(--st-muted);border-radius:4px;padding:5px 9px;font-size:11px}.sub button.on{background:var(--st-accent-soft);color:var(--st-text);border-color:var(--st-accent)}.st-spacer{flex:1}.panel-filter{margin-bottom:10px;flex-wrap:wrap}.minus{color:#f08a8f}.gift-name{display:flex;align-items:center;gap:7px}.gift-name img{width:30px;height:30px;object-fit:cover;border-radius:4px;border:1px solid var(--st-border)}.form-row{margin-bottom:9px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}.st-modal-bg{position:fixed;inset:0;background:#000000d9;z-index:120;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(700px,100%);max-height:92vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.contents-title{display:flex;justify-content:space-between;align-items:center;font-size:11px;color:var(--st-gold,#c9aa6e);border-top:1px solid var(--st-border);padding-top:8px;margin-top:4px}.content-head,.content-row{display:grid;grid-template-columns:95px minmax(160px,1fr) 90px 105px 90px 46px;gap:6px;align-items:center;margin-bottom:6px}.content-head{font-size:9px;color:var(--st-muted);padding:0 2px}.content-row .st-select{width:100%}.content-row .tiny{width:100%}.content-unit{font-size:10px;color:var(--st-muted);line-height:1.25}.content-unit small{display:block;color:var(--st-gold,#c9aa6e);font-size:9px}.contents-hint{font-size:10px;color:var(--st-muted);line-height:1.6;margin:2px 0 8px}.danger-text{color:#f08a8f!important}.gift-table{table-layout:fixed;min-width:1180px}.gift-actions{display:flex;gap:8px;align-items:center;white-space:nowrap}.gift-table td{white-space:normal;vertical-align:top;word-break:break-word;overflow-wrap:anywhere}.gift-table th{white-space:normal}.gift-table .st-tag{white-space:nowrap}.gift-desc{line-height:1.55;color:var(--st-text-2)}.gift-contents{line-height:1.55;color:#e8d3ad}.reward-modal{width:min(540px,100%)}.reward-actions{display:flex;justify-content:flex-end;gap:8px;margin-top:14px}@media(max-width:700px){.form-grid{grid-template-columns:1fr}.content-head{display:none}.content-row{grid-template-columns:1fr 1fr;align-items:end}.content-row .st-btn{grid-column:1/-1;justify-self:start}}
</style>
