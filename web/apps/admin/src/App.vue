<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { http, login, logout, me, publicBranding, switchStore, type ApiResult } from '@somtop/api-client'
import AdminDashboard from './AdminDashboard.vue'
import AdminPlayers from './AdminPlayers.vue'
import AdminOrders from './AdminOrders.vue'
import AdminOps from './AdminOps.vue'
import AdminCatalog from './AdminCatalog.vue'
import AdminSeats from './AdminSeats.vue'
import AdminNotices from './AdminNotices.vue'
import AdminBattleTemplates from './AdminBattleTemplates.vue'
import AdminBattleRecords from './AdminBattleRecords.vue'
import AdminGifts from './AdminGifts.vue'
import { clearPageCache } from './pageCache'
import AdminRankSystem from './AdminRankSystem.vue'
import AdminWinePackages from './AdminWinePackages.vue'
import AdminBusinessData from './AdminBusinessData.vue'
import AdminReportExports from './AdminReportExports.vue'
import AdminWorklogs from './AdminWorklogs.vue'
import AdminUsers from './AdminUsers.vue'
import AdminRoles from './AdminRoles.vue'

const token = ref(sessionStorage.getItem('somtop.accessToken') || '')
const username = ref(''); const password = ref(''); const tenantCode = ref('starriver')
const brandName = ref('STARRIVER')
let brandingTimer: ReturnType<typeof setTimeout> | undefined
const error = ref(''); const loading = ref(false); const user = ref<any>(null)
const view = ref('dashboard')
const assetSid = ref('')
const templateRequest = ref<any>(null)
const dashboardOrderMode = ref<'all'|'open'>('all')
const dashboardBattleStatus = ref<number|undefined>(undefined)
const orderToasts = ref<any[]>([])
const storeMenuOpen = ref(false)
const storeSwitchErr = ref('')
const canWatchOrderNotifications = computed(() => Boolean(token.value) && (user.value?.permissions || []).some((p: string) => p === 'order:view' || p === '*:*:*'))
let orderNotificationTimer: ReturnType<typeof setInterval> | undefined
let orderNotificationPolling = false
let orderNotificationGeneration = 0
let orderNotificationCursor: number | null = null
const ORDER_TOAST_DISMISS_MS = 10000
type OrderToastTimer = { timeout?: number; startedAt: number; remaining: number; paused: boolean }
const orderToastTimers = new Map<number, OrderToastTimer>()
function openDashboardTarget(target:'orders'|'battles',status?:number){
  if(target==='orders') dashboardOrderMode.value=status===0?'open':'all'
  else dashboardBattleStatus.value=status
  view.value=target
}
function selectView(target:string){
  dashboardOrderMode.value='all'
  dashboardBattleStatus.value=undefined
  view.value=target
}
function openTemplateEvent(e:any){ templateRequest.value=e.detail||{}; view.value='battle-settings' }
function openRankEvent(){ view.value='rank' }
const roleLabel = computed(() => ({ OWNER:'老板', MANAGER:'店长', SUPER_ADMIN:'平台超级管理员', DEALER:'荷官' } as any)[user.value?.user?.role] || user.value?.user?.role || '—')
const titleMap: any = { dashboard:'运营总览', players:'玩家列表', assets:'玩家资产', notices:'公告管理', 'battle-settings':'比赛配置', battles:'比赛记录', seats:'座位管理', gifts:'礼包管理', rank:'段位系统', 'groupbuy-settings':'团购核销设置', 'groupbuy-ledger':'团购核销台账', 'bar-orders':'吧台订单', orders:'全部订单', 'item-definitions':'商品配置', catalog:'酒卡与酒水套餐', 'payment-settings':'收款配置', 'payment-ledger':'收款记录', 'business-data':'经营数据汇总', finance:'财务对账', exports:'报表导出', worklogs:'工时明细', users:'用户列表', roles:'角色列表' }
const subtitle: any = { dashboard:'实时业务状态', players:'玩家信息、月榜成绩和参赛表现', assets:'游戏卡 / 酒卡 / 排位 / 流水', notices:'顾客端首页「店内活动」配置', 'battle-settings':'模板：基本信息、入场与复活、名次奖励', battles:'建赛、报名、座位、结算、工时统一入口', seats:'牌桌/卡座、座位码', gifts:'礼包、奖励物品、库存与核销规则', rank:'赛季、段位、积分规则与段位礼包', 'groupbuy-settings':'团购核销设置', 'groupbuy-ledger':'团购核销台账', 'bar-orders':'进行中/已完成/已关闭、交付、退款', orders:'商品订单状态与支付拆分核对', 'item-definitions':'品类、商品、规格、售价与售卖开关', catalog:'套餐档位、首页套餐展示', 'payment-settings':'线下收款方式、充值档位、赠金', 'payment-ledger':'收款/退款记录', 'business-data':'实收、消费、余额、游戏卡/酒卡、欠费', finance:'收款 / 退款 / 日结 / 导出', exports:'Excel/CSV 导出', worklogs:'荷官工时、编辑、总和校验', users:'员工账号、角色、状态', roles:'后台/荷官端权限' }
const nav = [
  { label:'', items:[['dashboard','运营总览']] },
  { label:'玩家管理', items:[['players','玩家列表'],['assets','玩家资产']] },
  { label:'活动管理', items:[['notices','公告管理'],['battle-settings','比赛配置'],['battles','比赛记录'],['seats','座位管理'],['gifts','礼包管理'],['rank','段位系统'],['groupbuy-settings','团购核销设置'],['groupbuy-ledger','团购核销台账']] },
  { label:'订单管理', items:[['bar-orders','吧台订单'],['orders','全部订单'],['item-definitions','商品配置'],['catalog','酒卡与酒水套餐']] },
  { label:'财务管理', items:[['finance','财务对账'],['payment-settings','收款配置'],['payment-ledger','收款记录'],['business-data','经营数据汇总'],['exports','报表导出'],['worklogs','工时明细']] },
  { label:'系统', items:[['users','用户列表'],['roles','角色列表']] }
]
const tabStorageKey = 'somtop.admin.tabs'
const activeViewStorageKey = 'somtop.admin.activeView'
const tabOrder = ref<string[]>([])
const validViews = new Set(Object.keys(titleMap))
function persistTabs() { try { sessionStorage.setItem(tabStorageKey, JSON.stringify(tabOrder.value)); sessionStorage.setItem(activeViewStorageKey, view.value) } catch { /* ignore storage errors */ } }
function ensureTab(key:string) {
  if(!validViews.has(key)) return
  if(!tabOrder.value.includes(key)) { tabOrder.value.push(key); persistTabs() }
}
function loadTabs() {
  try {
    const saved = JSON.parse(sessionStorage.getItem(tabStorageKey) || '[]')
    tabOrder.value = Array.isArray(saved) ? saved.filter((x:any)=>typeof x==='string' && validViews.has(x)) : []
  } catch { tabOrder.value = [] }
  if(!tabOrder.value.length) tabOrder.value = ['dashboard']
  try { const active=sessionStorage.getItem(activeViewStorageKey); if(active && validViews.has(active)) view.value=active } catch { /* ignore */ }
  ensureTab(view.value)
}
function resetTabs() { tabOrder.value = ['dashboard']; persistTabs() }
function closeTab(key:string) {
  if(key === 'dashboard') return
  const idx = tabOrder.value.indexOf(key)
  if(idx < 0) return
  tabOrder.value.splice(idx, 1)
  if(view.value === key) view.value = tabOrder.value[Math.max(0, idx - 1)] || 'dashboard'
  persistTabs()
}
function switchTab(key:string) { if(validViews.has(key)) selectView(key) }
watch(view, (next) => { ensureTab(next); persistTabs() })
const store = computed(() => user.value?.stores?.[0])
async function loadBranding(code: string) {
  const value = String(code || 'starriver').trim() || 'starriver'
  try {
    const data = await publicBranding(value)
    if (data?.brandName) brandName.value = data.brandName
  } catch { /* invalid/transitional tenant code: keep the current brand until the code resolves */ }
}
function applyUserBrand() {
  const value = String(user.value?.tenant?.brandName || '').trim()
  if (value) brandName.value = value
}
watch(tenantCode, (code) => {
  if (token.value) return
  if (brandingTimer) clearTimeout(brandingTimer)
  brandingTimer = setTimeout(() => { void loadBranding(code) }, 220)
})
watch(brandName, (value) => { document.title = `${value} 管理后台` }, { immediate: true })
const isPlayers = computed(() => view.value === 'players' || view.value === 'assets')
function openAssets(sid: string) { assetSid.value = sid; view.value = 'assets' }
async function switchAdminStore(storeId:number) {
  if(Number(store.value?.id)===Number(storeId)) { storeMenuOpen.value=false; return }
  storeSwitchErr.value=''
  try {
    await switchStore(storeId)
    token.value=sessionStorage.getItem('somtop.accessToken') || ''
    storeMenuOpen.value=false
    window.location.reload()
  } catch(e) { storeSwitchErr.value = e instanceof Error ? e.message : '切换门店失败' }
}
async function doLogin() {
  error.value=''; loading.value=true
  try { await login(username.value,password.value,false,tenantCode.value); token.value=sessionStorage.getItem('somtop.accessToken')||''; user.value=await me(); applyUserBrand(); view.value='dashboard'; resetTabs() }
  catch(e){ error.value=e instanceof Error?e.message:'登录失败' } finally { loading.value=false }
}
async function doLogout(){ clearPageCache(); await logout(); token.value=''; user.value=null; tabOrder.value=[]; try{sessionStorage.removeItem(tabStorageKey);sessionStorage.removeItem(activeViewStorageKey)}catch{} }
async function switchAccount(){ await doLogout(); username.value=''; password.value=''; view.value='dashboard' }
function reload(){ window.location.reload() }
function notificationTime(value:string){ return (value || '').replace('T',' ').slice(0,16) }
function notificationProduct(order:any){
  const items=Array.isArray(order?.items) ? order.items : []
  if(items.length) return items.map((item:any)=>`${item.name || '商品'} ×${Number(item.quantity || 0)}`).join('、')
  return String(order?.productSummary || '').trim() || '商品明细'
}
function clearOrderToastTimer(id:number){
  const state=orderToastTimers.get(id)
  if(state?.timeout) window.clearTimeout(state.timeout)
  orderToastTimers.delete(id)
}
function clearAllOrderToastTimers(){
  for(const state of orderToastTimers.values()) if(state.timeout) window.clearTimeout(state.timeout)
  orderToastTimers.clear()
}
function dismissOrderToast(id:number){
  clearOrderToastTimer(Number(id))
  orderToasts.value = orderToasts.value.filter((x:any)=>Number(x.id)!==Number(id))
}
function scheduleOrderToastDismiss(id:number){
  const state:OrderToastTimer={ remaining:ORDER_TOAST_DISMISS_MS, startedAt:Date.now(), paused:false }
  orderToastTimers.set(id,state)
  state.timeout=window.setTimeout(()=>dismissOrderToast(id), state.remaining)
}
function pauseOrderToastDismiss(id:number){
  const state=orderToastTimers.get(Number(id))
  if(!state || state.paused) return
  if(state.timeout){ window.clearTimeout(state.timeout); state.timeout=undefined }
  state.remaining=Math.max(0, state.remaining - (Date.now()-state.startedAt))
  state.paused=true
}
function resumeOrderToastDismiss(id:number){
  const state=orderToastTimers.get(Number(id))
  if(!state || !state.paused) return
  state.paused=false
  state.startedAt=Date.now()
  if(state.remaining<=0){ dismissOrderToast(Number(id)); return }
  state.timeout=window.setTimeout(()=>dismissOrderToast(Number(id)), state.remaining)
}
function addOrderToasts(incoming:any[]){
  for(const order of incoming){
    const id=Number(order?.id)
    if(!Number.isFinite(id) || orderToasts.value.some((x:any)=>Number(x.id)===id)) continue
    orderToasts.value=[...orderToasts.value, order]
    scheduleOrderToastDismiss(id)
  }
  while(orderToasts.value.length>5){
    const victim=orderToasts.value.find((x:any)=>!orderToastTimers.get(Number(x.id))?.paused) || orderToasts.value[0]
    if(!victim) break
    dismissOrderToast(Number(victim.id))
  }
}
function openOrderToast(order:any){
  dismissOrderToast(Number(order?.id || 0))
  selectView('bar-orders')
}
function orderCursorKey(){
  const uid:any=user.value?.user?.id ?? user.value?.user?.userId ?? 0
  const sid:any=store.value?.id ?? store.value?.storeId ?? 0
  return `somtop.admin.orderCursor:${uid}:${sid}`
}
function readOrderCursor():number|null{
  try {
    const raw=localStorage.getItem(orderCursorKey())
    if(raw===null || raw==='') return null
    const n=Number(raw)
    return Number.isFinite(n) && n>=0 ? n : null
  } catch { return null }
}
function writeOrderCursor(value:number){
  try { localStorage.setItem(orderCursorKey(), String(value)) } catch {}
}
function resetOrderNotificationPolling(enabled:boolean){
  orderNotificationGeneration++
  if(orderNotificationTimer){ window.clearInterval(orderNotificationTimer); orderNotificationTimer=undefined }
  orderNotificationPolling=false
  orderNotificationCursor=enabled ? readOrderCursor() : null
  clearAllOrderToastTimers()
  orderToasts.value=[]
  if(!enabled) return
  const generation=orderNotificationGeneration
  void pollOrderNotifications(generation)
  orderNotificationTimer=window.setInterval(()=>{ void pollOrderNotifications(generation) }, 4000)
}
async function pollOrderNotifications(generation:number){
  if(generation!==orderNotificationGeneration || orderNotificationPolling || !canWatchOrderNotifications.value) return
  orderNotificationPolling=true
  try {
    const afterId = orderNotificationCursor ?? 0
    const r=await http.get<ApiResult<any>>('/v1/orders/notifications/new-drinks', { params:{ afterId } })
    if(generation!==orderNotificationGeneration || !r || r.code!==0) return
    const latest=Number(r.data?.latestId || 0)
    const rows:any[]=Array.isArray(r.data?.orders) ? r.data.orders : []
    const incoming=rows.filter((o:any)=>Number(o.id)>afterId && !orderToasts.value.some((x:any)=>Number(x.id)===Number(o.id)))
    if(incoming.length){
      orderNotificationCursor=Math.max(afterId, latest, ...incoming.map((o:any)=>Number(o.id)))
      writeOrderCursor(orderNotificationCursor)
      addOrderToasts(incoming)
      window.dispatchEvent(new CustomEvent('somtop:new-orders',{ detail:{ orders:incoming, count:incoming.length } }))
    } else if(latest>afterId || orderNotificationCursor==null){
      orderNotificationCursor=Math.max(afterId, latest)
      writeOrderCursor(orderNotificationCursor)
    }
  } catch { /* notification polling is best-effort; do not interrupt the console */ }
  finally { if(generation===orderNotificationGeneration) orderNotificationPolling=false }
}
watch(canWatchOrderNotifications, (enabled)=>resetOrderNotificationPolling(enabled), { immediate:true })
function onOrderNotificationVisibility(){
  if(document.visibilityState==='visible' && canWatchOrderNotifications.value){
    void pollOrderNotifications(orderNotificationGeneration)
  }
}
onMounted(async()=>{ document.addEventListener('visibilitychange', onOrderNotificationVisibility); window.addEventListener('somtop:open-battle-template', openTemplateEvent); window.addEventListener('somtop:open-rank-system', openRankEvent); if(token.value){ try{ user.value=await me(); applyUserBrand(); loadTabs() }catch{ doLogout() } } else { resetTabs(); await loadBranding(tenantCode.value) } })
onUnmounted(()=>{ if(brandingTimer) clearTimeout(brandingTimer); resetOrderNotificationPolling(false); document.removeEventListener('visibilitychange', onOrderNotificationVisibility); window.removeEventListener('somtop:open-battle-template', openTemplateEvent); window.removeEventListener('somtop:open-rank-system', openRankEvent) })
</script>

<template>
  <div v-if="!token" class="login-wrap">
    <div class="login-panel">
      <div class="login-brand"><img class="brand-logo" src="/sr-logo.png" :alt="brandName" /><small>MANAGER CONSOLE</small></div>
      <form class="login-card" @submit.prevent="doLogin">
        <div class="st-kicker">{{ brandName }} · MANAGER</div><h1>管理后台</h1><p class="st-muted">{{ brandName }} · 单店经营与财务</p>
        <label>租户码<input v-model="tenantCode" class="st-input" autocomplete="organization" /></label>
        <label>账号<input v-model="username" class="st-input" autocomplete="username" /></label>
        <label>密码<input v-model="password" class="st-input" type="password" autocomplete="current-password" /></label>
        <p v-if="error" class="st-notice red">{{ error }}</p>
        <button class="st-btn primary login-btn" :disabled="loading">{{ loading?'登录中…':'登录' }}</button>
        <div class="login-foot">生产账号请从云服务器凭据文件获取</div>
      </form>
    </div>
  </div>

  <div v-else class="st-shell">
    <aside class="st-sidebar">
      <div class="st-brand"><img class="brand-logo" src="/sr-logo.png" :alt="brandName" /><small>MANAGER</small></div>
      <div class="st-store-switch" role="button" tabindex="0" :aria-expanded="storeMenuOpen" @click="storeMenuOpen=!storeMenuOpen" @keydown.enter.prevent="storeMenuOpen=!storeMenuOpen">
        <span>{{ store?.name || brandName }}</span><b>⌄</b>
        <div v-if="storeMenuOpen" class="st-store-menu" @click.stop>
          <button v-for="s in (user?.stores || [])" :key="s.id" :class="{on:Number(s.id)===Number(store?.id)}" @click="switchAdminStore(s.id)">
            <span>{{ s.name }}</span><small>{{ s.address || '当前租户门店' }}</small>
          </button>
          <p v-if="storeSwitchErr" class="st-store-menu-error">{{ storeSwitchErr }}</p>
          <p v-else-if="(user?.stores || []).length<2" class="st-store-menu-empty">当前账号只绑定 1 家门店</p>
        </div>
      </div>
      <div v-for="g in nav" :key="g.label" class="st-side-group">
        <div v-if="g.label" class="label">{{ g.label }}</div>
        <a v-for="it in g.items" :key="it[0]" :class="{on: view===it[0]}" @click="selectView(it[0])">{{ it[1] }}<span v-if="it[0]==='groupbuy'" class="st-tag gray" style="margin-left:auto">未上线</span></a>
      </div>
      <div class="st-side-note"><b>现场终审 · 荷官</b>报名/落座/Rebuy/结算由荷官即时生效；后台保留配置、查看与纠错。</div>
    </aside>

    <main class="st-main">
      <div class="st-topbar">
        <div class="st-crumb"><span>门店</span><b>{{ store?.name || brandName }}</b><span class="st-tiny">/ {{ titleMap[view] }}</span></div>
        <div class="st-top-actions"><button class="st-btn ghost sm" @click="reload">刷新</button><div class="st-avatar">{{ (user?.user?.displayName || '曼').slice(0,1) }}</div><span class="st-tiny">{{ user?.user?.displayName || '曼城' }} · {{ roleLabel }}</span><button class="st-btn ghost sm" @click="switchAccount">切换账号</button><button class="st-btn ghost sm" @click="doLogout">退出</button></div>
      </div>
      <div class="st-page-tabs" role="tablist" aria-label="已打开页面">
        <button v-for="key in tabOrder" :key="key" role="tab" :aria-selected="view===key" class="st-page-tab" :class="{on:view===key}" :title="titleMap[key]" @click="switchTab(key)">
          <span v-if="key==='dashboard'" class="st-tab-home">⌂</span><span>{{ titleMap[key] }}</span>
          <span v-if="key!=='dashboard'" class="st-tab-close" title="关闭" @click.stop="closeTab(key)">×</span>
        </button>
      </div>
      <div class="st-content">
        <div v-if="view!=='users' && view!=='roles'" class="st-page-head"><div><div class="st-kicker">{{ brandName }} · MANAGER</div><h1>{{ titleMap[view] }}</h1><p>{{ subtitle[view] }}</p></div>
          <div class="actions" id="page-actions"></div>
        </div>
        <AdminDashboard v-if="view==='dashboard'" @navigate="openDashboardTarget" />
        <AdminPlayers v-else-if="isPlayers" :mode="view" :sid="assetSid" :permissions="user?.permissions || []" @open-assets="openAssets" />
        <AdminOrders v-else-if="view==='orders'" :key="dashboardOrderMode" :initial-mode="dashboardOrderMode" :permissions="user?.permissions || []" />
        <AdminOps v-else-if="['finance','payment-ledger','payment-settings'].includes(view)" :mode="view" />
        <AdminOrders v-else-if="view==='bar-orders'" :permissions="user?.permissions || []" live />
        <AdminCatalog v-else-if="view==='item-definitions'" />
        <AdminSeats v-else-if="view==='seats'" />
        <AdminNotices v-else-if="view==='notices'" :permissions="user?.permissions || []" />
        <AdminBattleTemplates v-else-if="view==='battle-settings'" :request="templateRequest" @consumed="templateRequest=null" />
        <AdminBattleRecords v-else-if="view==='battles'" :key="dashboardBattleStatus ?? 'all'" :initial-status="dashboardBattleStatus" />
        <AdminGifts v-else-if="view==='gifts'" />
        <AdminRankSystem v-else-if="view==='rank'" />
        <AdminWinePackages v-else-if="view==='catalog'" />
        <AdminBusinessData v-else-if="view==='business-data'" />
        <AdminReportExports v-else-if="view==='exports'" />
        <AdminWorklogs v-else-if="view==='worklogs'" />
        <AdminUsers v-else-if="view==='users'" :permissions="user?.permissions || []" />
        <AdminRoles v-else-if="view==='roles'" :permissions="user?.permissions || []" />
        <div v-else-if="view==='groupbuy-settings' || view==='groupbuy-ledger'" class="st-panel" style="text-align:center;padding:70px 20px"><div class="st-kicker">GROUP BUY</div><h2>功能未上线</h2><p class="st-muted">本期不接美团/抖音，不建核销台账，不做退款。</p><span class="st-tag gray">PLACEHOLDER</span></div>
      </div>
    </main>

    <aside v-if="orderToasts.length" class="order-toast-stack" aria-live="polite" aria-label="新订单提醒">
      <article v-for="o in orderToasts" :key="o.id" class="order-toast" role="status" @mouseenter="pauseOrderToastDismiss(o.id)" @mouseleave="resumeOrderToastDismiss(o.id)">
        <div class="order-toast-head">
          <div class="order-toast-title"><i class="order-toast-dot"></i><b>新订单待接单</b><span>#{{ o.id }}</span></div>
          <button type="button" class="order-toast-close" aria-label="关闭新订单提醒" @click="dismissOrderToast(o.id)">×</button>
        </div>
        <div class="order-toast-player" :title="`${o.playerName || '顾客'} · ${o.sid}`">{{ o.playerName || '顾客' }}<span>{{ o.sid }}</span></div>
        <div class="order-toast-product" :title="notificationProduct(o)">{{ notificationProduct(o) }}</div>
        <div class="order-toast-details">
          <span><em>送达</em><b :title="o.deliveryPosition || '未填写'">{{ o.deliveryPosition || '未填写' }}</b></span>
          <span v-if="o.remark"><em>备注</em><b :title="o.remark">{{ o.remark }}</b></span>
        </div>
        <div class="order-toast-foot"><span>{{ notificationTime(o.createdAt) }}</span><button type="button" class="st-btn primary sm" @click="openOrderToast(o)">查看订单</button></div>
      </article>
    </aside>
  </div>
</template>

<style scoped>
.login-wrap{min-height:100vh;display:flex;align-items:center;justify-content:flex-end;padding:30px 7vw;position:relative;z-index:1;background:linear-gradient(90deg,rgba(0,0,0,.06) 0%,rgba(0,0,0,.30) 38%,rgba(0,0,0,.78) 62%,rgba(0,0,0,.92) 100%),url('/sr-login.jpg') left center/cover no-repeat}
.login-panel{width:min(380px,100%);display:flex;flex-direction:column;gap:16px}.login-brand{display:flex;align-items:center;gap:12px}.login-brand .brand-logo{width:150px;height:auto;display:block}.login-brand small{font-family:var(--st-mono);font-size:8px;color:var(--st-muted-2);letter-spacing:.18em}.st-brand .brand-logo{height:38px;width:auto;display:block}
.login-card{width:100%;background:#111;border:1px solid var(--st-border);border-radius:12px;padding:30px;box-shadow:0 30px 80px #0008}.login-card h1{font-size:28px;margin:8px 0 2px}.login-card p{font-size:12px;margin:4px 0}
.login-card label{display:block;font-size:11px;color:var(--st-muted);margin-top:14px}.login-card .st-input{width:100%;margin-top:5px;height:38px}.login-btn{width:100%;margin-top:18px;height:40px}.login-foot{margin-top:14px;text-align:center;font-size:10px;color:var(--st-muted-2)}
.st-page-tabs{display:flex;align-items:stretch;gap:2px;min-height:40px;padding:0 16px;background:#0b0b0c;border-bottom:1px solid var(--st-border);overflow-x:auto;overflow-y:hidden;scrollbar-width:thin}.st-page-tab{display:inline-flex;align-items:center;gap:7px;padding:0 13px;border:0;border-bottom:2px solid transparent;background:transparent;color:#8f8880;font-size:13px;white-space:nowrap;cursor:pointer;transition:color .15s,background .15s}.st-page-tab:hover{color:#e8e2d8;background:#151516}.st-page-tab.on{color:#f1cf78;border-bottom-color:var(--st-accent);background:#151311}.st-tab-home{font-size:15px;line-height:1}.st-tab-close{display:inline-grid;place-items:center;width:16px;height:16px;border-radius:3px;color:#756e66;font-size:14px;line-height:1}.st-tab-close:hover{background:#332a2a;color:#f0b3b3}
.st-store-switch{position:relative;cursor:pointer}.st-store-menu{position:absolute;top:calc(100% + 6px);left:0;right:0;z-index:30;background:#111;border:1px solid var(--st-border-2);border-radius:8px;padding:4px;box-shadow:0 12px 30px #000a}.st-store-menu button{display:flex;flex-direction:column;align-items:flex-start;gap:1px;width:100%;border:0;background:transparent;color:var(--st-text-2);text-align:left;padding:7px 8px;border-radius:5px;font-size:12px}.st-store-menu button:hover,.st-store-menu button.on{background:var(--st-accent-soft);color:#fff}.st-store-menu button small{font-size:9px;color:var(--st-muted-2)}.st-store-menu-error{font-size:10px;color:#f08a8f;margin:5px 8px 3px}.st-store-menu-empty{font-size:10px;color:var(--st-muted-2);margin:5px 8px 3px}
.order-toast-stack{position:fixed;top:76px;right:18px;width:300px;max-width:calc(100vw - 24px);max-height:calc(100vh - 92px);overflow:auto;z-index:100;display:flex;flex-direction:column;gap:8px;pointer-events:auto}
.order-toast{background:linear-gradient(160deg,#191111,#0e0c0c);border:1px solid #4b2d2b;border-left:2px solid var(--st-accent);border-radius:9px;padding:10px 11px;box-shadow:0 12px 32px #0009;animation:order-toast-in .18s ease-out}
.order-toast-head{display:flex;align-items:center;justify-content:space-between;gap:8px}.order-toast-title{display:flex;align-items:center;gap:6px;min-width:0}.order-toast-dot{width:6px;height:6px;border-radius:50%;background:var(--st-accent);box-shadow:0 0 0 3px rgba(var(--st-accent-rgb),.18);flex:none}.order-toast-title b{font-size:13px;font-weight:600;letter-spacing:.02em;color:#fff1e2;white-space:nowrap}.order-toast-title span{font-family:var(--st-mono);font-size:10px;color:var(--st-accent-2)}.order-toast-close{width:22px;height:22px;border:1px solid #42312d;background:#0c0b0b;color:#b9a99c;border-radius:50%;font-size:15px;line-height:1;cursor:pointer;flex:none}.order-toast-close:hover{color:#fff;border-color:var(--st-accent)}
.order-toast-player{margin-top:5px;font-size:11px;line-height:1.35;color:#d8c7b3;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.order-toast-player span{margin-left:6px;font-family:var(--st-mono);font-size:9px;color:#8d7f74}
.order-toast-product{margin-top:6px;padding:4px 7px;border-radius:5px;background:#0b0b0b;border:1px solid #2b211f;color:#e8d4b3;font-size:12px;line-height:1.4;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.order-toast-details{display:flex;flex-wrap:wrap;gap:3px 12px;margin-top:5px;font-size:11px;line-height:1.4;color:#b8a99c}.order-toast-details span{display:inline-flex;align-items:baseline;gap:4px;min-width:0;max-width:100%}.order-toast-details em{font-style:normal;color:#7f7168;flex:none}.order-toast-details b{font-weight:500;color:#ead8c4;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:220px}
.order-toast-foot{display:flex;align-items:center;justify-content:space-between;gap:8px;border-top:1px solid #261e1c;margin-top:7px;padding-top:6px;font-size:10px;color:#8e7f74}.order-toast-foot .st-btn{min-height:26px;padding:3px 8px;font-size:11px}
@keyframes order-toast-in{from{opacity:0;transform:translateY(-4px)}to{opacity:1;transform:none}}
@media(max-width:650px){.order-toast-stack{top:70px;right:10px;left:10px;width:auto;max-height:calc(100vh - 82px)}}
@media(max-width:800px){.login-wrap{justify-content:center;padding:24px;background:linear-gradient(rgba(0,0,0,.55),rgba(0,0,0,.78)),url('/sr-login.jpg') center/cover no-repeat}.login-panel{width:min(380px,100%)}}
</style>
