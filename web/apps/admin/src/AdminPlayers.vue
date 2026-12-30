<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import DateTimePicker from '@somtop/ui/src/DateTimePicker.vue'
const props = defineProps<{ mode: string; sid?: string; permissions?: string[] }>()
const emit = defineEmits<{ 'open-assets': [sid: string] }>()
const players = ref<any[]>([]); const total = ref(0); const listPage = ref(1); const pageSize = 20
const filters = ref({ sid:'', name:'', phone:'' })
const assets = ref<any>(null); const logs = ref<any[]>([]); const logType = ref<'wallet'|'item'>('wallet')
const msg = ref(''); const err = ref(''); const loading = ref(false)
const modal = ref(false); const form = ref({ name: '', phone: '' })
const editOpen = ref(false); const editSaving = ref(false); const editErr = ref('')
const customerAccount = ref<any>(null); const customerAccountLoading = ref(false); const customerAccountErr = ref('')
const resetPwdOpen = ref(false); const resetPwd = ref(''); const resetPwdConfirm = ref(''); const resetPwdErr = ref(''); const resetPwdSaving = ref(false)
const canResetCustomerPassword = computed(()=> (props.permissions || []).includes('customer:password:reset'))
const canAdjustAssetExpiry = computed(()=> { const p=props.permissions || []; return p.includes('player:asset:expiry') || p.includes('*:*:*') })
const PASSWORD_RULE = '密码须为 8-32 位，同时包含大写字母、小写字母和数字，不能包含空格'
function validPassword(value:string){ return /^(?=.*[A-Z])(?=.*[a-z])(?=.*[0-9])\S{8,32}$/.test(value || '') }
const editForm = ref<any>({ sid:'', name:'', phone:'', specialScore:0, specialDelta:0 })
const searchSid = ref(''); const tab = ref('overview')
const wallet = ref({ direction:'CREDIT', amount:0, principal:0, bonus:0, reason:'' })
const itemGame = ref({ direction:'CREDIT', quantity:1, reason:'' })
const itemDrink = ref({ direction:'CREDIT', quantity:1, reason:'' })
const adjustConfirm = ref<any>(null)
const adjustSaving = ref(false)
const adjustErr = ref('')
const expiryBatch = ref<any>(null); const expiryDate = ref(''); const expirySaving = ref(false); const expiryErr = ref('')
const catalogItems = ref<any[]>([])
const rankInfo = ref<any>(null)
const transactions = ref<any>(null)
const giftVouchers = ref<any[]>([]); const giftOptions = ref<any[]>([]); const giftLoadErr = ref('')
const giftIssueOpen = ref(false); const giftSaving = ref(false); const giftIssueErr = ref(''); const giftIssueKey = ref('')
const giftForm = ref<any>({ giftId:null,quantity:1,reason:'',expireDays:30 })
const canIssueGift = computed(()=>{ const p=props.permissions||[]; return p.includes('gift:issue') || p.includes('*:*:*') })
const tabs = [
  {key:'overview',label:'资产概览'},{key:'transactions',label:'消费与收款'},
  {key:'gameBatches',label:'游戏卡批次'},{key:'gameLogs',label:'游戏卡流水'},
  {key:'drinkBatches',label:'酒卡批次'},{key:'drinkLogs',label:'酒卡流水'},
  {key:'rankLogs',label:'排位流水'},{key:'gifts',label:'礼包'}
]
const isAssets = computed(() => props.mode === 'assets')
const gameCardItemId = computed(() => catalogItems.value.find(i=>i.itemType==='GAME_CARD')?.id || 1201)
const drinkCardItemId = computed(() => catalogItems.value.find(i=>i.itemType==='DRINK_CARD')?.id || 1003)
const gameCardIds = computed(() => new Set(catalogItems.value.filter(i=>i.itemType==='GAME_CARD').map(i=>Number(i.id))))
const drinkCardIds = computed(() => new Set(catalogItems.value.filter(i=>i.itemType==='DRINK_CARD').map(i=>Number(i.id))))
const gameCardBatches = computed(() => (assets.value?.itemBatches || []).filter((b:any)=>b.itemType==='GAME_CARD' || gameCardIds.value.has(Number(b.itemId))))
const drinkCardBatches = computed(() => (assets.value?.itemBatches || []).filter((b:any)=>b.itemType==='DRINK_CARD' || drinkCardIds.value.has(Number(b.itemId))))
const gameCards = computed(() => gameCardBatches.value.reduce((s:number,b:any)=>s+(b.remaining||0),0))
const drinkCards = computed(() => drinkCardBatches.value.reduce((s:number,b:any)=>s+(b.remaining||0),0)/1000)
const gameCardLogs = computed(() => logs.value.filter((l:any)=>gameCardIds.value.has(Number(l.itemId))))
const drinkCardLogs = computed(() => logs.value.filter((l:any)=>drinkCardIds.value.has(Number(l.itemId))))
function earliestExpiry(batches:any[]) { const dates=batches.map(b=>b.expireAt).filter(Boolean).map(x=>new Date(String(x).replace(' ','T')).getTime()).filter(Number.isFinite); return dates.length?new Date(Math.min(...dates)).toISOString():null }
const gameCardExpiry = computed(() => earliestExpiry(gameCardBatches.value))
const drinkCardExpiry = computed(() => earliestExpiry(drinkCardBatches.value))
function expiryText(value:any) { if(!value) return '长期有效'; return String(value).replace('T',' ').slice(0,10) }
const debt = computed(() => (assets.value?.debts || []).filter((d:any)=>d.status===0).reduce((s:number,d:any)=>s+d.amountCent-d.paidCent,0))
const playerName = computed(() => assets.value?.player?.name || '—')
const playerSid = computed(() => assets.value?.player?.sid || '')

function txKind(row:any) {
  if(row.kind==='PAYMENT') return '收款'
  if(row.kind==='REFUND') return '退款'
  return row.deliveryType==='PACKAGE_POS' || row.deliveryType==='PACKAGE_ONLINE' ? '套餐消费' : row.deliveryType==='DRINK_CARD' ? '酒水消费' : '订单消费'
}
function txStatus(row:any) {
  if(row.kind==='PAYMENT') return ({0:'待确认',1:'已确认',2:'已作废',3:'已退款'} as any)[row.status] || '—'
  if(row.kind==='REFUND') return ({1:'已退款'} as any)[row.status] || '—'
  return ({0:'待处理',1:'配送中',2:'已完成',3:'已关闭',4:'已退款'} as any)[row.status] || '—'
}
function txAmount(row:any) { const n=Number(row.amountCent||0); return `${n<0?'-':''}${money(Math.abs(n))}` }
function txMethod(row:any) { const m = row.method ? ({LAKALA:'在线支付',MOCK:'模拟支付'} as any)[row.method] || row.method : ''; return m || (row.deliveryType==='PACKAGE_POS' ? 'POS' : row.deliveryType==='PACKAGE_ONLINE' ? '在线支付' : row.deliveryType==='DRINK_CARD' ? '酒卡' : '—') }
async function loadList(reset = false) {
  if (reset) listPage.value = 1
  err.value=''; loading.value=true
  try {
    const q = new URLSearchParams({ page:String(listPage.value), pageSize:String(pageSize) })
    if (filters.value.sid.trim()) q.set('sid', filters.value.sid.trim())
    if (filters.value.name.trim()) q.set('name', filters.value.name.trim())
    if (filters.value.phone.trim()) q.set('phone', filters.value.phone.trim())
    const r=await http.get<ApiResult<any>>(`/v1/players/overview?${q.toString()}`)
    if(r.code!==0) throw new Error(r.message)
    players.value=r.data.rows; total.value=r.data.total
  } catch(e){ err.value=e instanceof Error?e.message:'加载失败' } finally { loading.value=false }
}
function totalPages(){ return Math.max(1, Math.ceil(total.value / pageSize)) }
function changePage(delta:number){ const next=listPage.value+delta; if(next<1||next>totalPages()) return; listPage.value=next; loadList() }
function resetFilters(){ filters.value={sid:'',name:'',phone:''}; loadList(true) }
async function loadCatalog() {
  try { const r=await http.get<ApiResult<any>>('/v1/catalog'); if(r.code===0) catalogItems.value=r.data.items || [] } catch { /* keep fallback IDs */ }
}
async function loadAssets(sid: string) {
  if (!sid) return
  err.value=''; loading.value=true; searchSid.value=sid
  try {
    const [r, rank, tx] = await Promise.all([
      http.get<ApiResult<any>>(`/v1/players/${sid}/assets`),
      http.get<ApiResult<any>>(`/v1/players/${sid}/rank`),
      http.get<ApiResult<any>>(`/v1/players/${sid}/transactions?page=1&pageSize=50`)
    ])
    if(r.code!==0) throw new Error(r.message)
    assets.value=r.data; rankInfo.value=rank.code===0 ? rank.data : null; transactions.value=tx.code===0 ? tx.data : null
    await Promise.all([loadLogs('item'),loadPlayerGifts(sid)])
  } catch(e){ err.value=e instanceof Error?e.message:'加载失败'; assets.value=null; rankInfo.value=null; transactions.value=null } finally { loading.value=false }
}
async function loadPlayerGifts(sid:string){
  giftLoadErr.value=''
  try {
    const [v,g]=await Promise.all([
      http.get<ApiResult<any[]>>(`/v1/gifts/vouchers?playerSid=${encodeURIComponent(sid)}`),
      http.get<ApiResult<any[]>>('/v1/gifts')
    ])
    if(v.code!==0) throw new Error(v.message)
    giftVouchers.value=v.data||[]
    giftOptions.value=g.code===0?(g.data||[]).filter((x:any)=>Number(x.status)===1):[]
  } catch(e){ giftVouchers.value=[]; giftLoadErr.value=e instanceof Error?e.message:'礼包加载失败' }
}
function giftContent(v:any){
  if(v.selected?.length) return `已选：${v.selected.join('、')}`
  if(v.choice) return `${(v.choice.options||[]).join(' / ')}（任选 ${v.choice.count} 件）`
  return (v.contents||[]).map((c:any)=>{
    const item=catalogItems.value.find(i=>Number(i.id)===Number(c.rewardItemId))
    const name=item?.name||`${c.rewardType||'物品'} #${c.rewardItemId}`
    return `${name} × ${c.quantity}${c.rewardType==='DRINK_CARD'?' Units':c.rewardType==='GAME_CARD'?' 张':''}`
  }).join(' / ') || '历史内容未完整留存'
}
function giftStatus(v:any){
  if(Number(v.status)===0 && v.expireAt && new Date(String(v.expireAt).replace(' ','T')).getTime()<Date.now()) return '已过期'
  return ({0:'待领取',1:'已核销',2:'已过期',3:'已作废'} as any)[v.status] || '—'
}
function openGiftIssue(){
  if(!assets.value || !canIssueGift.value) return
  giftForm.value={giftId:giftOptions.value[0]?.id||null,quantity:1,reason:'',expireDays:30}
  giftIssueErr.value=''; giftIssueKey.value=idem('admin-gift-issue'); giftIssueOpen.value=true
}
function closeGiftIssue(){ if(giftSaving.value)return; giftIssueOpen.value=false; giftIssueErr.value='' }
async function submitGiftIssue(){
  if(giftSaving.value || !assets.value) return
  const quantity=Number(giftForm.value.quantity), expireDays=Number(giftForm.value.expireDays)
  if(!giftForm.value.giftId){giftIssueErr.value='请选择启用中的礼包';return}
  if(!Number.isInteger(quantity)||quantity<1||quantity>20){giftIssueErr.value='份数须为 1–20 的整数';return}
  if(!Number.isInteger(expireDays)||expireDays<1||expireDays>3650){giftIssueErr.value='有效天数须为 1–3650 天';return}
  if(!String(giftForm.value.reason||'').trim()){giftIssueErr.value='请填写发放原因';return}
  giftSaving.value=true; giftIssueErr.value=''
  try {
    const body={playerSid:assets.value.player.sid,quantity,expireDays,remark:String(giftForm.value.reason).trim()}
    const r=await http.post<ApiResult<any>>(`/v1/gifts/${giftForm.value.giftId}/issue`,body,{headers:{'Idempotency-Key':giftIssueKey.value}})
    if(r.code!==0) throw new Error(r.message)
    const codes=(r.data.vouchers||[r.data]).map((v:any)=>v.code).filter(Boolean)
    msg.value=`已发放 ${r.data.quantity||quantity} 份礼包${codes.length?'：'+codes.join('、'):''}`
    giftIssueOpen.value=false
    await loadPlayerGifts(assets.value.player.sid)
    tab.value='gifts'
  } catch(e){ giftIssueErr.value=e instanceof Error?e.message:'发放失败' }
  finally { giftSaving.value=false }
}
async function loadLogs(type: 'wallet'|'item') {
  logType.value=type
  if (!assets.value?.player?.sid) return
  try { const r=await http.get<ApiResult<any>>(`/v1/players/${assets.value.player.sid}/assets/logs?type=${type}&page=1&pageSize=50`); if(r.code===0) logs.value=r.data.rows || [] } catch { logs.value=[] }
}
async function create() {
  try { const r=await http.post<ApiResult<any>>('/v1/players',form.value); if(r.code!==0) throw new Error(r.message); modal.value=false; form.value={name:'',phone:''}; msg.value='玩家已创建'; await loadList(true) } catch(e){ err.value=e instanceof Error?e.message:'创建失败' }
}
async function loadCustomerAccount(sid:string) {
  customerAccountLoading.value=true; customerAccountErr.value=''; customerAccount.value=null
  try {
    const r=await http.get<ApiResult<any>>(`/v1/players/${sid}/customer-account`)
    if(r.code!==0) throw new Error(r.message)
    customerAccount.value=r.data
  } catch(e){ customerAccountErr.value=e instanceof Error?e.message:'顾客账号信息加载失败' }
  finally { customerAccountLoading.value=false }
}
function openEdit(p:any) {
  editForm.value={ sid:p.sid, name:p.name || '', phone:p.phone || '', specialScore:Number(p.specialScore || 0), specialDelta:0 }
  editErr.value=''; editOpen.value=true
  loadCustomerAccount(p.sid)
}
function openResetPwd(){
  if(!canResetCustomerPassword.value || !customerAccount.value?.linked) return
  resetPwd.value=''; resetPwdConfirm.value=''; resetPwdErr.value=''; resetPwdOpen.value=true
}
async function submitResetPwd(){
  if(resetPwdSaving.value) return
  resetPwdErr.value=''
  if(!validPassword(resetPwd.value)){ resetPwdErr.value=PASSWORD_RULE; return }
  if(resetPwd.value !== resetPwdConfirm.value){ resetPwdErr.value='两次输入的密码不一致'; return }
  resetPwdSaving.value=true
  try {
    const r=await http.post<ApiResult<any>>(`/v1/players/${editForm.value.sid}/customer-password/reset`,{password:resetPwd.value})
    if(r.code!==0) throw new Error(r.message)
    resetPwd.value=''; resetPwdConfirm.value=''; resetPwdOpen.value=false
    msg.value='顾客登录密码已重置'
    await loadCustomerAccount(editForm.value.sid)
  } catch(e){ resetPwdErr.value=e instanceof Error?e.message:'重置密码失败' }
  finally { resetPwdSaving.value=false }
}
async function saveEdit() {
  if(!editForm.value.name.trim()){ editErr.value='请输入玩家名称'; return }
  editSaving.value=true; editErr.value=''
  try {
    const delta=Number(editForm.value.specialDelta || 0)
    const r=await http.patch<ApiResult<any>>(`/v1/players/${editForm.value.sid}`,{name:editForm.value.name.trim(),phone:editForm.value.phone,specialScoreDelta:Number.isFinite(delta)?delta:0})
    if(r.code!==0) throw new Error(r.message)
    editOpen.value=false; msg.value='玩家已更新'; await loadList()
  } catch(e){ editErr.value=e instanceof Error?e.message:'更新失败' } finally { editSaving.value=false }
}
function stepSpecial(step:number) { editForm.value.specialDelta = Number(editForm.value.specialDelta || 0) + step }
function idem(p:string){return `${p}:${Date.now()}:${Math.random().toString(36).slice(2,8)}`}
async function adjustWallet() {
  try {
    const amount=Math.round(Number(wallet.value.amount)*100); if(!assets.value||amount<=0) throw new Error('请输入金额')
    const body:any={direction:wallet.value.direction,amountCent:amount,reason:wallet.value.reason}
    if(wallet.value.direction==='CREDIT'){ body.principalCent=Math.round(Number(wallet.value.principal)*100); body.bonusCent=Math.round(Number(wallet.value.bonus)*100); if(body.principalCent+body.bonusCent===0) body.principalCent=amount; if(body.principalCent+body.bonusCent!==amount) throw new Error('本金 + 赠金必须等于金额') }
    const r=await http.post<ApiResult<any>>(`/v1/players/${assets.value.player.sid}/wallet-adjustments`,body,{headers:{'Idempotency-Key':idem('admin-wallet')}}); if(r.code!==0) throw new Error(r.message); assets.value=r.data; msg.value='余额已调整'; await loadLogs('wallet')
  } catch(e){ err.value=e instanceof Error?e.message:'调整失败' }
}
function itemForm(kind:'game'|'drink') { return kind==='game' ? itemGame.value : itemDrink.value }
function directionText(value:string) { return value==='CREDIT' ? '增加' : '扣减' }

function openAdjustConfirm(kind:'game'|'drink') {
  err.value=''; adjustErr.value=''
  if(!assets.value){ err.value='请先加载玩家资产'; return }
  const form=itemForm(kind)
  const qty=Number(form.quantity)
  if(!Number.isFinite(qty) || qty<=0){ err.value='请输入大于 0 的数量'; return }
  if(kind==='game' && !Number.isInteger(qty)){ err.value='游戏卡数量必须为整数'; return }
  if(kind==='drink' && Math.abs(qty*2-Math.round(qty*2))>1e-9){ err.value='酒卡数量须为 0.5 张的倍数'; return }
  if(!String(form.reason || '').trim()){ err.value='请填写调整原因，原因会写入玩家资产流水'; return }
  const itemId=kind==='game'?Number(gameCardItemId.value):Number(drinkCardItemId.value)
  const item= catalogItems.value.find((i:any)=>Number(i.id)===itemId)
  adjustConfirm.value={
    kind,
    playerSid: assets.value.player.sid,
    playerName: assets.value.player.name || assets.value.player.sid,
    itemId,
    itemName: item?.name || (kind==='game' ? '游戏卡' : '酒卡'),
    direction: form.direction,
    quantity: qty,
    units: kind==='drink' ? Math.round(qty*1000) : Math.round(qty),
    reason: String(form.reason || '').trim()
  }
}
function openBatchExpiry(b:any){
  if(!canAdjustAssetExpiry.value) return
  expiryErr.value=''; expiryBatch.value=b
  expiryDate.value=b.expireAt ? String(b.expireAt).replace(' ','T').slice(0,10) : ''
}
function closeBatchExpiry(){ if(expirySaving.value) return; expiryBatch.value=null; expiryErr.value='' }
async function saveBatchExpiry(){
  if(!expiryBatch.value || expirySaving.value) return
  expirySaving.value=true; expiryErr.value=''
  try {
    const r=await http.patch<ApiResult<any>>(`/v1/players/${assets.value.player.sid}/item-batches/${expiryBatch.value.id}/expiry`,{expireDate: expiryDate.value || null})
    if(r.code!==0) throw new Error(r.message)
    assets.value=r.data; msg.value='卡批次有效期已更新'; expiryBatch.value=null; await loadLogs('item')
  } catch(e){ expiryErr.value=e instanceof Error?e.message:'有效期调整失败' }
  finally { expirySaving.value=false }
}

async function confirmAdjustItem() {
  if(!adjustConfirm.value || adjustSaving.value) return
  adjustSaving.value=true; adjustErr.value=''
  const c=adjustConfirm.value
  try {
    const r=await http.post<ApiResult<any>>(`/v1/players/${c.playerSid}/item-adjustments`,{itemId:c.itemId,direction:c.direction,quantity:c.units,reason:c.reason,expireDays:30},{headers:{'Idempotency-Key':idem('admin-item')}})
    if(r.code!==0) throw new Error(r.message)
    assets.value=r.data
    msg.value=c.kind==='game'?'游戏卡已调整':'酒卡已调整'
    adjustConfirm.value=null
    await loadLogs('item')
  } catch(e){ adjustErr.value=e instanceof Error?e.message:'调整失败' }
  finally { adjustSaving.value=false }
}
async function clearDebt(d:any) {
  const raw=window.prompt('清欠金额（元）',String((d.amountCent-d.paidCent)/100)); if(!raw) return
  try { const r=await http.post<ApiResult<any>>(`/v1/players/${assets.value.player.sid}/debts/${d.id}/clear`,{amountCent:Math.round(Number(raw)*100),remark:'后台清欠'}); if(r.code!==0) throw new Error(r.message); await loadAssets(assets.value.player.sid); msg.value='已清欠' } catch(e){ err.value=e instanceof Error?e.message:'清欠失败' }
}
function money(c:number|undefined){return '¥'+((c||0)/100).toFixed(2)}
function initial(s:string){return (s||'?').slice(0,1)}
function time(s:string){return (s||'').replace('T',' ').slice(0,19)}
watch(()=>props.sid,(v)=>{ if(isAssets.value && v) loadAssets(v) })
watch(()=>props.mode,(m)=>{ if(m==='assets' && props.sid) loadAssets(props.sid); if(m==='players') loadList() })
onMounted(()=>{ loadCatalog(); if(isAssets.value && props.sid) loadAssets(props.sid); else loadList() })
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>

    <!-- 玩家列表：只列表，不内嵌资产 -->
    <div v-if="!isAssets" class="st-panel">
      <div class="st-filterbar">
        <input v-model="filters.sid" class="st-input" name="filter-player-sid" type="search" autocomplete="off" placeholder="玩家 ID" style="width:150px" @keyup.enter="loadList(true)" />
        <input v-model="filters.name" class="st-input" name="filter-player-name" type="search" autocomplete="off" placeholder="玩家名称" style="width:150px" @keyup.enter="loadList(true)" />
        <input v-model="filters.phone" class="st-input" name="filter-player-phone" type="search" autocomplete="off" placeholder="手机号" style="width:150px" @keyup.enter="loadList(true)" />
        <button class="st-btn primary" @click="loadList(true)">查询</button>
        <button class="st-btn ghost" @click="resetFilters">重置</button>
        <span class="st-spacer"></span><span class="st-tiny">共 {{ total }} 位玩家</span><button class="st-btn primary" @click="modal=true">+ 新增玩家</button>
      </div>
      <div class="st-table-wrap"><table class="st-table player-table"><thead><tr><th>ID</th><th>名称</th><th>头像</th><th>段位 / 积分</th><th>排名</th><th>冠军</th><th>亚军</th><th>季军</th><th>参赛</th><th>前三率</th><th>手机号</th><th>最近登录</th><th>状态</th><th>操作</th></tr></thead><tbody>
        <tr v-for="p in players" :key="p.sid"><td class="st-mono">{{ p.sid }}</td><td><b>{{ p.name }}</b></td><td><span class="avatar"><img v-if="p.avatarUrl" :src="p.avatarUrl" alt="" /><template v-else>{{ initial(p.name) }}</template></span></td>
          <td><span class="st-tag gold">{{ p.tierName || '未定级' }}</span><small class="st-tiny" style="display:block;margin-top:3px">{{ p.score ?? 0 }} 分</small></td>
          <td>{{ p.rankPosition ? '#' + p.rankPosition : '未上榜' }}</td>
          <td>{{ p.champion ?? 0 }}</td><td>{{ p.runnerUp ?? 0 }}</td><td>{{ p.thirdPlace ?? 0 }}</td><td>{{ p.participation ?? 0 }}</td><td>{{ Number(p.itmRate || 0).toFixed(1) }}%</td>
          <td>{{ p.phone || '—' }}</td><td>{{ p.lastLoginAt ? time(p.lastLoginAt) : '—' }}</td>
          <td><span class="st-tag" :class="p.status===1?'green':'gray'">{{ p.status===1?'正常':'停用' }}</span></td>
          <td><button class="st-btn link" @click="openEdit(p)">编辑</button> <button class="st-btn link" @click="emit('open-assets', p.sid)">玩家资产</button></td></tr>
      </tbody></table><div v-if="!players.length" class="st-empty" style="margin:12px">暂无玩家</div></div>
      <div class="st-pagination"><span>共 {{ total }} 位 · 第 {{ listPage }} / {{ totalPages() }} 页</span><span>{{ pageSize }}/页</span><button class="st-btn link" :disabled="listPage<=1" @click="changePage(-1)">‹ 上一页</button><button class="st-btn link" :disabled="listPage>=totalPages()" @click="changePage(1)">下一页 ›</button></div>
    </div>

    <!-- 玩家资产：独立页面 -->
    <template v-else>
      <div class="st-panel">
        <div class="st-filterbar">
          <input v-model="searchSid" class="st-input" placeholder="输入玩家 SID 后加载资产" style="width:240px" @keyup.enter="loadAssets(searchSid)" />
          <button class="st-btn primary" @click="loadAssets(searchSid)">加载</button>
          <button class="st-btn ghost" @click="assets && loadAssets(assets.player.sid)">刷新</button>
          <span class="st-spacer"></span><span v-if="assets" class="st-tiny">{{ playerName }} · SID {{ playerSid }}</span>
        </div>
        <div v-if="!assets" class="st-empty" style="padding:60px 20px"><b>按玩家加载完整资产</b><br/>输入 SID（如 1005204）后点击「加载」，查看游戏卡、酒卡、欠费与流水。</div>
        <template v-else>
          <div class="asset-metrics">
            <div class="st-metric"><div class="k">游戏卡</div><div class="v">{{ gameCards }} <small>张</small></div><div class="s">{{ gameCardBatches.length }} 个有效批次 · 最早 {{ expiryText(gameCardExpiry) }} · 比赛入场</div></div>
            <div class="st-metric"><div class="k">酒卡</div><div class="v">{{ drinkCards.toFixed(1) }} <small>张</small></div><div class="s">{{ drinkCardBatches.length }} 个有效批次 · 最早 {{ expiryText(drinkCardExpiry) }} · 兑换饮品/食物</div></div>
            <div class="st-metric"><div class="k">当日游戏卡使用</div><div class="v">{{ assets?.todayGameCardUsedCount ?? 0 }} <small>张</small></div><div class="s">今日比赛报名 / Rebuy / Add-on 扣减 · 不含人工调整与退款</div></div>
            <div class="st-metric"><div class="k">排位</div><div class="v">{{ rankInfo?.tier?.name || '未定级' }} <small>{{ rankInfo?.score ?? 0 }} 分</small></div><div class="s">{{ rankInfo?.season?.name || '当前赛季' }} · {{ rankInfo?.position ? `第 ${rankInfo.position} / ${rankInfo.totalPlayers} 名` : '本赛季未上榜' }} · 特殊分 {{ assets?.player?.specialScore ?? 0 }}</div></div>
          </div>
          <div class="st-tabs asset-tabs"><button v-for="t in tabs" :key="t.key" :class="{on:tab===t.key}" @click="tab=t.key">{{ t.label }}</button></div>

          <div v-if="tab==='overview'" class="asset-overview">
            <div class="st-grid-2">
              <div class="st-panel inner"><div class="st-panel-head"><h2>游戏卡调整</h2><button class="st-btn primary sm" @click="openAdjustConfirm('game')">调整游戏卡</button></div><div class="st-tiny">当前 {{ gameCards }} 张 · 道具 #{{ gameCardItemId }}</div><div class="st-filterbar" style="margin-top:8px"><select v-model="itemGame.direction" class="st-select" aria-label="游戏卡调整方向"><option value="CREDIT">增加</option><option value="DEBIT">扣减</option></select><input v-model.number="itemGame.quantity" class="st-input" type="number" min="1" step="1" placeholder="张数" aria-label="游戏卡调整数量"/><input v-model="itemGame.reason" class="st-input" maxlength="80" placeholder="调整原因（如：活动补发、录错更正）" aria-label="游戏卡调整原因"/></div><div class="st-tiny" style="margin-top:5px">增加或扣减游戏卡会立即写入玩家资产流水，请填写具体原因。</div></div>
              <div class="st-panel inner"><div class="st-panel-head"><h2>酒卡调整</h2><button class="st-btn primary sm" @click="openAdjustConfirm('drink')">调整酒卡</button></div><div class="st-tiny">当前 {{ drinkCards.toFixed(1) }} 张 · 道具 #{{ drinkCardItemId }} · 输入张数</div><div class="st-filterbar" style="margin-top:8px"><select v-model="itemDrink.direction" class="st-select" aria-label="酒卡调整方向"><option value="CREDIT">增加</option><option value="DEBIT">扣减</option></select><input v-model.number="itemDrink.quantity" class="st-input" type="number" min="0.5" step="0.5" placeholder="张数" aria-label="酒卡调整数量"/><input v-model="itemDrink.reason" class="st-input" maxlength="80" placeholder="调整原因（如：活动赠送、现场补录）" aria-label="酒卡调整原因"/></div><div class="st-tiny" style="margin-top:5px">增加或扣减酒卡会立即写入玩家资产流水，请填写具体原因。</div></div>
            </div>
            <div class="st-panel inner" style="margin-top:10px">
              <div class="st-panel-head"><h2>排位积分与段位</h2><span class="st-tag green">{{ rankInfo?.season?.name || '当前赛季' }}</span></div>
              <div class="rank-summary"><div><small>当前段位</small><b>{{ rankInfo?.tier?.name || '未定级' }}</b></div><div><small>积分</small><b>{{ rankInfo?.score ?? 0 }}</b></div><div><small>排名</small><b>{{ rankInfo?.position ?? '未上榜' }}</b><span>{{ rankInfo?.totalPlayers ?? 0 }} 人上榜</span></div><div><small>下一段位</small><b>{{ rankInfo?.nextTier?.name || '已达最高段位' }}</b><span v-if="rankInfo?.nextTier">还差 {{ rankInfo?.pointsToNext }} 分</span></div></div>
              <div class="st-tiny" style="margin-top:8px">排名范围：有顾客账号且本赛季已有积分记录的玩家</div><div class="rank-log"><div v-for="l in rankInfo?.logs || []" :key="l.createdAt + l.source" class="st-h5-row"><span>{{ l.source }} · {{ time(l.createdAt) }}</span><b :class="{green:Number(l.score)>0}">{{ Number(l.score)>0?'+':'' }}{{ l.score }}</b></div><div v-if="!(rankInfo?.logs || []).length" class="st-empty">暂无排位流水</div></div>
            </div>
          </div>

          <div v-if="tab==='transactions'">
            <div class="tx-summary"><div><small>累计消费</small><b>{{ money(transactions?.summary?.consumptionCent) }}</b></div><div><small>累计收款</small><b>{{ money(transactions?.summary?.receiptCent) }}</b></div><div><small>退款</small><b>{{ money(transactions?.summary?.refundCent) }}</b></div><div><small>净收款</small><b>{{ money(transactions?.summary?.netCent) }}</b></div></div>
            <div class="st-table-wrap"><table class="st-table"><thead><tr><th>时间</th><th>类型</th><th>单号/订单</th><th>商品/说明</th><th>金额</th><th>方式</th><th>状态</th></tr></thead><tbody><tr v-for="row in transactions?.rows || []" :key="row.kind + '-' + row.id"><td>{{ time(row.occurredAt) }}</td><td><span class="st-tag" :class="row.kind==='PAYMENT'?'green':row.kind==='REFUND'?'gray':'gold'">{{ txKind(row) }}</span></td><td>{{ row.kind==='ORDER' ? 'ORDER-' + row.id : (row.bizId || '—') }}</td><td>{{ row.description || row.deliveryPosition || '—' }}</td><td :class="{green:Number(row.amountCent)>0}">{{ txAmount(row) }}</td><td>{{ txMethod(row) }}</td><td>{{ txStatus(row) }}</td></tr></tbody></table><div v-if="!(transactions?.rows || []).length" class="st-empty">暂无消费与收款记录</div></div>
          </div>
          <div v-if="tab==='gameBatches'"><div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>道具</th><th>剩余</th><th>批次</th><th>到期</th><th v-if="canAdjustAssetExpiry">操作</th></tr></thead><tbody><tr v-for="b in gameCardBatches" :key="b.id"><td>{{ b.id }}</td><td>{{ b.itemName }}</td><td>{{ b.remaining }}</td><td>{{ b.batchNo }}</td><td>{{ time(b.expireAt) }}</td><td v-if="canAdjustAssetExpiry"><button class="st-btn link" @click="openBatchExpiry(b)">调整有效期</button></td></tr></tbody></table><div v-if="!gameCardBatches.length" class="st-empty">无游戏卡批次</div></div></div>
          <div v-if="tab==='drinkBatches'"><div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>道具</th><th>剩余</th><th>批次</th><th>到期</th><th v-if="canAdjustAssetExpiry">操作</th></tr></thead><tbody><tr v-for="b in drinkCardBatches" :key="b.id"><td>{{ b.id }}</td><td>{{ b.itemName }}</td><td>{{ (b.remaining/1000).toFixed(3) }} 张</td><td>{{ b.batchNo }}</td><td>{{ time(b.expireAt) }}</td><td v-if="canAdjustAssetExpiry"><button class="st-btn link" @click="openBatchExpiry(b)">调整有效期</button></td></tr></tbody></table><div v-if="!drinkCardBatches.length" class="st-empty">无酒卡批次</div></div></div>
          <div v-if="tab==='gameLogs'"><div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>道具</th><th>变动</th><th>业务</th><th>时间</th></tr></thead><tbody><tr v-for="l in gameCardLogs" :key="l.id"><td>{{ l.id }}</td><td>{{ l.itemId }}</td><td>{{ l.changeQty }}</td><td>{{ l.bizType }}</td><td>{{ time(l.createdAt) }}</td></tr></tbody></table><div v-if="!gameCardLogs.length" class="st-empty">暂无游戏卡流水</div></div></div>
          <div v-if="tab==='drinkLogs'"><div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>道具</th><th>变动</th><th>业务</th><th>时间</th></tr></thead><tbody><tr v-for="l in drinkCardLogs" :key="l.id"><td>{{ l.id }}</td><td>{{ l.itemId }}</td><td>{{ (l.changeQty/1000).toFixed(3) }} 张</td><td>{{ l.bizType }}</td><td>{{ time(l.createdAt) }}</td></tr></tbody></table><div v-if="!drinkCardLogs.length" class="st-empty">暂无酒卡流水</div></div></div>
          <div v-if="tab==='rankLogs'"><div class="st-table-wrap"><table class="st-table"><thead><tr><th>赛季</th><th>来源</th><th>积分变动</th><th>时间</th></tr></thead><tbody><tr v-for="l in rankInfo?.logs || []" :key="l.createdAt + '-' + l.source"><td>{{ rankInfo?.season?.name || '—' }}</td><td>{{ l.source }}</td><td :class="{green:Number(l.score)>0}">{{ Number(l.score)>0?'+':'' }}{{ l.score }}</td><td>{{ time(l.createdAt) }}</td></tr></tbody></table><div v-if="!(rankInfo?.logs || []).length" class="st-empty">暂无排位流水</div></div></div>
          <div v-if="tab==='gifts'">
            <div class="st-panel-head"><div><h2>玩家礼包</h2><span class="st-tiny">查看手动发放与比赛奖励；已核销记录保留。核销请由店长在荷官端办理。</span></div><button v-if="canIssueGift" class="st-btn primary sm" :disabled="!giftOptions.length" @click="openGiftIssue">+ 发放礼包</button></div>
            <p v-if="giftLoadErr" class="st-notice red">{{ giftLoadErr }}</p>
            <div class="st-table-wrap"><table class="st-table"><thead><tr><th>礼包码</th><th>礼包名称</th><th>内容 / 领取规则</th><th>获取时间</th><th>来源 / 经手人</th><th>有效期</th><th>状态</th></tr></thead><tbody><tr v-for="v in giftVouchers" :key="v.id"><td class="st-mono">{{ v.code }}</td><td><b>{{ v.giftName }}</b></td><td class="gift-content">{{ giftContent(v) }}</td><td>{{ time(v.createdAt) }}</td><td>{{ v.sourceBizId || '—' }}<small class="st-tiny operator">{{ v.operatorName ? '经手人 '+v.operatorName : '历史未记录经手人' }}</small></td><td>{{ v.expireAt ? time(v.expireAt) : '长期有效' }}</td><td><span class="st-tag" :class="Number(v.status)===0?'gold':Number(v.status)===1?'green':'gray'">{{ giftStatus(v) }}</span></td></tr></tbody></table><div v-if="!giftVouchers.length" class="st-empty">暂无礼包资产</div></div>
          </div>

        </template>
      </div>
    </template>

    <div v-if="giftIssueOpen" class="st-modal-bg" @click.self="closeGiftIssue">
      <div class="st-modal gift-issue-modal">
        <div class="st-panel-head"><h2>发放礼包</h2><button class="st-btn ghost sm" :disabled="giftSaving" @click="closeGiftIssue">关闭</button></div>
        <p class="st-tiny">玩家 {{ playerName }} · SID {{ playerSid }}</p>
        <div class="form-row"><label>礼包</label><select v-model.number="giftForm.giftId" class="st-select" :disabled="giftSaving"><option v-for="g in giftOptions" :key="g.id" :value="g.id">{{ g.name }}（{{ g.choice?'自选 '+g.choice.count+' 件':'全部发放' }}）</option></select></div>
        <div class="form-grid"><div class="form-row"><label>份数</label><input v-model.number="giftForm.quantity" class="st-input" type="number" min="1" max="20" step="1" :disabled="giftSaving"/></div><div class="form-row"><label>有效天数</label><input v-model.number="giftForm.expireDays" class="st-input" type="number" min="1" max="3650" step="1" :disabled="giftSaving"/></div></div>
        <div class="form-row"><label>发放原因</label><textarea v-model="giftForm.reason" class="st-input reason-input" maxlength="64" placeholder="例如：现场活动奖励、客诉补偿" :disabled="giftSaving"></textarea></div>
        <p class="st-tiny">每份生成一个独立的正式礼包码，顾客将立即在「我的礼包」看到。提交期间请勿重复点击。</p>
        <p v-if="giftIssueErr" class="st-notice red" role="alert">{{ giftIssueErr }}</p>
        <div class="player-edit-actions"><button class="st-btn ghost" :disabled="giftSaving" @click="closeGiftIssue">取消</button><button class="st-btn primary" :disabled="giftSaving" @click="submitGiftIssue">{{ giftSaving?'发放中…':'确认发放' }}</button></div>
      </div>
    </div>

    <div v-if="adjustConfirm" class="st-modal-bg" @click.self="!adjustSaving && (adjustConfirm=null)">
      <div class="st-modal">
        <div class="st-panel-head"><h2>确认调整{{ adjustConfirm.kind==='game' ? '游戏卡' : '酒卡' }}</h2><button class="st-btn ghost sm" :disabled="adjustSaving" @click="!adjustSaving && (adjustConfirm=null)">关闭</button></div>
        <p class="st-tiny" style="margin:8px 0">玩家 {{ adjustConfirm.playerName }} · SID {{ adjustConfirm.playerSid }}</p>
        <div class="st-filterbar" style="margin:8px 0"><span>道具：{{ adjustConfirm.itemName }}（#{{ adjustConfirm.itemId }}）</span><span>方向：{{ directionText(adjustConfirm.direction) }}</span><span>数量：{{ adjustConfirm.quantity }} 张</span><span>原因：{{ adjustConfirm.reason }}</span></div>
        <p v-if="adjustErr" class="st-notice red" style="margin-bottom:10px">{{ adjustErr }}</p>
        <p class="st-tiny" style="margin:8px 0">确认后将立即写入玩家资产并生成流水，请核对道具、方向和数量。</p>
        <div class="st-filterbar" style="justify-content:flex-end;margin-top:12px"><button class="st-btn ghost" :disabled="adjustSaving" @click="adjustSaving || (adjustConfirm=null)">取消</button><button class="st-btn primary" :disabled="adjustSaving" @click="confirmAdjustItem">{{ adjustSaving ? '调整中…' : '确认调整' }}</button></div>
      </div>
    </div>

    <div v-if="expiryBatch" class="st-modal-bg" @click.self="closeBatchExpiry">
      <div class="st-modal" style="max-width:520px">
        <div class="st-panel-head"><h2>调整卡批次有效期</h2><button class="st-btn ghost sm" :disabled="expirySaving" @click="closeBatchExpiry">关闭</button></div>
        <div class="st-tiny" style="margin:8px 0">玩家 {{ playerName }} · SID {{ playerSid }}</div>
        <div class="st-filterbar" style="margin:8px 0"><span>资产：{{ expiryBatch.itemName }}（{{ expiryBatch.itemType }}）</span><span>批次：{{ expiryBatch.batchNo }}</span><span>当前到期：{{ expiryBatch.expireAt ? time(expiryBatch.expireAt) : '长期有效' }}</span></div>
        <div class="form-row"><label>新的到期日期</label><DateTimePicker v-model="expiryDate" mode="date" placeholder="留空 = 长期有效" /><div class="st-inline" style="margin-top:6px"><button type="button" class="st-btn ghost sm" @click="expiryDate=''">设为长期有效</button><span class="st-tiny">留空或清除 = 长期有效；设置日期后当天 23:59:59 到期</span></div></div>
        <p v-if="expiryErr" class="st-notice red" style="margin-bottom:10px">{{ expiryErr }}</p>
        <p class="st-tiny">调整会直接修改当前批次到期时间，立即影响该批次剩余卡片的可用状态，并写入审计。</p>
        <div class="st-filterbar" style="justify-content:flex-end;margin-top:12px"><button class="st-btn ghost" :disabled="expirySaving" @click="closeBatchExpiry">取消</button><button class="st-btn primary" :disabled="expirySaving" @click="saveBatchExpiry">{{ expirySaving ? '保存中…' : '保存有效期' }}</button></div>
      </div>
    </div>

    <div v-if="editOpen" class="st-modal-bg" @click.self="!editSaving && (editOpen=false)">
      <div class="st-modal player-edit-modal">
        <div class="player-edit-head"><div><h2>编辑玩家</h2><p class="st-tiny">SID {{ editForm.sid }} · 当前特殊分 {{ editForm.specialScore }}</p></div><button class="player-edit-close" :disabled="editSaving" @click="editOpen=false">×</button></div>
        <p v-if="editErr" class="st-notice red" style="margin-bottom:12px">{{ editErr }}</p>
        <div class="player-edit-field"><label><i>*</i> 玩家名称</label><input v-model="editForm.name" class="st-input" maxlength="30" autocomplete="off" name="edit-player-name" placeholder="请输入玩家名称"/></div>
        <div class="player-edit-field"><label>手机号码 <em>请务必填写用户顾客真实有效手机号码，否则顾客将无法登录</em></label><input v-model="editForm.phone" class="st-input" maxlength="20" autocomplete="tel" name="edit-player-phone" placeholder="请输入手机号码"/></div>
        <div class="player-edit-field"><label>顾客登录账号</label>
          <p v-if="customerAccountLoading" class="st-tiny">正在加载顾客账号…</p>
          <template v-else-if="customerAccount?.linked">
            <p class="st-tiny" style="margin:0 0 6px">手机号 {{ customerAccount.phone }} · 登录密码：<b>{{ customerAccount.passwordSet ? '已设置' : '未设置' }}</b></p>
            <button v-if="canResetCustomerPassword" type="button" class="st-btn ghost sm" @click="openResetPwd">重置登录密码</button>
            <p v-else-if="!customerAccount.passwordSet" class="st-tiny">当前账号未设置密码，顾客可先用验证码登录后自行设置。</p>
          </template>
          <p v-else-if="customerAccountErr" class="st-notice red" style="margin:0">{{ customerAccountErr }}</p>
          <p v-else class="st-tiny" style="margin:0">该玩家尚未绑定顾客登录账号</p>
        </div>
        <div class="player-edit-special"><label>变更特殊分</label><div class="special-stepper"><button type="button" :disabled="editSaving" @click="stepSpecial(-1)">−</button><input v-model.number="editForm.specialDelta" type="number" step="1" :disabled="editSaving"/><button type="button" :disabled="editSaving" @click="stepSpecial(1)">+</button></div><span>正数增加、负数扣减，将同步当前赛季各榜。</span></div>
        <div class="player-edit-actions"><button class="st-btn ghost" :disabled="editSaving" @click="editOpen=false">取消</button><button class="st-btn primary" :disabled="editSaving" @click="saveEdit">{{ editSaving ? '保存中…' : '保存' }}</button></div>
      </div>
    </div>

    <div v-if="resetPwdOpen" class="st-modal-bg" @click.self="!resetPwdSaving && (resetPwdOpen=false)">
      <div class="st-modal">
        <div class="st-panel-head"><h2>重置顾客登录密码</h2><button class="st-btn ghost sm" :disabled="resetPwdSaving" @click="!resetPwdSaving && (resetPwdOpen=false)">关闭</button></div>
        <p class="st-tiny" style="margin:8px 0">玩家 {{ editForm.name }} · SID {{ editForm.sid }} · 顾客手机号 {{ customerAccount?.phone || '—' }}</p>
        <p class="st-tiny" style="margin:6px 0">重置后顾客可使用手机号+新密码登录，也可继续使用短信验证码登录。请输入 8-32 位，包含大小写字母和数字的密码。</p>
        <div class="player-edit-field"><label>新登录密码</label><input v-model="resetPwd" class="st-input" type="password" autocomplete="new-password" maxlength="32" placeholder="请输入新登录密码" :disabled="resetPwdSaving"/></div>
        <div class="player-edit-field"><label>确认新登录密码</label><input v-model="resetPwdConfirm" class="st-input" type="password" autocomplete="new-password" maxlength="32" placeholder="再次输入新登录密码" :disabled="resetPwdSaving"/></div>
        <p v-if="resetPwdErr" class="st-notice red" style="margin-bottom:10px">{{ resetPwdErr }}</p>
        <div class="player-edit-actions"><button class="st-btn ghost" :disabled="resetPwdSaving" @click="resetPwdOpen=false">取消</button><button class="st-btn primary" :disabled="resetPwdSaving" @click="submitResetPwd">{{ resetPwdSaving ? '保存中…' : '确认重置' }}</button></div>
      </div>
    </div>

    <div v-if="modal" class="st-modal-bg" @click.self="modal=false"><div class="st-modal"><div class="st-panel-head"><h2>新增玩家</h2><button class="st-btn ghost sm" @click="modal=false">关闭</button></div><div class="st-filterbar"><input v-model="form.name" class="st-input" autocomplete="off" name="create-player-name" placeholder="玩家名称"/><input v-model="form.phone" class="st-input" autocomplete="tel" name="create-player-phone" placeholder="手机号（可选）"/></div><button class="st-btn primary" @click="create">创建玩家</button></div></div>
  </div>
</template>

<style scoped>
.gift-issue-modal{width:min(560px,100%)}.form-row{margin:12px 0}.form-row label{display:block;color:var(--st-muted);font-size:11px;margin-bottom:5px}.form-row .st-select,.form-row .st-input{width:100%}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:12px}.reason-input{min-height:72px;padding:10px;resize:vertical}.gift-content{min-width:220px;white-space:normal;line-height:1.6}.operator{display:block;margin-top:4px}@media(max-width:600px){.form-grid{grid-template-columns:1fr}}
.player-table{min-width:1180px}.player-table td{vertical-align:middle}.avatar{width:28px;height:28px;border-radius:50%;background:linear-gradient(135deg,#b52a32,#3a1518);display:grid;place-items:center;font-size:11px;color:#fff;overflow:hidden}.avatar img{width:100%;height:100%;object-fit:cover;border-radius:50%}.pager{min-width:24px;height:24px;display:grid;place-items:center;border:1px solid var(--st-border);border-radius:4px}.pager.on{background:var(--st-accent);border-color:var(--st-accent);color:#fff}.asset-metrics{display:grid;grid-template-columns:repeat(4,1fr);gap:8px;margin:10px 0}.asset-tabs{overflow:auto;white-space:nowrap}.tx-summary{display:grid;grid-template-columns:repeat(4,1fr);gap:8px;margin:0 0 10px}.tx-summary div{background:#0b0b0b;border:1px solid #2b2b2f;border-radius:7px;padding:10px}.tx-summary small{display:block;color:#8f8880;font-size:10px}.tx-summary b{display:block;color:#e8c47a;font-size:16px;margin-top:4px}.rank-summary{display:grid;grid-template-columns:repeat(4,1fr);gap:10px;margin:10px 0}.rank-summary div{background:#0b0b0b;border:1px solid #2b2b2f;border-radius:7px;padding:10px}.rank-summary small{display:block;color:#8f8880;font-size:10px}.rank-summary b{display:block;color:#e8c47a;font-size:16px;margin-top:4px}.rank-summary span{display:block;color:#9a9288;font-size:9px;margin-top:3px}.rank-log{border-top:1px solid #2b2b2f;margin-top:8px;padding-top:6px}.rank-log .green,.st-table .green{color:#7fc79a}@media(max-width:900px){.rank-summary{grid-template-columns:repeat(2,1fr)}}.asset-tabs button{white-space:nowrap}.inner{padding:12px;background:#0b0b0b}.st-modal-bg{position:fixed;inset:0;background:#000000c9;backdrop-filter:blur(6px);z-index:50;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(480px,100%);background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:16px}@media(max-width:1100px){.asset-metrics{grid-template-columns:repeat(2,1fr)}}
.player-edit-modal{width:min(620px,100%);padding:20px}.player-edit-head{display:flex;justify-content:space-between;gap:12px;margin-bottom:18px}.player-edit-head h2{margin:0;font-size:20px}.player-edit-head p{margin:5px 0 0;color:#9a9288}.player-edit-close{background:transparent;border:0;color:#aaa;font-size:24px;line-height:1;cursor:pointer}.player-edit-close:hover{color:#fff}.player-edit-field{margin-bottom:16px}.player-edit-field label,.player-edit-special label{display:block;color:#e8e2d8;font-size:13px;margin-bottom:7px}.player-edit-field label i{color:#e05a5a;font-style:normal;margin-right:4px}.player-edit-field label em{display:block;color:#e05a5a;font-size:11px;font-style:normal;line-height:1.6;margin-top:4px}.player-edit-field .st-input{width:100%;height:40px;box-sizing:border-box}.player-edit-special{margin:4px 0 22px}.special-stepper{display:inline-flex;height:36px;border:1px solid #3a3a3f;border-radius:5px;overflow:hidden;vertical-align:middle}.special-stepper button{width:42px;border:0;background:#18181b;color:#ddd;font-size:18px;cursor:pointer}.special-stepper button:hover{background:#252529}.special-stepper input{width:100px;border:0;border-left:1px solid #3a3a3f;border-right:1px solid #3a3a3f;background:#111;color:#f1cf78;text-align:center;font-size:15px;outline:none}.player-edit-special span{color:#9a9288;font-size:11px;margin-left:12px}.player-edit-actions{display:flex;justify-content:flex-end;gap:10px;border-top:1px solid #29292d;padding-top:16px}.player-edit-actions .st-btn{min-width:86px;height:36px}.player-edit-actions .st-btn.ghost{background:#111;border:1px solid #3a3a3f;color:#ddd}@media(max-width:600px){.player-edit-special span{display:block;margin:8px 0 0}}
</style>
