<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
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
const msg = ref(''); const err = ref('')
const fileInput = ref<HTMLInputElement|null>(null)
const categoryLabel = (c:any) => c==='MATCH'?'比赛':c==='MEMBER'?'会员':'通用'
const typeLabel = (t:any) => ({TICKET:'酒水券',DRINK_CARD:'酒卡',PACKAGE:'套餐',PHYSICAL:'实物',PRODUCT:'商品'} as any)[t] || t
const giftRows = computed(()=>gifts.value.filter(g=>Number(g.status)===(cat.value==='active'?1:0) && (!category.value || (g.category||'GENERAL')===category.value)))
const itemOptions = computed(()=>[...items.value.map(i=>({value:i.id,label:`${i.name}（${i.itemType}）`,type:i.itemType})),...products.value.map(p=>({value:p.id,label:`${p.name}（实物）`,type:'PHYSICAL'}))])
async function load(){
  err.value=''
  try { const [g,p,c]=await Promise.all([http.get<ApiResult<any[]>>('/v1/gifts'),http.get<ApiResult<any[]>>('/v1/gifts/reward-products'),http.get<ApiResult<any>>('/v1/catalog')]); if(g.code!==0) throw new Error(g.message); gifts.value=g.data||[]; products.value=p.code===0?p.data||[]:[]; items.value=c.code===0?c.data.items||[]:[] } catch(e){ err.value=e instanceof Error?e.message:'加载失败' }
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
function openNew(){ editing.value=null; form.value={name:'',category:'GENERAL',description:'',iconUrl:'',unit:'份',status:Number(cat.value==='active'),contents:[]}; modal.value=true }
function openEdit(g:any){ editing.value=g; form.value={name:g.name,category:g.category||'GENERAL',description:g.description||'',iconUrl:g.iconUrl||'',unit:g.unit||'份',status:Number(g.status)||0,contents:(g.contents||[]).map((c:any)=>({...c}))}; modal.value=true }
function addContent(){ form.value.contents.push({rewardType:'TICKET',rewardItemId:itemOptions.value[0]?.value||null,quantity:1,expireDays:30}) }
function removeContent(i:number){ form.value.contents.splice(i,1) }
function chooseIcon(){ fileInput.value?.click() }
async function onFile(e:Event){ const f=(e.target as HTMLInputElement).files?.[0]; if(!f)return; const fd=new FormData(); fd.append('file',f); try { const token=sessionStorage.getItem('somtop.accessToken')||''; const res=await fetch('/api/v1/files',{method:'POST',headers:{Authorization:`Bearer ${token}`},body:fd}); const j=await res.json(); if(j.code!==0) throw new Error(j.message); form.value.iconUrl=j.data.url; msg.value='图标已上传' } catch(e){ err.value=e instanceof Error?e.message:'上传失败' } }
async function save(){
  if(!form.value.name.trim()){err.value='请输入礼包名称';return}
  const body={...form.value,contents:form.value.contents.map((c:any)=>({rewardType:c.rewardType,rewardItemId:Number(c.rewardItemId),quantity:Number(c.quantity),expireDays:Number(c.expireDays||0)}))}
  try { const r=editing.value?await http.put<ApiResult<any>>(`/v1/gifts/${editing.value.id}`,body):await http.post<ApiResult<any>>('/v1/gifts',body); if(r.code!==0) throw new Error(r.message); modal.value=false; msg.value='礼包已保存'; await load() } catch(e){ err.value=e instanceof Error?e.message:'保存失败' }
}
onMounted(load)
</script>

<template>
  <div>
    <input ref="fileInput" type="file" accept="image/png,image/jpeg,image/webp" style="display:none" @change="onFile"/>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><div><h2>礼包管理</h2><span class="st-tiny">管理礼包内容、奖励物品与库存</span></div><div class="st-inline"><button class="st-btn ghost sm" @click="load">刷新</button><button v-if="tab==='gifts'" class="st-btn ghost sm" @click="loadPanel('holdings')">持有明细</button><button v-if="tab==='gifts'" class="st-btn ghost sm" @click="loadPanel('records')">变动记录</button><button v-if="tab==='gifts'" class="st-btn primary sm" @click="openNew">+ 新增礼包</button></div></div>
      <div class="tabs"><button :class="{on:tab==='gifts'}" @click="tab='gifts'">礼包</button><button :class="{on:tab==='rewards'}" @click="tab='rewards'">奖励物品</button></div>
      <template v-if="tab==='gifts'"><div class="st-inline sub"><button :class="{on:cat==='active'}" @click="cat='active'">启用中 {{ gifts.filter(g=>Number(g.status)===1).length }}</button><button :class="{on:cat==='disabled'}" @click="cat='disabled'">已停用 {{ gifts.filter(g=>Number(g.status)!==1).length }}</button><span class="st-spacer"/><select v-model="category" class="st-select"><option value="">全部分类</option><option value="GENERAL">通用</option><option value="MATCH">比赛</option><option value="MEMBER">会员</option></select></div>
        <div class="st-table-wrap"><table class="st-table"><thead><tr><th>名称</th><th>分类</th><th>简介</th><th>单位</th><th>持有人数</th><th>持有份数</th><th>状态</th><th>操作</th></tr></thead><tbody>
          <tr v-for="g in giftRows" :key="g.id"><td><div class="gift-name"><img v-if="g.iconUrl" :src="g.iconUrl" alt=""/><b>{{ g.name }}</b></div></td><td>{{ categoryLabel(g.category) }}</td><td>{{ g.description || '—' }}</td><td>{{ g.unit || '—' }}</td><td>{{ g.holderCount || 0 }}</td><td>{{ g.heldQuantity || 0 }}</td><td><span class="st-tag" :class="Number(g.status)===1?'green':'gray'">{{ Number(g.status)===1?'启用':'停用' }}</span></td><td><button class="st-btn link" @click="openEdit(g)">编辑</button></td></tr>
        </tbody></table><div v-if="!giftRows.length" class="st-empty" style="margin:12px">暂无礼包</div></div>
      </template>
      <template v-else><div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>名称</th><th>单位</th><th>库存</th><th>允许兑换</th><th>状态</th></tr></thead><tbody><tr v-for="p in products" :key="p.id"><td>{{ p.id }}</td><td><b>{{ p.name }}</b></td><td>{{ p.unit || '—' }}</td><td>{{ p.stock }}</td><td>{{ p.allowRedeem===1?'是':'否' }}</td><td><span class="st-tag" :class="p.status===1?'green':'gray'">{{ p.status===1?'启用':'停用' }}</span></td></tr></tbody></table><div v-if="!products.length" class="st-empty" style="margin:12px">暂无奖励物品</div></div></template>
    </div>

    <div v-if="modal" class="st-modal-bg" @click.self="modal=false"><div class="st-modal"><div class="st-panel-head"><h2>{{ editing?'编辑礼包':'新增礼包' }}</h2><button class="st-btn ghost sm" @click="modal=false">关闭</button></div>
      <div class="form-grid"><div class="form-row"><label>名称</label><input v-model="form.name" class="st-input" maxlength="80"/></div><div class="form-row"><label>分类</label><select v-model="form.category" class="st-select"><option value="GENERAL">通用</option><option value="MATCH">比赛</option><option value="MEMBER">会员</option></select></div></div>
      <div class="form-row"><label>简介</label><textarea v-model="form.description" class="st-input" style="height:54px;width:100%;padding:7px" maxlength="255"></textarea></div>
      <div class="form-grid"><div class="form-row"><label>单位</label><input v-model="form.unit" class="st-input" placeholder="份 / 瓶 / 张"/></div><div class="form-row"><label>状态</label><select v-model.number="form.status" class="st-select"><option :value="1">启用</option><option :value="0">停用</option></select></div></div>
      <div class="form-row"><label>图标</label><div class="st-inline"><input v-model="form.iconUrl" class="st-input" placeholder="图片 URL"/><button class="st-btn ghost sm" @click="chooseIcon">上传图片</button></div></div>
      <div class="contents-title"><b>礼包内容（玩家每次任选一种）</b><button class="st-btn ghost sm" @click="addContent">+ 添加奖励</button></div>
      <div v-for="(c,i) in form.contents" :key="i" class="content-row"><select v-model="c.rewardType" class="st-select"><option value="TICKET">酒水券</option><option value="DRINK_CARD">酒卡</option><option value="PACKAGE">套餐</option><option value="PHYSICAL">实物</option></select><select v-model.number="c.rewardItemId" class="st-select wide"><option v-for="o in itemOptions" :key="o.value" :value="o.value">{{ o.label }}</option></select><input v-model.number="c.quantity" type="number" min="1" class="st-input tiny" placeholder="数量"/><input v-model.number="c.expireDays" type="number" min="0" class="st-input tiny" placeholder="有效天数"/><button class="st-btn link danger-text" @click="removeContent(i)">删除</button></div>
      <div v-if="!form.contents.length" class="st-tiny" style="margin-bottom:8px">尚未添加奖励内容</div>
      <button class="st-btn primary" style="width:100%;margin-top:8px" @click="save">保存</button>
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
.tabs{display:flex;gap:4px;border-bottom:1px solid var(--st-border);margin-bottom:10px}.tabs button{border:0;background:transparent;color:var(--st-muted);padding:8px 14px;border-bottom:2px solid transparent;font-size:12px}.tabs button.on{color:var(--st-text);border-bottom-color:var(--st-accent)}.sub{display:flex;gap:6px;align-items:center;margin-bottom:10px;font-size:11px}.sub button{border:1px solid var(--st-border);background:transparent;color:var(--st-muted);border-radius:4px;padding:5px 9px;font-size:11px}.sub button.on{background:var(--st-accent-soft);color:var(--st-text);border-color:var(--st-accent)}.st-spacer{flex:1}.panel-filter{margin-bottom:10px;flex-wrap:wrap}.minus{color:#f08a8f}.gift-name{display:flex;align-items:center;gap:7px}.gift-name img{width:30px;height:30px;object-fit:cover;border-radius:4px;border:1px solid var(--st-border)}.form-row{margin-bottom:9px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}.st-modal-bg{position:fixed;inset:0;background:#000000d9;z-index:80;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(700px,100%);max-height:92vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.contents-title{display:flex;justify-content:space-between;align-items:center;font-size:11px;color:var(--st-gold,#c9aa6e);border-top:1px solid var(--st-border);padding-top:8px;margin-top:4px}.content-row{display:flex;gap:5px;align-items:center;margin-bottom:6px}.content-row .st-select{width:110px}.content-row .wide{flex:1}.content-row .tiny{width:80px}.danger-text{color:#f08a8f!important}@media(max-width:700px){.form-grid{grid-template-columns:1fr}.content-row{flex-wrap:wrap}}
</style>
