<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import { cacheKey, getPageCache, setPageCache } from './pageCache'

const tab = ref<'tickets'|'packages'|'home'>('tickets')
const pkgStatus = ref<'active'|'disabled'>('active')
const items = ref<any[]>([])
const home = ref<any[]>([])
const msg = ref(''); const err = ref('')
const ticketModal = ref(false); const packageModal = ref(false)
const editing = ref<any>(null)
const ticketForm = ref<any>({ name:'', description:'', unit:'张', sellStatus:1 })
const packageForm = ref<any>({ name:'', description:'', priceYuan:'', gameCardItemId:null, gameQty:1, drinkQty:1, sellStatus:1 })
const uploadTarget = ref<{kind:'home',position:number}|null>(null)
const fileInput = ref<HTMLInputElement|null>(null)
const WINE_CACHE='wine-packages'
type WineCache={items:any[];home:any[]}
function readWineCache(){ const c=getPageCache<WineCache>(cacheKey(WINE_CACHE)); if(!c) return false; items.value=c.items||[]; home.value=c.home||[]; normalizeHome(); return true }
function writeWineCache(){ setPageCache(cacheKey(WINE_CACHE),{items:items.value,home:home.value} as WineCache) }

const tickets = computed(()=>items.value.filter(i=>i.itemType==='GAME_CARD'))
const packages = computed(()=>items.value.filter(i=>i.itemType==='PACKAGE'))
const packageRows = computed(()=>packages.value.filter(p=>Number(p.sellStatus)===(pkgStatus.value==='active'?1:0)))
const drinkCard = computed(()=>items.value.find(i=>i.itemType==='DRINK_CARD'))
const packageOptions = computed(()=>packages.value.filter((p:any)=>Number(p.sellStatus)===1))
const money=(c:any)=>c==null?'—':(Number(c)/100).toFixed(2)
const gameOf=(p:any)=>(p.components||[]).find((c:any)=>c.compType==='GAME_CARD')
const drinkOf=(p:any)=>(p.components||[]).find((c:any)=>c.compType==='DRINK_CARD')
const nameOf=(id:any)=>items.value.find(i=>Number(i.id)===Number(id))?.name||`#${id}`

async function load(){
  err.value=''
  try { const [c,h]=await Promise.all([http.get<ApiResult<any>>('/v1/catalog'),http.get<ApiResult<any>>('/v1/wine/home')]); if(c.code!==0) throw new Error(c.message); items.value=c.data.items||[]; if(h.code===0) home.value=h.data.positions||[]; normalizeHome(); writeWineCache() } catch(e){ err.value=e instanceof Error?e.message:'加载失败' }
}
function normalizeHome(){ const out=[]; for(let i=1;i<=4;i++){ const p=home.value.find((x:any)=>Number(x.position)===i); out.push({position:i,itemId:p?.itemId||null,imageUrl:p?.imageUrl||''}) } home.value=out }
function openTicket(t?:any){ editing.value=t||null; ticketForm.value=t?{name:t.name,description:t.description||'',unit:t.unit||'张',sellStatus:Number(t.sellStatus)}:{name:'',description:'',unit:'张',sellStatus:1}; ticketModal.value=true }
async function saveTicket(){
  if(!ticketForm.value.name.trim()){err.value='请输入名称';return}
  try { const body:any={itemType:'GAME_CARD',name:ticketForm.value.name.trim(),description:ticketForm.value.description,unit:ticketForm.value.unit,sellStatus:Number(ticketForm.value.sellStatus),skus:[],components:[],optionGroups:[]}
    const r=editing.value?await http.patch<ApiResult<any>>(`/v1/catalog/items/${editing.value.id}`,body):await http.post<ApiResult<any>>('/v1/catalog/items',body)
    if(r.code!==0) throw new Error(r.message); ticketModal.value=false; msg.value='卡道具已保存'; await load() } catch(e){ err.value=e instanceof Error?e.message:'保存失败' }
}
function openPackage(p?:any){ editing.value=p||null; packageForm.value=p?{name:p.name,description:p.description||'',priceYuan:p.skus?.[0]?.cashPriceCent!=null?money(p.skus[0].cashPriceCent):'',gameCardItemId:gameOf(p)?.compItemId||null,gameQty:gameOf(p)?.quantity||1,drinkQty:drinkOf(p)?.quantity||1,sellStatus:Number(p.sellStatus)}:{name:'',description:'',priceYuan:'',gameCardItemId:null,gameQty:1,drinkQty:1,sellStatus:1}; packageModal.value=true }
async function savePackage(){
  if(!packageForm.value.name.trim()){err.value='请输入套餐名称';return}
  const price=Number(packageForm.value.priceYuan), gameQty=Number(packageForm.value.gameQty), drinkQty=Number(packageForm.value.drinkQty)
  if(!packageForm.value.gameCardItemId||!drinkCard.value||!Number.isInteger(gameQty)||gameQty<=0||!Number.isInteger(drinkQty)||drinkQty<=0||!Number.isFinite(price)||price<=0){err.value='请配置正数价格、游戏卡和酒卡张数';return}
  const comps:any[]=[{compItemId:Number(packageForm.value.gameCardItemId),compType:'GAME_CARD',quantity:gameQty,expireDays:null},{compItemId:drinkCard.value.id,compType:'DRINK_CARD',quantity:drinkQty,expireDays:null}]
  const body:any={itemType:'PACKAGE',name:packageForm.value.name.trim(),description:packageForm.value.description,unit:'份',sellStatus:Number(packageForm.value.sellStatus),skus:[{skuCode:'PKG-'+Date.now(),specsJson:null,cashPriceCent:Math.round(price*100),unitsPrice:null}],components:comps,optionGroups:[]}
  try { const r=editing.value?await http.patch<ApiResult<any>>(`/v1/catalog/items/${editing.value.id}`,body):await http.post<ApiResult<any>>('/v1/catalog/items',body); if(r.code!==0) throw new Error(r.message); packageModal.value=false; msg.value='套餐已保存'; await load() } catch(e){ err.value=e instanceof Error?e.message:'保存失败' }
}
async function removeItem(i:any){ if(!window.confirm(`确认删除「${i.name}」？历史订单不受影响。`)) return; try { const r=await http.delete<ApiResult<any>>(`/v1/catalog/items/${i.id}`); if(r.code!==0) throw new Error(r.message); msg.value='已删除'; await load() } catch(e){ err.value=e instanceof Error?e.message:'删除失败' } }
function chooseHomeImage(position:number){ uploadTarget.value={kind:'home',position}; fileInput.value?.click() }
async function onFile(e:Event){ const f=(e.target as HTMLInputElement).files?.[0]; if(!f||!uploadTarget.value)return; const fd=new FormData(); fd.append('file',f); try { const token=sessionStorage.getItem('somtop.accessToken')||''; const res=await fetch('/api/v1/files',{method:'POST',headers:{Authorization:`Bearer ${token}`},body:fd}); const j=await res.json(); if(j.code!==0) throw new Error(j.message); home.value[uploadTarget.value.position-1].imageUrl=j.data.url; msg.value='图片已上传' } catch(e){ err.value=e instanceof Error?e.message:'上传失败' } ;(e.target as HTMLInputElement).value='' }
async function saveHome(){ try { const r=await http.put<ApiResult<any>>('/v1/wine/home',{positions:home.value}); if(r.code!==0) throw new Error(r.message); msg.value='首页配置已保存'; await load() } catch(e){ err.value=e instanceof Error?e.message:'保存失败' } }
onMounted(async()=>{ const cached=readWineCache(); if(cached) load(); else await load() })
</script>

<template>
  <div>
    <input ref="fileInput" type="file" accept="image/png,image/jpeg,image/webp" style="display:none" @change="onFile"/>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><div><h2>游戏卡与酒卡套餐</h2><span class="st-tiny">商家设定价格及两种卡张数，荷官确认 POS 收款后入账</span></div><button class="st-btn ghost sm" @click="load">刷新</button></div>
      <div class="tabs"><button :class="{on:tab==='tickets'}" @click="tab='tickets'">游戏卡道具</button><button :class="{on:tab==='packages'}" @click="tab='packages'">套餐档位</button><button :class="{on:tab==='home'}" @click="tab='home'">首页套餐</button></div>

      <template v-if="tab==='tickets'"><div class="section-line"><b>游戏卡道具</b><button class="st-btn primary sm" @click="openTicket()">+ 新增游戏卡道具</button></div><div class="st-table-wrap"><table class="st-table"><thead><tr><th>编号</th><th>名称</th><th>简介</th><th>操作</th></tr></thead><tbody><tr v-for="t in tickets" :key="t.id"><td class="st-mono">{{ t.id }}</td><td><b>{{ t.name }}</b></td><td>{{ t.description || '—' }}</td><td><button class="st-btn link" @click="openTicket(t)">编辑</button><button class="st-btn link danger-text" @click="removeItem(t)">删除</button></td></tr></tbody></table><div v-if="!tickets.length" class="st-empty">暂无游戏卡道具</div></div></template>

      <template v-else-if="tab==='packages'"><div class="section-line"><b>套餐档位</b><button class="st-btn primary sm" @click="openPackage()">+ 新增套餐</button></div><div class="subtabs"><button :class="{on:pkgStatus==='active'}" @click="pkgStatus='active'">已启用</button><button :class="{on:pkgStatus==='disabled'}" @click="pkgStatus='disabled'">已停用</button></div><div class="st-table-wrap"><table class="st-table"><thead><tr><th>编号</th><th>套餐名称</th><th>价格(元)</th><th>游戏卡</th><th>酒卡</th><th>启用</th><th>操作</th></tr></thead><tbody><tr v-for="p in packageRows" :key="p.id"><td class="st-mono">{{ p.id }}</td><td><b>{{ p.name }}</b></td><td>{{ money(p.skus?.[0]?.cashPriceCent) }}</td><td>{{ gameOf(p) ? nameOf(gameOf(p).compItemId)+' ×'+gameOf(p).quantity : '旧套餐待配置' }}</td><td>{{ drinkOf(p)?.quantity || 0 }}</td><td>{{ Number(p.sellStatus)===1?'是':'否' }}</td><td><button class="st-btn link" @click="openPackage(p)">编辑</button><button class="st-btn link danger-text" @click="removeItem(p)">删除</button></td></tr></tbody></table><div v-if="!packageRows.length" class="st-empty">暂无套餐</div></div></template>

      <template v-else><div class="section-line"><b>首页酒水套餐</b><span class="st-tiny">客户端首页按位置顺序展示最多 4 个酒水套餐</span></div><div class="home-grid"><div v-for="p in home" :key="p.position" class="home-card"><div class="home-head"><span class="pos-no">{{ p.position }}</span><b>位置 {{ p.position }}</b></div><select v-model.number="p.itemId" class="st-select"><option :value="null">不展示</option><option v-for="x in packageOptions" :key="x.id" :value="x.id">{{ x.name }} · {{ money(x.skus?.[0]?.cashPriceCent) }}</option></select><div class="home-img"><img v-if="p.imageUrl" :src="p.imageUrl" alt=""/><button class="st-btn ghost sm" @click="chooseHomeImage(p.position)">上传图片</button><span class="st-tiny">上传后先裁剪为正方形，最大 5MB</span></div></div></div><div style="text-align:right;margin-top:12px"><button class="st-btn primary" @click="saveHome">保存首页配置</button></div></template>
    </div>

    <div v-if="ticketModal" class="st-modal-bg" @click.self="ticketModal=false"><div class="st-modal"><div class="st-panel-head"><h2>{{ editing?'编辑卡道具':'新增游戏卡道具' }}</h2><button class="st-btn ghost sm" @click="ticketModal=false">关闭</button></div><div class="form-row"><label>名称</label><input v-model="ticketForm.name" class="st-input" maxlength="80"/></div><div class="form-row"><label>简介</label><textarea v-model="ticketForm.description" class="st-input" style="height:60px;width:100%;padding:7px" maxlength="255"></textarea></div><div class="form-grid"><div class="form-row"><label>单位</label><input v-model="ticketForm.unit" class="st-input"/></div><div class="form-row"><label>启用</label><select v-model.number="ticketForm.sellStatus" class="st-select"><option :value="1">是</option><option :value="0">否</option></select></div></div><button class="st-btn primary" style="width:100%" @click="saveTicket">保存</button></div></div>

    <div v-if="packageModal" class="st-modal-bg" @click.self="packageModal=false"><div class="st-modal"><div class="st-panel-head"><h2>{{ editing?'编辑套餐':'新增套餐' }}</h2><button class="st-btn ghost sm" @click="packageModal=false">关闭</button></div><div class="form-row"><label>套餐名称</label><input v-model="packageForm.name" class="st-input" maxlength="80"/></div><div class="form-row"><label>简介</label><input v-model="packageForm.description" class="st-input" maxlength="255"/></div><div class="form-grid"><div class="form-row"><label>价格（元）</label><input v-model="packageForm.priceYuan" type="number" min="0.01" step="0.01" class="st-input"/></div><div class="form-row"><label>启用</label><select v-model.number="packageForm.sellStatus" class="st-select"><option :value="1">是</option><option :value="0">否</option></select></div></div><div class="form-row"><label>游戏卡道具</label><select v-model.number="packageForm.gameCardItemId" class="st-select"><option :value="null">请选择</option><option v-for="t in tickets" :key="t.id" :value="t.id">{{ t.name }}</option></select></div><div class="form-grid"><div class="form-row"><label>游戏卡（张）</label><input v-model.number="packageForm.gameQty" type="number" min="1" class="st-input"/></div><div class="form-row"><label>酒卡（张）</label><input v-model.number="packageForm.drinkQty" type="number" min="1" class="st-input"/></div></div><button class="st-btn primary" style="width:100%" @click="savePackage">保存</button></div></div>
  </div>
</template>

<style scoped>
.tabs,.subtabs{display:flex;gap:0;border-bottom:1px solid var(--st-border);margin-bottom:10px}.tabs button,.subtabs button{border:0;background:transparent;color:var(--st-muted);padding:11px 28px;border-bottom:2px solid transparent;font-size:13px}.tabs button.on,.subtabs button.on{color:var(--st-text);border-bottom-color:var(--st-accent);background:#120d0d}.subtabs button{padding:8px 18px;font-size:12px}.section-line{display:flex;justify-content:space-between;align-items:center;margin:8px 0 10px}.section-line b{font-size:14px}.danger-text{color:#f08a8f!important}.form-row{margin-bottom:9px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}.st-modal-bg{position:fixed;inset:0;background:#000000d9;z-index:80;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(600px,100%);max-height:90vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.home-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}.home-card{border:1px solid var(--st-border);border-radius:7px;padding:12px;background:#0d0d0d}.home-head{display:flex;gap:8px;align-items:center;margin-bottom:8px}.pos-no{width:22px;height:22px;display:grid;place-items:center;border:1px solid var(--st-accent);border-radius:3px;color:var(--st-accent);font-size:11px}.home-img{display:flex;flex-direction:column;gap:4px;margin-top:8px}.home-img img{width:100%;max-height:130px;object-fit:cover;border-radius:5px;border:1px solid var(--st-border)}.home-img .st-btn{align-self:flex-start}@media(max-width:800px){.home-grid{grid-template-columns:1fr}.tabs button,.subtabs button{padding:8px 12px}}
</style>
