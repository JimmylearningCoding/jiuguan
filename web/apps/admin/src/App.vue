<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { login, logout, me } from '@somtop/api-client'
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
import AdminRankSystem from './AdminRankSystem.vue'
import AdminWinePackages from './AdminWinePackages.vue'
import AdminBusinessData from './AdminBusinessData.vue'
import AdminReportExports from './AdminReportExports.vue'
import AdminWorklogs from './AdminWorklogs.vue'
import AdminUsers from './AdminUsers.vue'
import AdminRoles from './AdminRoles.vue'

const token = ref(sessionStorage.getItem('somtop.accessToken') || '')
const username = ref(''); const password = ref(''); const tenantCode = ref('somtop')
const error = ref(''); const loading = ref(false); const user = ref<any>(null)
const view = ref('dashboard')
const assetSid = ref('')
const templateRequest = ref<any>(null)
const dashboardOrderMode = ref<'all'|'open'>('all')
const dashboardBattleStatus = ref<number|undefined>(undefined)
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
const subtitle: any = { dashboard:'实时业务状态', players:'玩家信息、月榜成绩和参赛表现', assets:'游戏卡 / 酒卡 / 排位 / 流水', notices:'顾客端首页「店内活动」配置', 'battle-settings':'模板：基本信息、入场与复活、名次奖励', battles:'建赛、报名、座位、结算、工时统一入口', seats:'牌桌/卡座、座位码', gifts:'礼包、奖励物品、库存与核销规则', rank:'赛季、段位、积分规则与段位礼包', 'groupbuy-settings':'团购核销设置', 'groupbuy-ledger':'团购核销台账', 'bar-orders':'进行中/已完成/已关闭、交付、退款', orders:'商品订单状态与支付拆分核对', 'item-definitions':'品类、商品、规格、售价与售卖开关', catalog:'酒水券、套餐档位、首页套餐展示', 'payment-settings':'线下收款方式、充值档位、赠金', 'payment-ledger':'收款/退款记录', 'business-data':'实收、消费、余额、券/卡、欠费', finance:'收款 / 退款 / 日结 / 导出', exports:'Excel/CSV 导出', worklogs:'荷官工时、编辑、总和校验', users:'员工账号、角色、状态', roles:'后台/荷官端权限' }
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
const isPlayers = computed(() => view.value === 'players' || view.value === 'assets')
function openAssets(sid: string) { assetSid.value = sid; view.value = 'assets' }
async function doLogin() {
  error.value=''; loading.value=true
  try { await login(username.value,password.value,false,tenantCode.value); token.value=sessionStorage.getItem('somtop.accessToken')||''; user.value=await me(); view.value='dashboard'; resetTabs() }
  catch(e){ error.value=e instanceof Error?e.message:'登录失败' } finally { loading.value=false }
}
async function doLogout(){ await logout(); token.value=''; user.value=null; tabOrder.value=[]; try{sessionStorage.removeItem(tabStorageKey);sessionStorage.removeItem(activeViewStorageKey)}catch{} }
async function switchAccount(){ await doLogout(); username.value=''; password.value=''; view.value='dashboard' }
function reload(){ window.location.reload() }
onMounted(async()=>{ window.addEventListener('somtop:open-battle-template', openTemplateEvent); window.addEventListener('somtop:open-rank-system', openRankEvent); if(token.value){ try{ user.value=await me(); loadTabs() }catch{ doLogout() } } else { resetTabs() } })
onUnmounted(()=>{ window.removeEventListener('somtop:open-battle-template', openTemplateEvent); window.removeEventListener('somtop:open-rank-system', openRankEvent) })
</script>

<template>
  <div v-if="!token" class="login-wrap">
    <div class="login-brand"><div class="st-brand-mark">S</div><div><b>SOMTOP</b><small>MANAGER CONSOLE</small></div></div>
    <form class="login-card" @submit.prevent="doLogin">
      <div class="st-kicker">SOMTOP · MANAGER</div><h1>管理后台</h1><p class="st-muted">听花酒馆 · 单店经营与财务</p>
      <label>租户码<input v-model="tenantCode" class="st-input" autocomplete="organization" /></label>
      <label>账号<input v-model="username" class="st-input" autocomplete="username" /></label>
      <label>密码<input v-model="password" class="st-input" type="password" autocomplete="current-password" /></label>
      <p v-if="error" class="st-notice red">{{ error }}</p>
      <button class="st-btn primary login-btn" :disabled="loading">{{ loading?'登录中…':'登录' }}</button>
      <div class="login-foot">生产账号请从云服务器 /home/admin/somtop-prod-credentials.txt 获取</div>
    </form>
  </div>

  <div v-else class="st-shell">
    <aside class="st-sidebar">
      <div class="st-brand"><div class="st-brand-mark">S</div><div><b>SOMTOP</b><small>MANAGER</small></div></div>
      <div class="st-store-switch"><span>{{ store?.name || '听花酒馆（桥南店）' }}</span><b>⌄</b></div>
      <div v-for="g in nav" :key="g.label" class="st-side-group">
        <div v-if="g.label" class="label">{{ g.label }}</div>
        <a v-for="it in g.items" :key="it[0]" :class="{on: view===it[0]}" @click="selectView(it[0])">{{ it[1] }}<span v-if="it[0]==='groupbuy'" class="st-tag gray" style="margin-left:auto">未上线</span></a>
      </div>
      <div class="st-side-note"><b>现场终审 · 荷官</b>报名/落座/Rebuy/结算由荷官即时生效；后台保留配置、查看与纠错。</div>
    </aside>

    <main class="st-main">
      <div class="st-topbar">
        <div class="st-crumb"><span>门店</span><b>{{ store?.name || '听花酒馆' }}</b><span class="st-tiny">/ {{ titleMap[view] }}</span></div>
        <div class="st-top-actions"><button class="st-btn ghost sm" @click="reload">刷新</button><div class="st-avatar">{{ (user?.user?.displayName || '曼').slice(0,1) }}</div><span class="st-tiny">{{ user?.user?.displayName || '曼城' }} · {{ roleLabel }}</span><button class="st-btn ghost sm" @click="switchAccount">切换账号</button><button class="st-btn ghost sm" @click="doLogout">退出</button></div>
      </div>
      <div class="st-page-tabs" role="tablist" aria-label="已打开页面">
        <button v-for="key in tabOrder" :key="key" role="tab" :aria-selected="view===key" class="st-page-tab" :class="{on:view===key}" :title="titleMap[key]" @click="switchTab(key)">
          <span v-if="key==='dashboard'" class="st-tab-home">⌂</span><span>{{ titleMap[key] }}</span>
          <span v-if="key!=='dashboard'" class="st-tab-close" title="关闭" @click.stop="closeTab(key)">×</span>
        </button>
      </div>
      <div class="st-content">
        <div v-if="view!=='users' && view!=='roles'" class="st-page-head"><div><div class="st-kicker">SOMTOP · MANAGER</div><h1>{{ titleMap[view] }}</h1><p>{{ subtitle[view] }}</p></div>
          <div class="actions" id="page-actions"></div>
        </div>
        <AdminDashboard v-if="view==='dashboard'" @navigate="openDashboardTarget" />
        <AdminPlayers v-else-if="isPlayers" :mode="view" :sid="assetSid" :permissions="user?.permissions || []" @open-assets="openAssets" />
        <AdminOrders v-else-if="view==='orders'" :key="dashboardOrderMode" :initial-mode="dashboardOrderMode" :permissions="user?.permissions || []" />
        <AdminOps v-else-if="['finance','payment-ledger','payment-settings'].includes(view)" :mode="view" />
        <AdminOrders v-else-if="view==='bar-orders'" :permissions="user?.permissions || []" />
        <AdminCatalog v-else-if="view==='item-definitions'" />
        <AdminSeats v-else-if="view==='seats'" />
        <AdminNotices v-else-if="view==='notices'" />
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
  </div>
</template>

<style scoped>
.login-wrap{min-height:100vh;display:grid;place-items:center;padding:30px;position:relative;z-index:1;background:radial-gradient(60% 80% at 50% 0%,#2a1114,#050505 70%)}
.login-brand{position:absolute;top:28px;left:34px;display:flex;align-items:center;gap:10px}.login-brand b{display:block;font-size:13px;letter-spacing:.16em}.login-brand small{display:block;font-family:var(--st-mono);font-size:8px;color:var(--st-muted-2);letter-spacing:.18em}
.login-card{width:380px;background:#111;border:1px solid var(--st-border);border-radius:12px;padding:30px;box-shadow:0 30px 80px #0008}.login-card h1{font-size:28px;margin:8px 0 2px}.login-card p{font-size:12px;margin:4px 0}
.login-card label{display:block;font-size:11px;color:var(--st-muted);margin-top:14px}.login-card .st-input{width:100%;margin-top:5px;height:38px}.login-btn{width:100%;margin-top:18px;height:40px}.login-foot{margin-top:14px;text-align:center;font-size:10px;color:var(--st-muted-2)}
.st-page-tabs{display:flex;align-items:stretch;gap:2px;min-height:40px;padding:0 16px;background:#0b0b0c;border-bottom:1px solid var(--st-border);overflow-x:auto;overflow-y:hidden;scrollbar-width:thin}.st-page-tab{display:inline-flex;align-items:center;gap:7px;padding:0 13px;border:0;border-bottom:2px solid transparent;background:transparent;color:#8f8880;font-size:13px;white-space:nowrap;cursor:pointer;transition:color .15s,background .15s}.st-page-tab:hover{color:#e8e2d8;background:#151516}.st-page-tab.on{color:#f1cf78;border-bottom-color:var(--st-accent);background:#151311}.st-tab-home{font-size:15px;line-height:1}.st-tab-close{display:inline-grid;place-items:center;width:16px;height:16px;border-radius:3px;color:#756e66;font-size:14px;line-height:1}.st-tab-close:hover{background:#332a2a;color:#f0b3b3}
</style>
