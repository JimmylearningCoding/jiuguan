<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import { cacheKey, getPageCache, setPageCache } from './pageCache'

const categories = ref<any[]>([])
const items = ref<any[]>([])
const activeCat = ref<number | null>(null)
const tab = ref<'catalog'|'card'>('catalog')
const msg = ref(''); const err = ref(''); const loading = ref(false)
const itemModal = ref(false)
const editingItem = ref<any>(null)
const itemForm = ref<any>({ categoryId:null, itemType:'PRODUCT', name:'', description:'', iconUrl:'', skuCode:'', specsJson:'', cashYuan:'', unitsPrice:'', drinkCardItemId:null, sellStatus:1, sort:0, components:[] })
const productSkus = ref<any[]>([])
const uploadTarget = ref<'item'>('item')
const uploadBusy = ref(false)
const uploadInput = ref<HTMLInputElement | null>(null)
const CATALOG_CACHE='catalog'
type CatalogCache={categories:any[];items:any[]}
function readCatalogCache(){ const c=getPageCache<CatalogCache>(cacheKey(CATALOG_CACHE)); if(!c) return false; categories.value=c.categories||[]; items.value=c.items||[]; return true }
function writeCatalogCache(){ setPageCache(cacheKey(CATALOG_CACHE),{categories:categories.value,items:items.value} as CatalogCache) }
function formatCardPrice(units:any) {
  if (units === null || units === undefined || units === '') return ''
  return String(Number((Number(units) / 1000).toFixed(3)))
}
function friendlySpec(raw:any) {
  if (raw === null || raw === undefined) return ''
  const text = String(raw).trim()
  if (!text) return ''
  try {
    const parsed = JSON.parse(text)
    if (typeof parsed === 'string') return parsed
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
      return Object.entries(parsed).map(([k, v]) => `${k}:${v}`).join(' / ')
    }
  } catch { /* 兼容非 JSON 旧数据。 */ }
  return text
}

const visibleCategories = computed(() => categories.value.filter(c => c.status === 1))
const productItems = computed(() => items.value.filter(i => i.itemType !== 'DRINK_CARD' && i.itemType !== 'TICKET'))
const filtered = computed(() => productItems.value.filter(i => activeCat.value === null || Number(i.categoryId) === activeCat.value).sort((a,b)=>(a.sort||0)-(b.sort||0)||a.id-b.id))
const drinkCard = computed(() => items.value.find(i => i.itemType === 'DRINK_CARD'))
const drinkCards = computed(() => items.value.filter(i => i.itemType === 'DRINK_CARD' && i.sellStatus === 1))
const currencyItems = computed(() => items.value.filter(i => ['GAME_CARD','DRINK_CARD','PRODUCT','PACKAGE'].includes(i.itemType)))
const itemName = (id:number) => items.value.find(i=>i.id===id)?.name || String(id)
function money(c:any){ return c === null || c === undefined || c === '' ? '—' : '¥' + (Number(c)/100).toFixed(2) }
function units(u:any){ return u === null || u === undefined || u === '' ? '—' : Number((Number(u)/1000).toFixed(3)) + ' 酒卡' }
function sellText(i:any){ return i.sellStatus === 1 ? '售卖中' : '已下架' }
function count(cat:number|null){ return cat === null ? productItems.value.length : productItems.value.filter(i=>Number(i.categoryId)===cat).length }

async function load() {
  loading.value = true; err.value = ''
  try { const r = await http.get<ApiResult<any>>('/v1/catalog'); if (r.code !== 0) throw new Error(r.message); categories.value = r.data.categories || []; items.value = r.data.items || []; writeCatalogCache() }
  catch (e) { err.value = e instanceof Error ? e.message : '加载失败' } finally { loading.value = false }
}
function openItem(i?: any) {
  err.value=''; msg.value=''
  editingItem.value = i || null
  const sku = i?.skus?.[0]
  productSkus.value = i?.itemType === 'PRODUCT' && i?.skus?.length
    ? i.skus.map((s:any) => ({ skuCode:s.skuCode || '', specText:friendlySpec(s.specsJson), cardPrice:formatCardPrice(s.unitsPrice), drinkCardItemId:s.drinkCardItemId ?? null }))
    : [{ skuCode:'', specText:'', cardPrice:'', drinkCardItemId:drinkCards.value[0]?.id ?? null }]
  itemForm.value = i ? { categoryId:i.categoryId ?? null, itemType:i.itemType, name:i.name, description:i.description || '', iconUrl:i.iconUrl || '', skuCode:sku?.skuCode || '', specsJson:sku?.specsJson || '', cashYuan: sku?.cashPriceCent != null ? (sku.cashPriceCent/100).toFixed(2) : '', unitsPrice: sku?.unitsPrice ?? '', drinkCardItemId:sku?.drinkCardItemId ?? drinkCards.value[0]?.id ?? null, sellStatus:i.sellStatus ?? 1, sort:i.sort ?? 0, components:(i.components||[]).map((c:any)=>({...c})), optionGroups:(i.optionGroups||[]).map((g:any)=>({...g, values:(g.values||[]).join('\n')})) } : { categoryId:activeCat.value, itemType:'PRODUCT', name:'', description:'', iconUrl:'', skuCode:'', specsJson:'', cashYuan:'', unitsPrice:'', drinkCardItemId:drinkCards.value[0]?.id ?? null, sellStatus:1, sort:(items.value.length+1)*10, components:[], optionGroups:[] }
  itemModal.value = true
}
async function saveItem() {
  if (!itemForm.value.name.trim()) { err.value='请输入商品名称'; return }
  try {
    if (itemForm.value.itemType === 'PRODUCT') {
      const invalidCardPrice = productSkus.value.some(s => {
        const price = Number(s.cardPrice)
        return !Number.isFinite(price) || price <= 0 || Math.abs(price * 2 - Math.round(price * 2)) > 1e-9 || !s.drinkCardItemId
      })
      if (!productSkus.value.length || invalidCardPrice) {
        err.value='饮品每个规格都须填写 0.5 张为单位的酒卡价，并选择结算酒卡'; return
      }
    }
    const hasSku = itemForm.value.itemType === 'PACKAGE' || itemForm.value.cashYuan !== '' || itemForm.value.unitsPrice !== ''
    const skus = itemForm.value.itemType === 'PRODUCT'
      ? productSkus.value.map((s,idx) => ({ skuCode:s.skuCode.trim() || `SKU-${editingItem.value?.id || 'NEW'}-${idx+1}`, specsJson:s.specText?.trim() ? JSON.stringify(s.specText.trim()) : null, cashPriceCent:null, unitsPrice:Math.round(Number(s.cardPrice) * 1000), drinkCardItemId:Number(s.drinkCardItemId) }))
      : hasSku ? [{ skuCode:itemForm.value.skuCode || 'SKU-'+(editingItem.value?.id || 'NEW'), specsJson:itemForm.value.specsJson || null, cashPriceCent: itemForm.value.cashYuan === '' ? null : Math.round(Number(itemForm.value.cashYuan)*100), unitsPrice: itemForm.value.unitsPrice === '' ? null : Number(itemForm.value.unitsPrice), drinkCardItemId:null }] : []
    const body:any = { categoryId:itemForm.value.categoryId || null, itemType:itemForm.value.itemType, name:itemForm.value.name, description:itemForm.value.description, iconUrl:itemForm.value.iconUrl, sellStatus:Number(itemForm.value.sellStatus), sort:Number(itemForm.value.sort)||0, skus, components:itemForm.value.itemType==='PACKAGE' ? itemForm.value.components : [] }
    body.optionGroups = (itemForm.value.optionGroups||[]).map((g:any)=>({name:g.name,selectionType:Number(g.selectionType)||1,sort:Number(g.sort)||0,values:String(g.values||'').split('\n').map((v:string)=>v.trim()).filter(Boolean)}))
    const r = editingItem.value ? await http.patch<ApiResult<any>>(`/v1/catalog/items/${editingItem.value.id}`, body) : await http.post<ApiResult<any>>('/v1/catalog/items', body)
    if (r.code !== 0) throw new Error(r.message); itemModal.value=false; msg.value='商品已保存'; await load()
  } catch (e) { err.value = e instanceof Error ? e.message : '保存失败' }
}
async function disable(i:any) { if (!window.confirm(`确认下架「${i.name}」？历史订单不受影响。`)) return; try { const r=await http.delete<ApiResult<any>>(`/v1/catalog/items/${i.id}`); if(r.code!==0) throw new Error(r.message); msg.value='商品已下架'; await load() } catch(e){ err.value=e instanceof Error?e.message:'下架失败' } }
async function move(i:any, delta:number) {
  const list = filtered.value; const idx=list.findIndex(x=>x.id===i.id); const other=list[idx+delta]; if(!other) return
  const a=i.sort ?? idx*10, b=other.sort ?? (idx+delta)*10
  try { await http.patch(`/v1/catalog/items/${i.id}/sort`,{sort:b}); await http.patch(`/v1/catalog/items/${other.id}/sort`,{sort:a}); await load() } catch(e){ err.value=e instanceof Error?e.message:'排序失败' }
}
function addSpec(){ itemForm.value.optionGroups.push({name:'',selectionType:1,values:'',sort:(itemForm.value.optionGroups.length+1)*10}) }
function removeSpec(i:number){ itemForm.value.optionGroups.splice(i,1) }
function addProductSku(){ productSkus.value.push({skuCode:'',specText:'',cardPrice:'',drinkCardItemId:drinkCards.value[0]?.id ?? null}) }
function removeProductSku(i:number){ productSkus.value.splice(i,1) }
function addComponent() { itemForm.value.components.push({ compItemId:currencyItems.value[0]?.id || null, compType:currencyItems.value[0]?.itemType === 'GAME_CARD' ? 'GAME_CARD' : (currencyItems.value[0]?.itemType || 'DRINK_CARD'), quantity:1, expireDays:30 }) }
function removeComponent(i:number){ itemForm.value.components.splice(i,1) }
function chooseUpload(target:'item' = 'item'){ uploadTarget.value=target; uploadInput.value?.click() }
async function onFile(e:Event) {
  const input=e.target as HTMLInputElement
  const file=input.files?.[0]; if(!file) return
  uploadBusy.value=true; err.value=''; msg.value=''
  const fd=new FormData(); fd.append('file',file)
  try {
    const token=sessionStorage.getItem('somtop.accessToken')||''
    const res=await fetch('/api/v1/files',{method:'POST',headers:{Authorization:`Bearer ${token}`},body:fd})
    const j=await res.json().catch(()=>({}))
    if(!res.ok || j.code!==0) throw new Error(j.message || (res.status===413 ? '图片超过 5MB' : '上传失败'))
    itemForm.value.iconUrl=j.data.url
    msg.value='图片已上传'
  } catch(e){ err.value=e instanceof Error?e.message:'上传失败' }
  finally { uploadBusy.value=false; input.value='' }
}
onMounted(async()=>{ const cached=readCatalogCache(); if(cached) load(); else await load() })
</script>

<template>
  <div>
    <input ref="uploadInput" type="file" accept="image/png,image/jpeg,image/webp" style="display:none" @change="onFile" />
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="tabs"><button :class="{on:tab==='catalog'}" @click="tab='catalog'">商品目录</button><button :class="{on:tab==='card'}" @click="tab='card'">酒卡</button><span class="st-spacer"/><button class="st-btn ghost sm" @click="load">刷新</button></div>
      <div v-if="tab==='catalog'" class="catalog-grid">
        <aside class="cat-side">
          <div class="st-panel-head" style="margin-bottom:8px"><h2>商品品类</h2></div>
          <button class="cat-item" :class="{on:activeCat===null}" @click="activeCat=null"><span>全部商品</span><b>{{ productItems.length }}</b></button>
          <button class="cat-item" v-for="c in visibleCategories" :key="c.id" :class="{on:activeCat===c.id}" @click="activeCat=c.id"><span>{{ c.name }}</span><b>{{ count(c.id) }}</b></button>
          <div class="st-tiny" style="margin-top:10px">固定品类：套餐 / 精酿 / 啤酒 / 软饮 / 食品</div>
        </aside>
        <section class="items-side">
          <div class="st-panel-head"><div><h2>{{ activeCat===null ? '全部商品' : visibleCategories.find(c=>c.id===activeCat)?.name }} <span class="st-tiny">{{ filtered.length }} 项</span></h2></div><div class="st-inline"><input class="st-input" placeholder="搜索商品" style="width:160px" /><button class="st-btn primary sm" @click="openItem()">+ 新增商品</button></div></div>
          <div class="st-table-wrap"><table class="st-table"><thead><tr><th>顺序</th><th>图标</th><th>商品名称</th><th>简介</th><th title="套餐使用现金价">现金价</th><th title="普通商品使用酒卡价">酒卡价</th><th>状态</th><th>操作</th></tr></thead><tbody>
            <tr v-for="(i,idx) in filtered" :key="i.id"><td><button class="sortbtn" :disabled="idx===0" @click="move(i,-1)">▲</button><button class="sortbtn" :disabled="idx===filtered.length-1" @click="move(i,1)">▼</button></td><td><div class="icon-box"><img v-if="i.iconUrl" :src="i.iconUrl" alt="" /><span v-else>♠</span></div></td><td><b>{{ i.name }}</b><div class="st-tiny">{{ i.itemType }}</div></td><td class="desc">{{ i.description || '—' }}</td><td>{{ i.itemType==='PACKAGE' ? money(i.skus?.[0]?.cashPriceCent) : '—' }}</td><td>{{ i.itemType==='PRODUCT' ? ((i.skus?.length || 0)>1 ? `${i.skus.length} 个规格` : units(i.skus?.[0]?.unitsPrice)) : '—' }}</td><td><span class="st-tag" :class="i.sellStatus===1?'green':'gray'">{{ sellText(i) }}</span></td><td><button class="st-btn link" @click="openItem(i)">编辑</button><button class="st-btn link" @click="openItem(i); chooseUpload('item')">上传图片</button><button v-if="i.itemType!=='GAME_CARD'" class="st-btn link danger-text" @click="disable(i)">删除</button><span v-else class="st-tiny" title="游戏卡是比赛入场凭证，不能删除">不可删除</span></td></tr>
          </tbody></table><div v-if="!filtered.length" class="st-empty" style="margin:12px">该品类暂无商品，点击「新增商品」开始配置。</div></div>
        </section>
      </div>
      <div v-else class="card-info">
        <div class="st-kicker">CORE ASSET</div><h2>本店酒卡</h2><p class="st-muted">当前门店唯一的核心计价资产；1000 Units = 1 张酒卡。</p>
        <div v-if="drinkCard" class="st-grid-2" style="margin-top:14px"><div class="st-panel inner"><div class="st-tiny">Item ID</div><b class="big">{{ drinkCard.id }}</b></div><div class="st-panel inner"><div class="st-tiny">状态</div><b class="big">{{ drinkCard.sellStatus===1?'启用':'停用' }}</b></div><div class="st-panel inner"><div class="st-tiny">名称</div><b>{{ drinkCard.name }}</b></div><div class="st-panel inner"><div class="st-tiny">用途</div><b>普通商品支付资产</b></div></div>
        <div v-else class="st-empty">尚未配置酒卡道具</div>
      </div>
    </div>


    <div v-if="itemModal" class="st-modal-bg" @click.self="itemModal=false"><div class="st-modal wide"><div class="st-panel-head"><h2>{{ editingItem?'编辑商品':'新增商品' }}</h2><button class="st-btn ghost sm" @click="itemModal=false">关闭</button></div>
      <p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p><p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p>
      <div class="form-grid"><div class="form-row"><label>所属品类</label><select v-model.number="itemForm.categoryId" class="st-select"><option :value="null">未分类</option><option v-for="c in visibleCategories" :key="c.id" :value="c.id">{{ c.name }}</option></select></div><div class="form-row"><label>商品类型</label><select v-model="itemForm.itemType" class="st-select" :disabled="['GAME_CARD','DRINK_CARD'].includes(editingItem?.itemType)"><option value="PRODUCT">普通商品</option><option v-if="editingItem?.itemType==='GAME_CARD'" value="GAME_CARD">游戏卡</option><option v-if="editingItem?.itemType==='DRINK_CARD'" value="DRINK_CARD">酒卡</option><option value="PACKAGE">套餐</option></select></div></div>
      <div class="form-row"><label>商品名称</label><input v-model="itemForm.name" class="st-input" maxlength="40" placeholder="商品名称"/></div>
      <div class="form-row"><label>商品简介</label><textarea v-model="itemForm.description" class="st-input" maxlength="120" placeholder="商品简介" style="height:60px;width:100%;padding:8px"/></div>
      <div v-if="editingItem?.itemType==='GAME_CARD'" class="st-tiny" style="margin-bottom:8px">游戏卡是比赛入场凭证，不能修改类型或停用。</div>
      <div v-if="itemForm.itemType==='PRODUCT'" class="st-panel inner"><div class="st-panel-head"><b>饮品规格与酒卡价</b><button class="st-btn ghost sm" @click="addProductSku">+ 新增规格</button></div><div class="st-tiny">按张填写酒卡价（0.5 张一档）；每个规格单独设价，编辑时会保留全部规格。</div><div v-for="(s,idx) in productSkus" :key="idx" class="product-sku"><div class="st-panel-head"><b>规格 {{ idx+1 }}</b><button class="st-btn link danger-text" @click="removeProductSku(idx)">删除规格</button></div><div class="form-grid"><div class="form-row"><label>规格编码（选填）</label><input v-model="s.skuCode" class="st-input" maxlength="40" placeholder="可留空"/><div class="st-tiny" style="margin-top:4px">内部识别用，例如 WATER-500ML；留空会自动生成，不展示给顾客。</div></div><div class="form-row"><label>规格说明（选填）</label><input v-model="s.specText" class="st-input" maxlength="60" placeholder="如：大杯"/><div class="st-tiny" style="margin-top:4px">如大杯 / 500ml / 整瓶；顾客点单时显示这段文字，留空显示“标准规格”。</div></div><div class="form-row"><label>每件酒卡价（张）</label><input v-model="s.cardPrice" class="st-input" type="number" min="0.5" step="0.5" placeholder="例如 1 或 1.5"/><div class="st-tiny" style="margin-top:4px">按张填写，每次加 0.5 张；顾客点单时按此扣减。</div></div><div class="form-row"><label>结算酒卡</label><select v-model.number="s.drinkCardItemId" class="st-select"><option :value="null">请选择酒卡</option><option v-for="card in drinkCards" :key="card.id" :value="card.id">{{ card.name }} · ID {{ card.id }}</option></select></div></div></div></div>
      <div v-if="itemForm.itemType!=='PRODUCT'" class="form-grid"><div class="form-row"><label>现金售价（元）</label><input v-model="itemForm.cashYuan" class="st-input" type="number" placeholder="套餐使用；饮品禁止现金价"/></div><div class="form-row"><label>每件酒卡价（Units）</label><input v-model="itemForm.unitsPrice" class="st-input" type="number" min="1" step="1" placeholder="1000=1 张"/></div></div>
      <div class="form-grid"><div class="form-row"><label>商品图片</label><div class="st-inline"><input v-model="itemForm.iconUrl" class="st-input" placeholder="图片 URL 或上传"/><button class="st-btn ghost sm" :disabled="uploadBusy" @click="chooseUpload('item')">{{ uploadBusy ? '上传中…' : '上传' }}</button><img v-if="itemForm.iconUrl" class="item-image-preview" :src="itemForm.iconUrl" alt="商品图片预览"/></div><div class="st-tiny" style="margin-top:4px">支持 PNG / JPEG / WebP，最大 5MB；上传后会在这里显示缩略图。</div></div><div class="form-row"><label>排序</label><input v-model.number="itemForm.sort" class="st-input" type="number"/></div></div>
      <div class="st-inline" style="margin:8px 0"><label class="st-tiny"><input v-model="itemForm.sellStatus" type="checkbox" :true-value="1" :false-value="0" :disabled="editingItem?.itemType==='GAME_CARD'"/> {{ editingItem?.itemType==='GAME_CARD' ? '入场凭证始终启用' : '是否售卖' }}</label></div>
      <div v-if="itemForm.itemType!=='PACKAGE'" class="st-panel inner"><div class="st-panel-head"><b>商品规格</b><button class="st-btn ghost sm" @click="addSpec">+ 新增规格组</button></div><div v-for="(g,idx) in itemForm.optionGroups" :key="idx" class="spec-row"><input v-model="g.name" class="st-input" placeholder="规格名，如：杯型"/><select v-model.number="g.selectionType" class="st-select"><option :value="1">单选</option><option :value="2">多选</option></select><textarea v-model="g.values" class="st-input" placeholder="规格值，每行一项&#10;例如：&#10;小杯&#10;大杯" style="height:58px;flex:1;min-width:150px;padding:7px"></textarea><button class="st-btn link" @click="removeSpec(idx)">删除</button></div><div v-if="!itemForm.optionGroups.length" class="st-tiny">当前商品无规格，可直接加入购物车。配置后客户端需先选规格再加入购物车。</div></div>
      <div v-if="itemForm.itemType==='PACKAGE'" class="st-panel inner"><div class="st-panel-head"><b>套餐内容 / 商品规格</b><button class="st-btn ghost sm" @click="addComponent">+ 添加内容</button></div><div v-for="(c,idx) in itemForm.components" :key="idx" class="st-inline" style="margin:6px 0"><select v-model.number="c.compItemId" class="st-select"><option v-for="x in currencyItems" :key="x.id" :value="x.id">{{ x.name }} ({{ x.itemType }})</option></select><input v-model.number="c.quantity" class="st-input" type="number" style="width:80px" placeholder="数量"/><input v-model.number="c.expireDays" class="st-input" type="number" style="width:90px" placeholder="有效天数"/><button class="st-btn link" @click="removeComponent(idx)">删除</button></div><div v-if="!itemForm.components.length" class="st-tiny">暂未添加内容；保存后为普通商品。</div></div>
      <button class="st-btn primary" style="margin-top:14px;width:100%" @click="saveItem">保存</button>
    </div></div>
  </div>
</template>

<style scoped>
.product-sku{padding:10px 0;border-top:1px solid var(--st-border);margin-top:10px}
.tabs{display:flex;gap:4px;border-bottom:1px solid var(--st-border);margin-bottom:14px;align-items:center}.tabs button{border:0;background:transparent;color:var(--st-muted);padding:8px 14px;border-bottom:2px solid transparent}.tabs button.on{color:var(--st-text);border-bottom-color:var(--st-accent)}.st-spacer{flex:1}.catalog-grid{display:grid;grid-template-columns:220px 1fr;gap:14px}.cat-side{border-right:1px solid var(--st-border);padding-right:12px}.cat-item{display:flex;align-items:center;gap:6px;width:100%;border:0;background:transparent;color:var(--st-muted);padding:8px 6px;border-radius:5px;text-align:left;font-size:12px}.cat-item span{flex:1}.cat-item b{font-size:10px;color:var(--st-muted-2);font-weight:400}.cat-item.on{background:var(--st-accent-soft);color:var(--st-text)}.cat-item i{font-style:normal;font-size:11px;color:var(--st-muted-2)}.items-side{min-width:0}.icon-box{width:36px;height:36px;border-radius:4px;border:1px solid var(--st-border);display:grid;place-items:center;overflow:hidden;background:#0b0b0b;color:#5a4a30}.icon-box img{width:100%;height:100%;object-fit:cover}.item-image-preview{width:56px;height:56px;object-fit:cover;border:1px solid var(--st-border);border-radius:6px;background:#0b0b0b;flex:none}.desc{max-width:220px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.sortbtn{border:1px solid var(--st-border);background:#0b0b0b;color:var(--st-muted);border-radius:3px;padding:1px 4px;font-size:9px;margin-right:2px}.danger-text{color:#f08a8f!important}.card-info .st-panel.inner{padding:12px}.big{font-size:22px;display:block;margin-top:3px}.spec-row{display:flex;gap:6px;align-items:flex-start;margin:6px 0}.spec-row .st-input{width:140px}.form-row{margin-bottom:10px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}.st-modal-bg{position:fixed;inset:0;background:#000000d9;z-index:80;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(560px,100%);max-height:90vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.st-modal.wide{width:min(760px,100%)}textarea.st-input{resize:vertical}@media(max-width:900px){.catalog-grid{grid-template-columns:1fr}.cat-side{border-right:0;border-bottom:1px solid var(--st-border);padding-bottom:10px}.form-grid{grid-template-columns:1fr}}
</style>
