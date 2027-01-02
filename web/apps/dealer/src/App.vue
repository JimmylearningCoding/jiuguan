<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { http, login, logout, me, newUuid, publicBranding, switchStore, type ApiResult } from '@somtop/api-client'
import DateTimePicker from '@somtop/ui/src/DateTimePicker.vue'
const token = ref(sessionStorage.getItem('somtop.accessToken') || '')
const account = ref({ tenantCode: 'starriver', username: localStorage.getItem('somtop.dealer.username') || '', password: '' })
const brandName = ref('STARRIVER')
let brandingTimer: ReturnType<typeof setTimeout> | undefined
const rememberUsername = ref(localStorage.getItem('somtop.dealer.remember') === '1')
const profile = ref<any>(null)
const tab = ref<'matches' | 'orders' | 'players' | 'packages' | 'gifts' | 'overview'>('matches')
const loading = ref(false)
const error = ref('')
const notice = ref('')
const online = ref(navigator.onLine)
const matches = ref<any[]>([])
const templates = ref<any[]>([])
const rooms = ref<any[]>([])
const orders = ref<any[]>([])
const dealerContext = ref<any>({ pendingCount: 0, currentTable: null })
const orderView = ref<'active'|'done'|'closed'>('active')
const players = ref<any[]>([])
const packages = ref<any[]>([])
const chosenPackage = ref<number>(0)
const posMethod = ref<'POS_QR'|'POS_CARD'>('POS_QR')
const posReceived = ref(false)
const confirmingPackage = ref(false)
const packageKey = ref('')
const selected = ref<any>(null)
const selectedTableId = ref<number>(0)
const visibleBattleTables = computed(() => selected.value?.tables?.length > 1
  ? selected.value.tables.filter((t: any) => t.id === selectedTableId.value) : (selected.value?.tables || []))
const clockPage = ref(false)
const clockState = ref<any>(null)
const clockFetchedAt = ref(0)
const clockSubmitting = ref(false)
let battleTouchStart: { x: number; y: number; pullToRefresh: boolean } | null = null
const assignmentBoard = ref<any>({ assignments: [], operations: [], audits: [] })
const movePlans = ref<any[]>([])
const planSourceId = ref(0)
const planTargets = ref<Record<number, number>>({})
const planSubmitting = ref(false)
const movePlanPanel = ref<HTMLDetailsElement | null>(null)
const pendingMovePlans = computed(() => movePlans.value.filter(p => p.status === 'PENDING'))
const planSourcePlayers = computed(() => (selected.value?.players || []).filter((p:any) => p.status === 1 && p.tableId === planSourceId.value))
const planCapacity = computed(() => (selected.value?.tables || []).map((t:any) => ({ ...t,
  occupied: (selected.value?.players || []).filter((p:any) => p.status === 1 && p.tableId === t.id).length,
  incoming: planSourcePlayers.value.filter((p:any) => Number(planTargets.value[p.playerId]) === t.id).length
})))
const planReady = computed(() => planSourcePlayers.value.length > 0 && pendingMovePlans.value.length === 0
  && planSourcePlayers.value.every((p:any) => Number(planTargets.value[p.playerId]) > 0)
  && planCapacity.value.every((t:any) => t.occupied + t.incoming <= t.seatCount))
function pendingPlanFor(p:any) { return pendingMovePlans.value.find(x => Number(x.playerId) === Number(p?.playerId)) }
const staffDealers = ref<any[]>([])
const transferTargets = ref<Record<number, number>>({})
const assignmentSubmitting = ref(0)
const seatTarget = ref<{tableId:number; seatNo:number; tableName:string}|null>(null)
const seatSid = ref('')
const seating = ref(false)
const joinOpen = ref(false)
const joinSid = ref('')
const joiningPlayer = ref(false)
const assets = ref<any>(null)
const overview = ref<any>({})
const workLogs = ref<any[]>([])
const gifts = ref<any[]>([])
const redeemCode = ref('')
const redeemResult = ref<any>(null)
const voucherPreview = ref<any>(null)
const redeeming = ref(false)
const overviewPeriod = ref<'today'|'yesterday'|'seven'>('today')
const workPeriod = ref<'week'|'month'>('week')
const rankingPeriod = ref<'week'|'month'>('week')
const consumptionRanking = ref<any[]>([])
const rankingPage = ref(1)
const keyword = ref('')
const statusFilter = ref<number | undefined>(0)
const refreshingMatches = ref(false)
let matchRequest: { token: string; status: number | undefined; pending: Promise<void> } | undefined
const playerAction = ref<any>(null)
const playerPackageConfirm = ref<any>(null)
const playerPackageMethod = ref<'POS_QR'|'POS_CARD'>('POS_QR')
const playerPackageKey = ref('')
const playerPackageSubmitting = ref(false)
const playerPackages = computed(() => packages.value.filter((p:any) => p.gameCardItemId === selected.value?.config?.gameCard?.itemId))
const eventSubmitting = ref(false)
const eventKeys = ref<Record<string,string>>({})
let liveRefreshTimer: ReturnType<typeof setInterval> | undefined
let seatClockTimer: ReturnType<typeof setInterval> | undefined
const seatClock = ref(Date.now())
const pendingDeadlines = new Map<number, number>()
const settleOpen = ref(false)
const settleSubmitting = ref(false)
const settleRows = ref<any[]>([])
const settleKey = ref('')
const settlePrompt = ref(false)
const promptedSettlements = new Set<number>()
const singleTableSettlement = computed(() => selected.value?.tables?.length === 1)
const isMultiBattle = computed(() => (selected.value?.tables?.length || 0) > 1)
const isMttBattle = computed(() => isMultiBattle.value && String(selected.value?.battle?.battleType).toUpperCase() === 'MTT')
const automaticSettlement = computed(() => singleTableSettlement.value || isMttBattle.value)
const isBattleController = computed(() => isManager.value && currentUserId.value === Number(selected.value?.controllerUserId || 0))
const canRunBattle = computed(() => !isMultiBattle.value || isBattleController.value)
const canControlClock = computed(() => !!selected.value && selected.value.battle.status === 2
  && ((isMultiBattle.value && isBattleController.value) || (!isMultiBattle.value && isManager.value)
    || (isDealer.value && !isMultiBattle.value
    && activeAssignment(selected.value.tables?.[0]?.id)?.dealerId === currentUserId.value)))
let clockReadGeneration = 0
const clockSeconds = computed(() => {
  const clock = clockState.value
  if (!clock) return 0
  const remaining = clock.remainingMs ?? clock.remainingSeconds * 1000
  const elapsed = clock.phase === 'RUNNING' ? Math.max(0, seatClock.value - clockFetchedAt.value) : 0
  return Math.max(0, Math.ceil((remaining - Math.max(0, elapsed - 150)) / 1000))
})
function applyClockState(state: any) {
  clockFetchedAt.value = Date.now()
  seatClock.value = clockFetchedAt.value
  clockState.value = state
}
function clockTime(seconds: number) { return `${pad2(Math.floor(seconds / 60))}:${pad2(seconds % 60)}` }
function clockStage(stage: any) { return !stage ? '无' : stage.kind === 'BREAK' ? '休息' : `第 ${stage.level} 级` }
function clockPhase(phase: string) { return ({ UNCONFIGURED: '未配置盲注表', VOID: '已作废', NOT_STARTED: '等待开赛', RUNNING: '运行中', PAUSED: '已暂停', FINISHED: '盲注表已结束' } as Record<string,string>)[phase] || '读取中' }
async function loadClock() {
  if (!selected.value || clockSubmitting.value) return
  const battleId = selected.value.battle.id
  const generation = ++clockReadGeneration
  const state = await apiGet<any>(`/v1/battles/${battleId}/clock`)
  if (selected.value?.battle.id === battleId && clockReadGeneration === generation) applyClockState(state)
}
function showClockPage() {
  if (!selected.value) return
  clockPage.value = true
  loadClock().catch(fail)
}
function onBattleTouchStart(event: TouchEvent) {
  battleTouchStart = null
  const target = event.target as HTMLElement
  if (tab.value !== 'matches' || event.touches.length !== 1
    || target.closest('.modal-bg,.bottom,.return-table,input,select,textarea')) return
  const pullToRefresh = !selected.value && window.scrollY <= 0
  if (!selected.value && !pullToRefresh) return
  const { clientX, clientY } = event.changedTouches[0]
  battleTouchStart = { x: clientX, y: clientY, pullToRefresh }
}
function onBattleTouchMove(event: TouchEvent) {
  const start = battleTouchStart
  if (!start?.pullToRefresh || event.touches.length !== 1 || !event.cancelable) return
  const touch = event.touches[0]
  const dy = touch.clientY - start.y
  if (dy > 8 && dy > Math.abs(touch.clientX - start.x) * 1.5 && window.scrollY <= 0) event.preventDefault()
}
function onBattleTouchEnd(event: TouchEvent) {
  const start = battleTouchStart
  battleTouchStart = null
  if (!start || event.touches.length || tab.value !== 'matches') return
  const dx = event.changedTouches[0].clientX - start.x
  const dy = event.changedTouches[0].clientY - start.y
  if (start.pullToRefresh) {
    if (!selected.value && window.scrollY <= 0 && dy >= 70 && dy > Math.abs(dx) * 1.5) void refreshMatches()
    return
  }
  if (!selected.value || Math.abs(dx) < 70 || Math.abs(dx) < Math.abs(dy) * 1.5) return
  if (dx < 0 && !clockPage.value) showClockPage()
  if (dx > 0 && clockPage.value) clockPage.value = false
}
function cancelBattleTouch() { battleTouchStart = null }
async function controlClock(action: string) {
  if (!canControlClock.value || clockSubmitting.value) return
  const manual = ['NEXT', 'PREVIOUS', 'ADD_MINUTE', 'SUBTRACT_MINUTE'].includes(action)
  const reason = manual ? window.prompt('请输入人工调整原因（1–200 字）') : ''
  if (manual && (reason === null || !reason.trim())) return
  if (manual && reason && reason.trim().length > 200) { error.value = '原因不能超过 200 字'; return }
  const battleId = selected.value.battle.id
  clockSubmitting.value = true
  ++clockReadGeneration
  try {
    const state = await apiPost<any>(`/v1/battles/${battleId}/clock/control`, { action, reason: reason?.trim() || '' })
    if (selected.value?.battle.id === battleId) applyClockState(state)
    ok('盲注时钟已更新')
  } catch (e) {
    clockSubmitting.value = false
    fail(e)
    await loadClock().catch(() => {})
  } finally { clockSubmitting.value = false }
}

const createOpen = ref(false)
const createOptionsLoading = ref(false)
const creating = ref(false)
const createKey = ref('')
const actionDialog = ref<any>(null)
const actionSubmitting = ref(false)
const actionError = ref('')
const step = ref(1)
const pad2 = (n: number) => String(n).padStart(2, '0')
function localDateTime(d: Date) { return `${d.getFullYear()}-${pad2(d.getMonth()+1)}-${pad2(d.getDate())}T${pad2(d.getHours())}:${pad2(d.getMinutes())}` }
function defaultOpenTime() {
  const open = new Date(); open.setHours(19, 0, 0, 0)
  if (open.getTime() <= Date.now()) open.setDate(open.getDate() + 1)
  return localDateTime(open)
}
const form = ref({ templateId: 0, roomIds: [] as number[], name: '', openTime: defaultOpenTime() })
const selectedTemplate = computed(() => templates.value.find(t => t.id === form.value.templateId))
const isMulti = computed(() => String(selectedTemplate.value?.tableMode).toUpperCase() === 'MULTI')
const cardCosts = (config: any) => config?.gameCard
function toggleRoom(roomId: number) {
  form.value.roomIds = form.value.roomIds.includes(roomId)
    ? form.value.roomIds.filter(id => id !== roomId) : [...form.value.roomIds, roomId]
}

const tabTitle = computed(() => ({ matches: selected.value ? '比赛详情' : '比赛管理', orders: '酒水订单', players: assets.value ? '玩家资产' : '玩家管理', packages: 'POS 套餐', gifts: '礼包核销', overview: '经营概况' }[tab.value]))
const currentStore = computed(() => (profile.value?.stores || []).find((s: any) => s.id === profile.value?.user?.storeId))
const storeName = computed(() => currentStore.value?.name || '当前门店')
async function loadBranding(code: string) {
  const value = String(code || 'starriver').trim() || 'starriver'
  try {
    const data = await publicBranding(value)
    if (data?.brandName) brandName.value = data.brandName
  } catch { /* invalid/transitional tenant code: keep the current brand until the code resolves */ }
}
function applyUserBrand() {
  const value = String(profile.value?.tenant?.brandName || '').trim()
  if (value) brandName.value = value
}
watch(() => account.value.tenantCode, (code) => {
  if (token.value) return
  if (brandingTimer) clearTimeout(brandingTimer)
  brandingTimer = setTimeout(() => { void loadBranding(code) }, 220)
})
watch(brandName, (value) => { document.title = `${value} 荷官端` }, { immediate: true })
const storeModal = ref(false)
const switching = ref(false)
const permissions = computed(() => new Set<string>(profile.value?.permissions || []))
function permitted(key: string) {
  if (permissions.value.has('*:*:*') || permissions.value.has(key)) return true
  const [group, action] = key.split(':')
  return permissions.value.has(`${group}:*`) || permissions.value.has(`*:${action}`)
}
const visibleTabs = computed(() => ({
  matches: permitted('dealer:battle'),
  orders: permitted('dealer:drink') && permitted('order:view'),
  players: permitted('dealer:player'),
  packages: permitted('player:view') && permitted('order:create') && permitted('payment:create'),
  gifts: isManager.value || permitted('dealer:gift-query') || permitted('dealer:gift-redeem'),
  overview: permitted('dealer:operation') || permitted('dealer:worklog')
}))
const canSwitchStore = computed(() => permitted('dealer:switch-store'))
const isManager = computed(() => ['MANAGER', 'OWNER'].includes(profile.value?.user?.role))
const isDealer = computed(() => profile.value?.user?.role === 'DEALER' && !isManager.value)
const currentUserId = computed(() => Number(profile.value?.user?.id || 0))
const filteredOrders = computed(() => orders.value.filter(o => orderView.value === 'active' ? [0,1].includes(o.status) : orderView.value === 'done' ? o.status === 2 : [3,4].includes(o.status)))
function orderCount(view: 'active'|'done'|'closed') { return orders.value.filter(o => view === 'active' ? [0,1].includes(o.status) : view === 'done' ? o.status === 2 : [3,4].includes(o.status)).length }
function drinkCard(units: number | null | undefined) { return `${((units || 0)/1000).toFixed(1)} 张酒卡` }

function ok(msg: string) { notice.value = msg; error.value = ''; setTimeout(() => { notice.value = '' }, 1800) }
function clearSession() {
  sessionStorage.removeItem('somtop.accessToken')
  sessionStorage.removeItem('somtop.storeId')
  token.value = ''; profile.value = null
  resetBusinessData()
}
function fail(e: unknown) {
  const status = (e as any)?.response?.status
  const code = (e as any)?.code
  const message = (e as any)?.response?.data?.message
  if (status === 401) { clearSession(); error.value = '登录已过期，请重新登录'; return }
  if ((e as any)?.name === 'OfflineError' || !navigator.onLine) {
    online.value = false
    error.value = '当前网络已断开：数据可能过期，写操作不会离线排队；恢复后请核对提交结果。'
    return
  }
  if (['ERR_NETWORK', 'ECONNABORTED', 'ETIMEDOUT'].includes(code)) {
    error.value = '网络请求未完成：数据可能过期，写操作不会离线排队；请恢复网络后刷新，并用原操作安全重试。'
    return
  }
  error.value = message || (e instanceof Error ? e.message : '操作失败')
}
function ensureOnline() {
  if (navigator.onLine) { online.value = true; return }
  const e = new Error('当前离线')
  e.name = 'OfflineError'
  throw e
}

async function apiGet<T>(path: string): Promise<T> {
  const res = await http.get<ApiResult<T>>(path)
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}
async function apiPost<T>(path: string, body: any = {}, idem?: string): Promise<T> {
  ensureOnline()
  const config = idem ? { headers: { 'Idempotency-Key': idem } } : undefined
  const res = await http.post<ApiResult<T>>(path, body, config)
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}
function idem(prefix: string) { return `${prefix}:${Date.now()}:${Math.random().toString(36).slice(2, 7)}` }

async function doLogin() {
  error.value = ''
  if (!account.value.username.trim() || !account.value.password) { error.value = '请输入账号和密码'; return }
  try {
    ensureOnline()
    await login(account.value.username.trim(), account.value.password, false, account.value.tenantCode, 'dealer')
    if (rememberUsername.value) {
      localStorage.setItem('somtop.dealer.username', account.value.username.trim())
      localStorage.setItem('somtop.dealer.remember', '1')
    } else {
      localStorage.removeItem('somtop.dealer.username')
      localStorage.removeItem('somtop.dealer.remember')
    }
    account.value.password = ''
    token.value = sessionStorage.getItem('somtop.accessToken') || ''
    await boot()
  } catch (e) { fail(e) }
}
async function doLogout() { try { if (navigator.onLine) await logout() } finally { clearSession(); storeModal.value = false } }

function resetBusinessData() {
  matches.value = []; templates.value = []; rooms.value = []; orders.value = []; players.value = []
  dealerContext.value = { pendingCount: 0, currentTable: null }
  giftPhone.value=''; clearGiftSearch(); gifts.value = []; workLogs.value = []; overview.value = {}; selected.value = null; assets.value = null
  clockPage.value = false; clockState.value = null
  assignmentBoard.value = { assignments: [], operations: [], audits: [] }; staffDealers.value = []; transferTargets.value = {}
  movePlans.value = []; planSourceId.value = 0; planTargets.value = {}
  redeemResult.value = null; voucherPreview.value = null; redeemCode.value = ''; keyword.value = ''; createOpen.value = false
  playerAction.value = null; eventKeys.value = {}; settleOpen.value = false; settleRows.value = []
  packages.value = []; chosenPackage.value = 0; posReceived.value = false; packageKey.value = ''
  form.value.templateId = 0; form.value.roomIds = []; form.value.name = ''
  const first = Object.entries(visibleTabs.value).find(([, visible]) => visible)?.[0] as typeof tab.value | undefined
  tab.value = first || 'matches'
}

async function boot() {
  loading.value = true; error.value = ''
  try {
    profile.value = await me()
    applyUserBrand()
    if (profile.value?.user?.audience !== 'dealer') { clearSession(); throw new Error('当前会话不是荷官端会话，请重新登录') }
    if (!Object.values(visibleTabs.value).some(Boolean)) { clearSession(); throw new Error('当前门店没有可用的荷官端权限') }
    if (!visibleTabs.value[tab.value]) resetBusinessData()
    if (visibleTabs.value.matches) {
      await loadCreateOptions()
      if (!form.value.templateId && templates.value[0]) form.value.templateId = templates.value[0].id
    }
    const jobs: Promise<void>[] = []
    if (visibleTabs.value.matches) jobs.push(loadMatches())
    if (visibleTabs.value.orders) jobs.push(loadOrders(), loadDealerContext())
    if (visibleTabs.value.players || visibleTabs.value.packages) jobs.push(loadPlayers())
    if (visibleTabs.value.packages) jobs.push(loadPackages())
    if (visibleTabs.value.overview) jobs.push(loadOverview())
    await Promise.all(jobs)
    if ((profile.value?.stores || []).length > 1 && canSwitchStore.value && !currentStore.value) storeModal.value = true
    return true
  } catch (e) { fail(e); return false } finally { loading.value = false }
}
async function loadCreateOptions() {
  const [templatesResponse, roomsResponse] = await Promise.all([apiGet<any[]>('/v1/battle-templates'), apiGet<any[]>('/v1/rooms')])
  templates.value = templatesResponse.filter(x => x.status === 1 && (isManager.value
    || (String(x.tableMode).toUpperCase() !== 'MULTI' && String(x.battleType).toUpperCase() !== 'MTT')))
  rooms.value = roomsResponse.filter(x => x.status === 1)
}

async function changeStore(storeId: number) {
  if (switching.value || storeId === profile.value?.user?.storeId) { storeModal.value = false; return }
  switching.value = true; error.value = ''
  try {
    ensureOnline()
    await switchStore(storeId)
    token.value = sessionStorage.getItem('somtop.accessToken') || ''
    resetBusinessData()
    storeModal.value = false
    if (await boot()) ok('已切换门店，业务数据已刷新')
  } catch (e) { fail(e) } finally { switching.value = false }
}

function loadMatches() {
  const session = token.value
  const status = statusFilter.value
  if (matchRequest && matchRequest.token === session && matchRequest.status === status) return matchRequest.pending
  const pending = apiGet<any>(`/v1/battles?page=1&pageSize=50${status === undefined ? '' : '&status=' + status}`)
    .then(result => {
      if (matchRequest?.pending === pending && token.value === session && statusFilter.value === status) {
        matches.value = result.rows || []
      }
    })
    .catch(error => {
      if (matchRequest?.pending === pending && token.value === session && statusFilter.value === status) throw error
    })
    .finally(() => {
      if (matchRequest?.pending === pending) matchRequest = undefined
    })
  matchRequest = { token: session, status, pending }
  return pending
}
function returnToMatches() {
  selected.value = null
  clockPage.value = false
  clockState.value = null
  loadMatches().catch(fail)
}
async function loadOrders() {
  const res = await apiGet<any>('/v1/orders?page=1&pageSize=100')
  orders.value = res.rows || []
}
async function loadDealerContext() {
  dealerContext.value = await apiGet<any>('/v1/orders/dealer-context')
}
async function returnToCurrentTable() {
  const battleId = dealerContext.value?.currentTable?.battleId
  if (!battleId) return
  tab.value = 'matches'
  await openBattle({ id: Number(battleId) })
}
async function loadPlayers() {
  const res = await apiGet<any>(`/v1/players?page=1&pageSize=50&keyword=${encodeURIComponent(keyword.value)}`)
  players.value = res.rows || []
}
async function loadOverview() {
  const [o, w] = await Promise.all([
    permitted('dealer:operation') ? apiGet<any>(`/v1/dealer/overview?period=${overviewPeriod.value}`) : Promise.resolve({}),
    permitted('dealer:worklog') ? apiGet<any[]>(`/v1/dealer/work-logs?period=${workPeriod.value}`) : Promise.resolve([])
  ])
  overview.value = o; workLogs.value = w || []
}
async function loadConsumptionRanking() {
  if (!permitted('dealer:operation')) { consumptionRanking.value = []; return }
  const result = await apiGet<any>(`/v1/dealer/consumption-ranking?period=${rankingPeriod.value}&page=${rankingPage.value}`)
  consumptionRanking.value = result.rows || []
}
async function refreshMatches() {
  if (refreshingMatches.value || loading.value || switching.value || createOpen.value || storeModal.value) return
  refreshingMatches.value = true
  try {
    await loadMatches()
    ok('已刷新')
  } catch (e) { fail(e) } finally { refreshingMatches.value = false }
}

const giftPhone = ref('')
const choiceRows = ref<any[]>([])
const giftSearchDone = ref(false)
const claimBusy = ref(false)
function clearGiftSearch() { choiceRows.value=[]; giftSearchDone.value=false }
async function searchChoices(){
  const phone=giftPhone.value.trim()
  clearGiftSearch()
  if (!/^\d{11}$/.test(phone)) {error.value='请输入完整手机号';return}
  try {
    const rows=await apiGet<any[]>('/v1/gifts/choices/pending?phone='+encodeURIComponent(phone))
    if (phone!==giftPhone.value.trim()) return
    choiceRows.value=rows.map(v=>({...v, selected:[]})); giftSearchDone.value=true
  } catch(e){fail(e)}
}
async function claimChoice(v:any, fromCode=false){
  if(claimBusy.value || v.selected.length!==v.choice.count || !window.confirm('确认已向'+v.playerName+'交付：'+v.selected.join('、')+'？'))return
  claimBusy.value=true
  try {
    const key=v.idempotencyKey||(v.idempotencyKey=idem('gift-choice'))
    const result=await apiPost('/v1/gifts/choices/'+encodeURIComponent(v.code)+'/redeem',{selected:v.selected},key)
    ok('礼包已核销：'+v.selected.join('、'))
    if(fromCode){ redeemResult.value=result; redeemCode.value=''; voucherPreview.value=null; await loadGifts() }
    else await searchChoices()
  }catch(e){fail(e)}finally{claimBusy.value=false}
}
async function loadGifts() { gifts.value = permitted('gift:view') ? await apiGet<any[]>('/v1/gifts') : [] }
function giftCodeInput() { const value=redeemCode.value.trim(); return /^\d{6}$/.test(value) ? `GIFT-${value}` : value }
async function lookupGift() {
  voucherPreview.value = null; redeemResult.value = null
  if (!redeemCode.value.trim()) { error.value = '请输入礼包码'; return }
  try {
    const voucher=await apiGet<any>(`/v1/gifts/vouchers/lookup?code=${encodeURIComponent(giftCodeInput())}`)
    voucherPreview.value = {...voucher,selected:[]}
  }
  catch (e) { fail(e) }
}
async function redeemGift() {
  if (!voucherPreview.value?.redeemable || voucherPreview.value?.choice || voucherPreview.value.code !== giftCodeInput() || redeeming.value) return
  redeeming.value = true
  try { redeemResult.value = await apiPost('/v1/gifts/redeem', { code: giftCodeInput() }, idem('gift')); ok('礼包核销成功'); redeemCode.value = ''; voucherPreview.value = null; await loadGifts() }
  catch (e) { fail(e); voucherPreview.value = null } finally { redeeming.value = false }
}

function goTab(t: typeof tab.value) {
  if (!visibleTabs.value[t]) { error.value = '当前账号没有此页面权限'; return }
  tab.value = t; selected.value = null; assets.value = null; error.value = ''
  clockPage.value = false; clockState.value = null
  if (t === 'matches') loadMatches().catch(fail)
  if (t === 'orders') loadOrders().catch(fail)
  if (t === 'players' || t === 'packages') loadPlayers().catch(fail)
  if (t === 'packages') loadPackages().catch(fail)
  if (t === 'overview') Promise.all([loadOverview(), loadConsumptionRanking()]).catch(fail)
  if (t === 'gifts') loadGifts().catch(fail)
}
function fmt(s: string) { return (s || '').replace('T',' ').slice(0,16) }
function statusText(s: number) { return ({ 0: '未开始', 1: '开放落座', 2: '进行中', 3: '已结算', 4: '已作废' } as any)[s] || '未知' }
function playerStatus(s: number) { return ({ 0: '已报名', 1: '已落座', 2: '已掉落', 3: '已退赛', 4: '已移除', 5: '待付游戏卡' } as any)[s] || '—' }
function orderStatus(s: number) { return ({ 0: '待处理', 1: '配送中', 2: '已完成', 3: '已关闭', 4: '已退款' } as any)[s] || '—' }
function seatOf(tableId: number, seat: number) { return (selected.value?.players || []).find((p: any) => p.tableId === tableId && p.seatNo === seat) }
const dealerSeats9 = [
  { left: '68%', top: '10%' }, { left: '86%', top: '32%' }, { left: '86%', top: '58%' },
  { left: '72%', top: '84%' }, { left: '50%', top: '84%' }, { left: '28%', top: '84%' },
  { left: '14%', top: '58%' }, { left: '14%', top: '32%' }, { left: '32%', top: '10%' }
]
const dealerSeats10 = [
  { left: '68%', top: '10%' }, { left: '86%', top: '32%' }, { left: '86%', top: '58%' },
  { left: '78%', top: '84%' }, { left: '60%', top: '84%' }, { left: '40%', top: '84%' },
  { left: '22%', top: '84%' }, { left: '14%', top: '58%' }, { left: '14%', top: '32%' },
  { left: '32%', top: '10%' }
]
const dealerSeats6 = [
  { left: '68%', top: '12%' }, { left: '86%', top: '40%' }, { left: '68%', top: '80%' },
  { left: '32%', top: '80%' }, { left: '14%', top: '40%' }, { left: '32%', top: '12%' }
]
function dealerSeatStyle(table: any, n: number) {
  const count = Number(table?.seatCount) || 9
  const list = count === 10 ? dealerSeats10 : count === 6 ? dealerSeats6 : dealerSeats9
  return list[(n - 1) % list.length]
}
function dealerSeatClick(table: any, n: number) {
  const p = seatOf(table.id, n)
  if (p) openPlayerActions(p)
  else chooseSeat(table, n)
}

function activeAssignment(tableId: number) {
  return (assignmentBoard.value.assignments || []).find((a: any) =>
    Number(a.tableId) === Number(tableId) && a.active)
}
function canOperatePlayer(p: any) {
  const assignment = activeAssignment(p?.tableId)
  return currentUserId.value > 0
    && Number(assignment?.battleId) === Number(selected.value?.battle?.id)
    && Number(assignment?.dealerId) === currentUserId.value
}
async function loadAssignmentBoard() {
  if (!selected.value) return
  assignmentBoard.value = await apiGet<any>(`/v1/battles/${selected.value.battle.id}/table-assignments`)
}
async function loadMovePlans() {
  if (!selected.value || !isMultiBattle.value) { movePlans.value = []; return }
  movePlans.value = await apiGet<any[]>(`/v1/battles/${selected.value.battle.id}/move-plans`)
}
function choosePlanSource(tableId:number) { planSourceId.value = tableId; planTargets.value = {} }
async function submitMovePlan() {
  if (!selected.value || !isBattleController.value || !planReady.value || planSubmitting.value) return
  const source = selected.value.tables.find((t:any) => t.id === planSourceId.value)
  const lines = planSourcePlayers.value.map((p:any) => `${p.name}（${p.seatNo}号座）→ ${selected.value.tables.find((t:any) => t.id === Number(planTargets.value[p.playerId]))?.tableName}`)
  if (!window.confirm(`确认腾空「${source?.tableName}」并安排以下玩家扫码迁座？\n${lines.join('\n')}\n\n提交后玩家需扫目标桌的空座码，原座会在扫码成功时释放。`)) return
  planSubmitting.value = true
  try {
    movePlans.value = await apiPost<any[]>(`/v1/battles/${selected.value.battle.id}/move-plans`, {
      sourceTableId:planSourceId.value,
      targets:planSourcePlayers.value.map((p:any) => ({ playerId:p.playerId, tableId:Number(planTargets.value[p.playerId]) }))
    })
    ok('拼桌计划已保存，请通知玩家扫码目标桌空座')
  } catch (e) { fail(e); await reloadBattle().catch(() => {}) }
  finally { planSubmitting.value = false }
}
async function cancelMovePlan(plan:any) {
  if (!isBattleController.value) return
  const reason = window.prompt(`取消 ${plan.name} 前往 ${plan.toTableName} 的迁座安排，请填写原因`)
  if (!reason?.trim()) return
  try { movePlans.value = await apiPost<any[]>(`/v1/battles/${selected.value.battle.id}/move-plans/${plan.id}/cancel`, { reason:reason.trim() }); ok('该玩家迁座计划已取消') }
  catch (e) { fail(e); await reloadBattle().catch(() => {}) }
}
function sourceMoveState(table:any) {
  const plans = movePlans.value.filter(p => Number(p.fromTableId) === Number(table.id))
  return { total:plans.length, pending:plans.filter(p => p.status === 'PENDING').length,
    remaining:(selected.value?.players || []).filter((p:any) => p.tableId === table.id && [1,5].includes(p.status)).length }
}
async function finishMoveSource(table:any) {
  if (!isBattleController.value || table.closedAt || !sourceMoveState(table).total
      || sourceMoveState(table).pending || sourceMoveState(table).remaining) return
  if (!window.confirm(`确认关闭「${table.tableName}」？本桌荷官认领将结束，座位码不再用于本场比赛。公共盲注时钟请你稍后手动继续。`)) return
  try { applyBattleDetail(await apiPost(`/v1/battles/${selected.value.battle.id}/tables/${table.id}/close-move`, {})); await loadAssignmentBoard(); ok('来源桌已关闭；请在盲注时钟页手动继续时钟') }
  catch (e) { fail(e); await reloadBattle().catch(() => {}) }
}
async function showMovePlan() {
  clockPage.value = false
  await nextTick()
  if (!movePlanPanel.value) return
  movePlanPanel.value.open = true
  movePlanPanel.value.scrollIntoView({ behavior: 'smooth', block: 'start' })
}
async function openBattle(b: any) {
  try {
    clockPage.value = false; clockState.value = null
    selected.value = await apiGet<any>(`/v1/battles/${b.id}`)
    selectedTableId.value = selected.value.tables?.[0]?.id || 0
    updatePendingDeadlines(selected.value)
    await loadAssignmentBoard()
    await loadMovePlans()
    if (isManager.value && permitted('user:view')) {
      const users = await apiGet<any[]>('/v1/users')
      staffDealers.value = users.filter((u: any) => u.roleKey === 'DEALER' && u.status === 1)
    }
    error.value = ''
    offerSingleTableSettlement()
  } catch (e) { fail(e) }
}
async function reloadBattle() {
  if (!selected.value) return
  const previous = selected.value
  const session = token.value
  const detail = await apiGet<any>(`/v1/battles/${previous.battle.id}`)
  if (selected.value !== previous || token.value !== session) return
  applyBattleDetail(detail)
  await loadAssignmentBoard()
  await loadMovePlans()
  if (clockPage.value) await loadClock()
  offerSingleTableSettlement()
}
function offerSingleTableSettlement() {
  const battle = selected.value?.battle
  if (!battle || !automaticSettlement.value || (isMttBattle.value && !isBattleController.value)
      || (isMttBattle.value && pendingMovePlans.value.length) || battle.status !== 2 || !permitted('battle:settle')
      || promptedSettlements.has(battle.id) || settlePrompt.value || settleOpen.value || playerAction.value) return
  const players = selected.value.players || []
  if (players.length < 2 || players.filter((p:any) => p.status === 1).length !== 1
      || players.filter((p:any) => p.status === 2).length !== players.length - 1) return
  promptedSettlements.add(battle.id)
  settlePrompt.value = true
}
async function claimTable(t: any) {
  if (assignmentSubmitting.value || !window.confirm(`确认认领「${t.tableName}」并成为当前主荷官？`)) return
  assignmentSubmitting.value = t.id
  try { assignmentBoard.value = await apiPost(`/v1/battles/${selected.value.battle.id}/tables/${t.id}/claim`); ok('已认领本桌') }
  catch (e) { fail(e); await loadAssignmentBoard() } finally { assignmentSubmitting.value = 0 }
}
async function transferTable(t: any) {
  const dealerId = Number(transferTargets.value[t.id] || 0)
  if (!dealerId || assignmentSubmitting.value) { error.value = '请选择接任荷官'; return }
  const dealer = staffDealers.value.find((u: any) => u.id === dealerId)
  if (!window.confirm(`确认将「${t.tableName}」交接给 ${dealer?.displayName || dealer?.nickname}？旧荷官写权限立即失效。`)) return
  assignmentSubmitting.value = t.id
  try {
    assignmentBoard.value = await apiPost(`/v1/battles/${selected.value.battle.id}/tables/${t.id}/transfer`, { dealerId, reason: '店长现场交接' })
    transferTargets.value[t.id] = 0; ok('牌桌已交接')
  } catch (e) { fail(e); await loadAssignmentBoard() } finally { assignmentSubmitting.value = 0 }
}
async function revokeTable(t: any) {
  if (assignmentSubmitting.value || !window.confirm(`确认撤销「${t.tableName}」当前负责人？撤销后本桌玩家写操作暂停。`)) return
  assignmentSubmitting.value = t.id
  try { assignmentBoard.value = await apiPost(`/v1/battles/${selected.value.battle.id}/tables/${t.id}/revoke`, { reason: '店长现场撤销' }); ok('已撤销本桌负责人') }
  catch (e) { fail(e); await loadAssignmentBoard() } finally { assignmentSubmitting.value = 0 }
}
async function openSeating() {
  if (!window.confirm(`确认开放「${selected.value.battle.name}」落座？开放后顾客可扫码确认座位。`)) return
  try { await apiPost(`/v1/battles/${selected.value.battle.id}/open-seating`); ok('已开放落座'); await reloadBattle() } catch (e) { fail(e) }
}
async function startBattle() {
  const seated = selected.value.players.filter((p:any)=>p.status===1).length
  const pending = selected.value.players.filter((p:any)=>p.status===5).length
  if (pending > 0) {
    error.value = `仍有 ${pending} 名橙色就绪玩家未消耗游戏卡，需完成游戏卡报名后才能开局`
    return
  }
  if (seated < 2) { error.value = '至少 2 人落座才能开局'; return }
  if (!window.confirm(`确认开始「${selected.value.battle.name}」？目前 ${seated} 人已落座，开始后顾客不能自行选座。`)) return
  try { await apiPost(`/v1/battles/${selected.value.battle.id}/start`); ok('已开局'); await reloadBattle() } catch (e) { fail(e) }
}
async function joinPlayer() {
  if (!joinSid.value || joiningPlayer.value) return
  if (!window.confirm(`确认给 ${joinSid.value} 报名「${selected.value.battle.name}」？将按本场模板扣游戏卡。`)) return
  joiningPlayer.value = true
  try { await apiPost(`/v1/battles/${selected.value.battle.id}/players`, { sid:joinSid.value }); joinOpen.value=false; joinSid.value=''; ok('已报名'); await reloadBattle() } catch (e) { fail(e) } finally { joiningPlayer.value=false }
}
async function seatPlayer() {
  if (seating.value || !seatTarget.value || !seatSid.value || !selected.value) return
  const target = seatTarget.value
  if (!window.confirm(`确认将 ${seatSid.value} 安排在「${target.tableName}」${target.seatNo} 号座？`)) return
  seating.value = true
  try {
    await apiPost(`/v1/battles/${selected.value.battle.id}/players/${encodeURIComponent(seatSid.value)}/seat`, { tableId: target.tableId, seatNo: target.seatNo })
    seatTarget.value = null; seatSid.value = ''; ok('已落座'); await reloadBattle()
  } catch (e) { fail(e); await reloadBattle() } finally { seating.value = false }
}
function chooseSeat(t:any, n:number) {
  if (selected.value?.battle?.status!==1 || seatOf(t.id,n)) return
  seatTarget.value={tableId:t.id,seatNo:n,tableName:t.tableName}; seatSid.value=''
}
function actionKey(action: string) {
  if (!eventKeys.value[action]) eventKeys.value[action] = newUuid()
  return eventKeys.value[action]
}
function packageSeatEligible(player: any, battleStatus: number) {
  return player?.status === 5 || (battleStatus === 2 && player?.status === 1 && canOperatePlayer(player))
}
function openPlayerActions(p: any) {
  playerAction.value = p
  loadAssignmentBoard().catch(fail)
  playerPackageConfirm.value = null
  playerPackageKey.value = ''
  eventKeys.value = { zero: newUuid(), rebuy: newUuid(), addon: newUuid(), drop: newUuid(), withdraw: newUuid(), cancelPending: newUuid() }
  error.value = ''
  if ((p.status === 5 || p.status === 1) && permitted('order:create') && permitted('payment:create')) loadPackages().catch(fail)
}
function choosePlayerPackage(pkg: any) {
  if (!playerAction.value?.tableId || !playerAction.value?.seatNo || !packageSeatEligible(playerAction.value, selected.value?.battle?.status)) return
  playerPackageConfirm.value = { ...pkg, battleId: selected.value.battle.id, status: playerAction.value.status, playerId: playerAction.value.id, sid: playerAction.value.sid,
    playerName: playerAction.value.name, tableId: playerAction.value.tableId,
    tableName: playerTableName(playerAction.value), seatNo: playerAction.value.seatNo }
  playerPackageMethod.value = 'POS_QR'
  playerPackageKey.value = newUuid()
}
async function confirmPlayerPackage() {
  const choice = playerPackageConfirm.value
  if (!choice || playerPackageSubmitting.value || !selected.value?.battle?.id) return
  playerPackageSubmitting.value = true
  try {
    const latest = await apiGet<any>(`/v1/battles/${choice.battleId}`)
    const player = latest.players.find((p:any) => p.id === choice.playerId && p.sid === choice.sid)
    if (selected.value?.battle?.id !== choice.battleId || !player || player.status !== choice.status || !packageSeatEligible(player, latest.battle.status) || player.tableId !== choice.tableId || player.seatNo !== choice.seatNo)
      throw new Error('玩家座位或参赛状态已变化，请刷新比赛后重新核对')
    const available = await apiGet<any[]>('/v1/orders/packages')
    if (!available.some((p:any) => p.id === choice.id && p.gameCardItemId === latest.config?.gameCard?.itemId && p.priceCent === choice.priceCent))
      throw new Error('套餐已变化，请重新选择并核对金额')
    const result = await apiPost<any>('/v1/orders/package-pos',
      { playerSid: choice.sid, packageId: choice.id, posMethod: playerPackageMethod.value, posReceived: true },
      playerPackageKey.value)
    playerPackageConfirm.value = null
    applyBattleDetail(await apiGet<any>(`/v1/battles/${latest.battle.id}`))
    ok(`${choice.playerName} 的「${choice.name}」已发卡，订单 #${result.order.id}；${choice.status === 5 ? '请顾客刷新资产后报名' : '可继续办理现场操作'}`)
    if (visibleTabs.value.orders) await loadOrders().catch(fail)
  } catch (e) { fail(e) } finally { playerPackageSubmitting.value = false }
}
function applyBattleDetail(detail: any) {
  selected.value = detail
  if (!detail.tables?.some((t: any) => t.id === selectedTableId.value)) selectedTableId.value = detail.tables?.[0]?.id || 0
  updatePendingDeadlines(detail)
  if (playerAction.value) playerAction.value = detail.players.find((p:any) => p.id === playerAction.value.id) || null
}
function updatePendingDeadlines(detail: any) {
  const now = Date.now()
  for (const p of detail.players || []) if (p.status === 5 && p.pendingSeconds != null)
    pendingDeadlines.set(p.id, now + Number(p.pendingSeconds) * 1000)
}
function pendingCountdown(p: any) {
  const seconds = Math.max(0, Math.ceil(((pendingDeadlines.get(p?.id) || seatClock.value) - seatClock.value) / 1000))
  return `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`
}
async function cancelPendingSeat() {
  const p = playerAction.value
  if (!p || p.status !== 5 || eventSubmitting.value || !canOperatePlayer(p)) return
  if (!window.confirm(`确认取消 ${p.name} 在 ${playerTableName(p)} ${p.seatNo} 号座的待付占座？该座位会立即释放，玩家可重新扫码。`)) return
  eventSubmitting.value = true
  try {
    const detail = await apiPost(`/v1/battles/${selected.value.battle.id}/players/${encodeURIComponent(p.sid)}/cancel-pending-seat`,
      { tableId:p.tableId }, actionKey('cancelPending'))
    applyBattleDetail(detail); playerAction.value = null; ok('待付占座已取消，座位已释放')
  } catch (e) { fail(e); await reloadBattle().catch(() => {}) } finally { eventSubmitting.value = false }
}
function playerTableName(p: any) { return selected.value?.tables?.find((t:any) => t.id === p?.tableId)?.tableName || '未落座' }
const tieredRebuy = computed(() => selected.value?.config?.chipConfig?.rebuyMode === 'LEVELS')
function rebuySummary(config: any) {
  if (config?.gameCard?.rebuyQty === 0) return '未启用'
  const chips = config?.chipConfig
  if (chips?.rebuyMode !== 'LEVELS') return chips?.rebuyChips ? `${chips.rebuyChips} 码` : '待配置'
  return (chips.rebuyTiers || []).map((tier: any) => {
    const levels = tier.fromLevel === tier.toLevel ? tier.fromLevel : `${tier.fromLevel}–${tier.toLevel}`
    return `第 ${levels} 级 ${tier.chips} 码`
  }).join(' · ')
}
async function refreshRebuyOffer() {
  const battle = selected.value
  if (!battle || !tieredRebuy.value || eventSubmitting.value) return
  const detail = await apiGet<any>(`/v1/battles/${battle.battle.id}`)
  if (selected.value === battle && !eventSubmitting.value) battle.rebuyOffer = detail.rebuyOffer
}
function liveRule(type: 'rebuy'|'addon') {
  const cfg = selected.value?.config || {}
  const rebuy = type === 'rebuy'
  return {
    qty: Number(cfg.gameCard?.[rebuy ? 'rebuyQty' : 'addOnQty'] || 0),
    chips: Number((rebuy && tieredRebuy.value ? selected.value?.rebuyOffer?.chips
      : cfg.chipConfig?.[rebuy ? 'rebuyChips' : 'addOnChips']) || 0),
    limit: Number(cfg.liveEventRules?.[rebuy ? 'rebuyLimit' : 'addOnLimit'] || 0),
    cutoff: Number(cfg.liveEventRules?.[rebuy ? 'rebuyCutoffMinutes' : 'addOnCutoffMinutes'] || 0),
  }
}
function liveCutoffText(type: 'rebuy'|'addon') {
  const rules = selected.value?.config?.liveEventRules
  if (type === 'rebuy' && tieredRebuy.value) {
    const level = selected.value?.rebuyOffer?.level
    return `${level ? `第 ${level} 级 · ` : ''}${liveRule(type).chips ? '当前开放' : '当前未开放'}`
  }
  const cutoffLevel = type === 'rebuy' ? rules?.rebuyCutoffLevel : rules?.addOnCutoffLevel
  if (cutoffLevel) return `第 ${cutoffLevel} 级结束后截止`
  const rule = liveRule(type)
  if (!rule.cutoff) return '不限时间'
  const start = selected.value?.battle?.startTime
  if (!start) return `开局后 ${rule.cutoff} 分钟截止`
  const d = new Date(String(start).replace(' ', 'T')); d.setMinutes(d.getMinutes() + rule.cutoff)
  return `${d.toLocaleString('zh-CN', { hour12:false })} 截止`
}
async function markChipsZero() {
  const p = playerAction.value
  if (!p || eventSubmitting.value || !Number(p.chips)) return
  if (!window.confirm(`确认 ${p.name} 已筹码归零？将保留 ${playerTableName(p)} ${p.seatNo} 号原座，随后由玩家决定是否 Rebuy。`)) return
  eventSubmitting.value = true
  try {
    const detail = await apiPost(`/v1/battles/${selected.value.battle.id}/players/${encodeURIComponent(p.sid)}/chips-zero`, { tableId:p.tableId }, actionKey('zero'))
    applyBattleDetail(detail); ok('已记录筹码归零，原座保留；请询问玩家是否 Rebuy')
  } catch (e) { fail(e); await reloadBattle().catch(() => {}) } finally { eventSubmitting.value = false }
}
async function runLiveEvent(type: 'rebuy'|'addon') {
  const p = playerAction.value
  const battleId = selected.value?.battle.id
  if (!p || !battleId || eventSubmitting.value) return
  const rebuy = type === 'rebuy'
  const usesLevels = rebuy && tieredRebuy.value
  const name = rebuy ? 'Rebuy' : 'Add-on'
  eventSubmitting.value = true
  try {
    if (usesLevels) {
      const latest = await apiGet<any>(`/v1/battles/${battleId}`)
      if (selected.value?.battle.id !== battleId || playerAction.value?.id !== p.id) return
      applyBattleDetail(latest)
    }
    const rule = liveRule(type)
    if (!rule.qty) { error.value = `本场未启用 ${name}`; return }
    if (rebuy && (!playerAction.value || Number(playerAction.value.chips) !== 0)) { error.value = '请先确认筹码归零'; return }
    if (usesLevels && !rule.chips) { error.value = '当前盲注阶段未开放 Rebuy'; return }
    if (!window.confirm(`${p.name} · ${playerTableName(p)} ${p.seatNo} 号座
确认办理 ${name}：扣游戏卡 ${rule.qty} 张，发放 ${rule.chips} 筹码。
不收取 POS、现金、钱包或欠费。`)) return
    const detail = await apiPost(`/v1/battles/${battleId}/players/${encodeURIComponent(p.sid)}/${rebuy ? 'rebuy' : 'add-on'}`,
      { tableId:p.tableId, ...(usesLevels ? { expectedChips: rule.chips } : {}) }, actionKey(type))
    applyBattleDetail(detail); playerAction.value = null; ok(`${name} 已完成，游戏卡流水与筹码已同步`)
  } catch (e) { fail(e); await reloadBattle().catch(() => {}) } finally { eventSubmitting.value = false }
}
async function dropPlayer() {
  const p = playerAction.value
  if (!p || eventSubmitting.value) return
  const refused = Number(p.chips) === 0
  if (!window.confirm(refused ? `确认 ${p.name} 已明确拒绝 Rebuy？确认后才掉落并释放 ${playerTableName(p)} ${p.seatNo} 号座。` : `确认将 ${p.name} 掉落并释放原座？`)) return
  eventSubmitting.value = true
  try {
    const detail = await apiPost(`/v1/battles/${selected.value.battle.id}/players/${encodeURIComponent(p.sid)}/drop`, { tableId:p.tableId, reason:refused ? '玩家明确拒绝 Rebuy' : '荷官现场掉落' }, actionKey('drop'))
    applyBattleDetail(detail); playerAction.value = null; ok('已掉落并释放原座'); offerSingleTableSettlement()
  } catch (e) { fail(e) } finally { eventSubmitting.value = false }
}
async function withdrawPlayer() {
  const p = playerAction.value
  if (!p || eventSubmitting.value || !window.confirm(`确认 ${p.name} 从 ${playerTableName(p)} ${p.seatNo} 号座退赛？退赛不自动退游戏卡。`)) return
  eventSubmitting.value = true
  try {
    const detail = await apiPost(`/v1/battles/${selected.value.battle.id}/players/${encodeURIComponent(p.sid)}/withdraw`, { tableId:p.tableId, reason:'荷官现场退赛' }, actionKey('withdraw'))
    applyBattleDetail(detail); playerAction.value = null; ok('已退赛'); await loadAssignmentBoard()
  } catch (e) { fail(e); await reloadBattle() } finally { eventSubmitting.value = false }
}
async function openSettlement() {
  settlePrompt.value = false
  if (automaticSettlement.value) {
    try {
      const preview = await apiGet<any>(`/v1/battles/${selected.value.battle.id}/settlement/${isMttBattle.value ? 'mtt-preview' : 'preview'}`)
      settleRows.value = preview.players
    } catch (e) { fail(e); return }
  } else {
    settleRows.value = selected.value.players.filter((p:any) => ![3,4].includes(p.status)).map((p:any) => ({ sid:p.sid, name:p.name, rank:null, score:0 }))
  }
  settleKey.value = newUuid(); settleOpen.value = true
}
async function submitSettlement() {
  if (settleSubmitting.value) return
  if (automaticSettlement.value) {
    if (!window.confirm(`确认按掉落顺序结算 ${settleRows.value.length} 名玩家？名次积分与奖品按本场比赛模板发放。`)) return
    settleSubmitting.value = true
    try {
      const detail = await apiPost(`/v1/battles/${selected.value.battle.id}/settlement/${isMttBattle.value ? 'mtt-auto' : 'auto'}`, {}, settleKey.value)
      applyBattleDetail(detail); settleOpen.value = false; ok('比赛已按掉落顺序结算')
    } catch (e) { fail(e); await reloadBattle().catch(() => {}) } finally { settleSubmitting.value = false }
    return
  }
  const rows = settleRows.value.filter(r => Number(r.rank) > 0).map(r => ({ sid:r.sid, rank:Number(r.rank), score:Number(r.score) || 0 }))
  if (!rows.length) { error.value = '请至少为一名玩家填写名次'; return }
  if (rows.some(r => !Number.isInteger(r.rank) || r.rank < 1 || !Number.isInteger(r.score) || r.score < 0)) { error.value = '名次须为正整数，得分须为非负整数'; return }
  if (new Set(rows.map(r => r.rank)).size !== rows.length) { error.value = '名次不能重复'; return }
  if (!window.confirm(`确认按最新名单结算 ${rows.length} 名玩家？结算后比赛只读。`)) return
  settleSubmitting.value = true
  try {
    const detail = await apiPost(`/v1/battles/${selected.value.battle.id}/settlement`, { players:rows }, settleKey.value)
    applyBattleDetail(detail); settleOpen.value = false; ok('比赛已结算')
  } catch (e) { fail(e) } finally { settleSubmitting.value = false }
}
function openActionDialog(title: string, fields: any[], submit: (v: any) => Promise<void>, description = '') {
  actionError.value = ''; actionDialog.value = { title, description, fields, submit }
}
function closeActionDialog() { if (!actionSubmitting.value) actionDialog.value = null }
async function submitActionDialog() {
  if (!actionDialog.value || actionSubmitting.value) return
  const values: any = {}; for (const f of actionDialog.value.fields) values[f.key] = f.value
  actionSubmitting.value = true; actionError.value = ''
  try { await actionDialog.value.submit(values); actionDialog.value = null }
  catch (e) { fail(e); actionError.value = (e as any)?.message || '操作失败' }
  finally { actionSubmitting.value = false }
}

async function voidBattle() {
  openActionDialog('作废比赛', [{ key:'reason', label:'作废原因', type:'textarea', value:'' }], async (v) => {
    if (!String(v.reason || '').trim()) throw new Error('请填写作废原因')
    await apiPost(`/v1/battles/${selected.value.battle.id}/void`, { reason:v.reason.trim(), confirm:true }, idem('void'))
    ok('已作废'); await reloadBattle()
  }, `确认作废「${selected.value.battle.name}」？作废后不能继续现场操作。`)
}

async function openCreate() {
  if (createOptionsLoading.value) return
  createOptionsLoading.value = true
  try {
    await loadCreateOptions()
    createKey.value = newUuid()
    form.value.templateId = templates.value[0]?.id || 0; form.value.roomIds = []
    if (!form.value.openTime) form.value.openTime = defaultOpenTime()
    step.value = 1; createOpen.value = true
  } catch (e) { fail(e) } finally { createOptionsLoading.value = false }
}
function toApiDateTime(value: string) {
  if (!value) return value
  return value.replace('T', ' ') + (value.length === 16 ? ':00' : '')
}
function nextStep() {
  error.value = ''
  if (step.value === 1 && !form.value.templateId) { error.value = '请选择模板'; return }
  if (step.value === 2 && (isMulti.value ? form.value.roomIds.length < 2 : form.value.roomIds.length !== 1)) {
    error.value = isMulti.value ? '多桌比赛至少选择两张牌桌' : '单桌比赛只能选择一张牌桌'; return
  }
  if (step.value === 3 && !form.value.name.trim()) { error.value = '请输入比赛名称'; return }
  if (step.value === 3 && !form.value.openTime) { error.value = '请选择开放报名时间'; return }
  step.value = Math.min(4, step.value + 1)
}
async function submitCreate() {
  if (creating.value) return
  creating.value = true
  try {
    const res = await apiPost<any>('/v1/battles', { templateId: form.value.templateId, roomIds: form.value.roomIds, name: form.value.name, openTime: toApiDateTime(form.value.openTime) }, createKey.value)
    createOpen.value = false; ok('比赛已创建'); selected.value = res; await loadMatches()
  } catch (e) { fail(e) } finally { creating.value = false }
}

async function payOrder(o: any) {
  openActionDialog('历史订单收款', [
    { key:'method', label:'收款方式', type:'select', value:'CASH', options:['CASH','POS_CARD','POS_QR','TRANSFER','BALANCE','TICKET','DEBT','COMP'].map(x=>({value:x,label:x})) },
    { key:'ticketItemId', label:'券道具 ID（TICKET 时填写）', type:'number', value:1001 },
    { key:'ticketQty', label:'券数量（TICKET 时填写）', type:'number', value:1 }
  ], async (v) => {
    const body: any = { method:String(v.method).toUpperCase() }
    if (body.method === 'TICKET') { body.ticketItemId = Number(v.ticketItemId); body.ticketQty = Number(v.ticketQty) || 1 }
    await apiPost(`/v1/orders/${o.id}/pay`, body, idem('pay')); ok('收款成功'); await loadOrders()
  }, `订单 #${o.id} · ${o.playerName}。新套餐/饮品订单不得使用此入口。`)
}
async function deliverOrder(o: any) {
  if (!permitted('order:deliver')) { error.value = '当前账号没有订单交付权限'; return }
  if (o.deliveryType === 'DRINK_CARD' && !window.confirm(`确认订单 #${o.id} 的饮品已送达？酒卡下单时已扣除，这里只完成交付。`)) return
  try { await apiPost(`/v1/orders/${o.id}/deliver`); ok('已送达'); await Promise.all([loadOrders(), loadDealerContext()]) } catch (e) { fail(e) }
}
async function refundOrder(o: any) {
  openActionDialog('历史订单退款', [
    { key:'amount', label:'退款金额（元）', type:'number', value:Number(((o.paidCent - o.refundedCent) / 100).toFixed(2)) },
    { key:'reason', label:'退款原因', type:'textarea', value:'现场退款' }
  ], async (v) => {
    const amount = Number(v.amount); if (!Number.isFinite(amount) || amount <= 0) throw new Error('请输入正确退款金额')
    await apiPost(`/v1/orders/${o.id}/refund`, { amountCent:Math.round(amount*100), reason:String(v.reason||'').trim() || '现场退款', method:'CASH' }, idem('refund'))
    ok('退款已登记'); await loadOrders()
  }, `仅历史非套餐/非饮品订单可走现金退款；订单 #${o.id}`)
}

async function openPlayer(p: any) {
  try { assets.value = await apiGet<any>(`/v1/players/${p.sid}/assets`); chosenPackage.value=0; posReceived.value=false; packageKey.value=''; if (permitted('order:create') && permitted('payment:create')) await loadPackages(); error.value = '' } catch (e) { fail(e) }
}
async function loadPackages() { packages.value = await apiGet<any[]>('/v1/orders/packages') }
async function confirmPackage() {
  if (confirmingPackage.value || !assets.value || !chosenPackage.value || !posReceived.value) { error.value='请核对顾客、套餐及 POS 已收款'; return }
  if (!packageKey.value) packageKey.value = idem('package')
  confirmingPackage.value = true
  try {
    const result = await apiPost<any>('/v1/orders/package-pos', {playerSid:assets.value.player.sid, packageId:chosenPackage.value, posMethod:posMethod.value, posReceived:true}, packageKey.value)
    ok(`套餐已入账，订单 #${result.order.id}`); assets.value = await apiGet<any>(`/v1/players/${assets.value.player.sid}/assets`)
    if (visibleTabs.value.orders) await loadOrders()
    chosenPackage.value=0; posReceived.value=false; packageKey.value=''
  } catch(e) { fail(e) } finally { confirmingPackage.value=false }
}
async function createPlayer() {
  openActionDialog('新增玩家', [
    { key:'name', label:'玩家名称', type:'text', value:'' },
    { key:'phone', label:'手机号（可选）', type:'text', value:'' }
  ], async (v) => {
    if (!String(v.name || '').trim()) throw new Error('请输入玩家名称')
    await apiPost('/v1/players', { name:v.name.trim(), phone:v.phone || '' }); ok('玩家已创建'); await loadPlayers()
  })
}
async function adjustWallet() {
  openActionDialog('玩家余额调整', [
    { key:'direction', label:'方向', type:'select', value:'CREDIT', options:[{value:'CREDIT',label:'增加'},{value:'DEBIT',label:'扣减'}] },
    { key:'amount', label:'金额（元）', type:'number', value:10 },
    { key:'reason', label:'原因', type:'textarea', value:'现场调整' }
  ], async (v) => {
    const amount = Number(v.amount); if (!Number.isFinite(amount) || amount <= 0) throw new Error('请输入正确金额')
    const body: any = { direction:v.direction, amountCent:Math.round(amount*100), reason:String(v.reason||'').trim() || '现场调整' }
    if (v.direction === 'CREDIT') { body.principalCent = Math.round(amount*100); body.bonusCent = 0 }
    assets.value = await apiPost(`/v1/players/${assets.value.player.sid}/wallet-adjustments`, body, idem('wallet')); ok('余额已调整'); await loadPlayers()
  })
}
async function adjustItem() {
  const sid = assets.value?.player?.sid
  if (!sid) return
  try {
    const catalog = await apiGet<{items: {id:number; itemType:string; isCore:number}[]}>('/v1/catalog/public')
    if (assets.value?.player?.sid !== sid) return
    const options: {value:number; label:string}[] = []
    for (const [type, label] of [['GAME_CARD', '游戏卡'], ['DRINK_CARD', '酒卡']]) {
      const cards = catalog.items.filter(i => i.itemType === type && (type !== 'DRINK_CARD' || i.isCore === 1))
      if (cards.length > 1) throw new Error('本店有多个启用的' + label + '，请先核对卡种配置')
      if (cards.length) options.push({ value:cards[0].id, label })
    }
    if (!options.length) throw new Error('本店暂无可调整的游戏卡或酒卡')
    openActionDialog('玩家券卡调整', [
      { key:'itemId', label:'卡种', type:'select', value:options[0].value, options },
      { key:'quantity', label:'数量（游戏卡按张，酒卡 1000 Units 为 1 张）', type:'number', value:1 },
      { key:'direction', label:'方向', type:'select', value:'CREDIT', options:[{value:'CREDIT',label:'增加'},{value:'DEBIT',label:'扣减'}] },
      { key:'reason', label:'原因', type:'textarea', value:'现场调整' }
    ], async (v) => {
      const itemId = Number(v.itemId), quantity = Number(v.quantity); if (!options.some(o => o.value === itemId) || !Number.isSafeInteger(quantity) || quantity <= 0) throw new Error('请输入正确的道具和数量')
      assets.value = await apiPost(`/v1/players/${sid}/item-adjustments`, { itemId, quantity, direction:v.direction, reason:String(v.reason||'').trim() || '现场调整', expireDays:30 }, idem('item')); ok('券卡已调整')
    })
  } catch (e) { fail(e) }
}
async function clearDebt(d: any) {
  openActionDialog('清欠', [{ key:'amount', label:'清欠金额（元）', type:'number', value:Number(((d.amountCent-d.paidCent)/100).toFixed(2)) }], async (v) => {
    const amount = Number(v.amount); if (!Number.isFinite(amount) || amount <= 0) throw new Error('请输入正确金额')
    await apiPost(`/v1/players/${assets.value.player.sid}/debts/${d.id}/clear`, { amountCent:Math.round(amount*100), remark:'现场清欠' }); ok('已清欠'); assets.value = await apiGet<any>(`/v1/players/${assets.value.player.sid}/assets`)
  })
}

function money(c: number | null | undefined) { return '¥' + ((c || 0) / 100).toFixed(2) }

let reconnecting = false
function handleOffline() {
  online.value = false
  error.value = '当前网络已断开：数据可能过期，写操作不会离线排队；恢复后请核对提交结果。'
}
async function handleOnline() {
  online.value = true
  if (!token.value || reconnecting) return
  reconnecting = true
  notice.value = '网络已恢复，正在重新获取服务端状态…'
  try {
    if (!await boot()) { notice.value = ''; return }
    if (selected.value) await reloadBattle()
    if (assets.value) assets.value = await apiGet<any>(`/v1/players/${assets.value.player.sid}/assets`)
    ok('网络已恢复，已刷新服务端权威状态；可用原操作安全重试')
  } catch (e) { notice.value = ''; fail(e) } finally { reconnecting = false }
}
let liveRefreshPending = false
async function pollLiveData() {
  if (liveRefreshPending || !token.value || !online.value || document.hidden
    || loading.value || switching.value || reconnecting) return
  liveRefreshPending = true
  try {
    const jobs: Promise<void>[] = []
    if (visibleTabs.value.orders) {
      jobs.push(loadDealerContext())
      if (tab.value === 'orders') jobs.push(loadOrders())
    }
    if (tab.value === 'matches' && visibleTabs.value.matches && !storeModal.value && !createOpen.value) {
      if (!selected.value) jobs.push(loadMatches())
      else if (playerAction.value && tieredRebuy.value) jobs.push(refreshRebuyOffer())
      else if (!playerAction.value && !actionDialog.value && !settleOpen.value
        && !settlePrompt.value && !seatTarget.value && !joinOpen.value) jobs.push(reloadBattle())
    }
    await Promise.allSettled(jobs)
  } finally { liveRefreshPending = false }
}
onMounted(async () => {
  window.addEventListener('offline', handleOffline)
  window.addEventListener('online', handleOnline)
  if (token.value) await boot()
  else await loadBranding(account.value.tenantCode)
  liveRefreshTimer = setInterval(pollLiveData, 5000)
  seatClockTimer = setInterval(() => { seatClock.value = Date.now() }, 100)
})
onBeforeUnmount(() => {
  if (brandingTimer) clearTimeout(brandingTimer)
  if (seatClockTimer) clearInterval(seatClockTimer)
  window.removeEventListener('offline', handleOffline)
  window.removeEventListener('online', handleOnline)
  if (liveRefreshTimer) { clearInterval(liveRefreshTimer); liveRefreshTimer = undefined }
})
</script>

<template>
  <div v-if="!token" class="login">
    <div class="login-brand"><div class="brand-mark">{{ brandName.slice(0, 1) }}</div><div><b>{{ brandName }}</b><small>DEALER CONSOLE</small></div></div>
    <div class="st-kicker">{{ brandName }} · DEALER</div><h1>{{ brandName }} 管理端</h1><p>{{ brandName }} · 荷官现场工作台</p>
    <input v-model="account.tenantCode" autocomplete="organization" placeholder="租户码" />
    <input v-model="account.username" autocomplete="username" placeholder="请输入账号" @keyup.enter="doLogin" />
    <input v-model="account.password" autocomplete="current-password" type="password" placeholder="请输入密码" @keyup.enter="doLogin" />
    <p v-if="!online" class="offline-banner" role="status">网络已断开：登录与业务写操作已暂停，恢复后可重试。</p>
    <label class="remember"><input v-model="rememberUsername" type="checkbox" />记住用户名（不保存密码）</label>
    <p v-if="error" class="error">{{ error }}</p><button class="primary" :disabled="loading" @click="doLogin">{{ loading ? '登录中…' : '登录' }}</button>
  </div>

  <div v-else class="h5" @touchstart.passive="onBattleTouchStart" @touchmove="onBattleTouchMove" @touchend.passive="onBattleTouchEnd" @touchcancel.passive="cancelBattleTouch">
    <div class="wm">{{ storeName }} · {{ profile?.user?.displayName || '荷官' }} · {{ profile?.user?.username || '' }}</div>
    <header class="h5-head">
      <div><h1>{{ tab==='matches' ? (selected?.battle?.name || storeName) : tabTitle }}</h1><p v-if="tab==='matches' && !selected">管理未开始、开放落座和进行中的比赛</p><p v-else>{{ storeName }}</p></div>
      <button class="head-btn" @click="doLogout">退出</button>
    </header>
    <p v-if="!online" class="offline-banner" role="status">网络已断开：当前数据可能过期；写操作已暂停且不会离线排队，恢复后自动刷新。</p>
    <p v-if="error" class="error session-error" role="alert">{{ error }}</p>
    <p v-if="notice" class="ok session-error" role="status">{{ notice }}</p>

    <template v-if="tab === 'matches'">
      <template v-if="!selected">
        <div class="hero-actions"><button class="h5-btn gold" :disabled="createOptionsLoading" @click="openCreate">{{ createOptionsLoading ? '读取模板中…' : '＋ 创建比赛' }}</button><button class="h5-btn ghost" :disabled="refreshingMatches || loading" @click="refreshMatches">{{ refreshingMatches ? '刷新中…' : '刷新' }}</button></div>
        <div class="seg three"><button :class="{on: statusFilter===0}" @click="statusFilter=0; loadMatches().catch(fail)">未开始</button><button :class="{on: statusFilter===1}" @click="statusFilter=1; loadMatches().catch(fail)">开放落座</button><button :class="{on: statusFilter===2}" @click="statusFilter=2; loadMatches().catch(fail)">进行中</button></div>
        <div class="list">
          <div class="match" v-for="m in matches" :key="m.id">
            <div class="match-top"><b>{{ m.name }}</b><span class="pill" :class="'s'+m.status">{{ statusText(m.status) }}</span></div>
            <div class="meta"><span>开放报名</span><b>{{ fmt(m.openTime) || '—' }}</b></div>
            <div class="meta"><span>人数</span><b>{{ m.playerCount }} 人</b></div>
            <div class="card-actions"><button class="h5-btn gold sm" @click="openBattle(m)">{{ m.status === 2 ? '进入现场' : '查看详情' }}</button></div>
          </div>
          <div v-if="!matches.length" class="empty">暂无比赛</div>
        </div>
      </template>

      <template v-else>
        <button class="back" @click="returnToMatches">‹ 返回比赛列表</button>
        <div class="battle-head"><div><h2>{{ selected.battle.name }}</h2><p>{{ selected.battle.templateName }} · {{ selected.battle.roomName }}</p><div class="chips"><span class="pill" :class="'s'+selected.battle.status">{{ statusText(selected.battle.status) }}</span><span class="tag-gold">现场赛</span><span v-if="isMttBattle && isBattleController" class="tag-gold">本场总控</span></div></div></div>
        <div v-if="isMultiBattle" class="mtt-room-tabs" aria-label="本场牌桌">
          <button v-for="t in selected.tables" :key="t.id" :class="{on:selectedTableId===t.id}" @click="selectedTableId=t.id"><b>{{ t.tableName }}</b><small>{{ t.closedAt ? '已关闭' : `${selected.players.filter((p:any)=>p.tableId===t.id && [1,5].includes(p.status)).length} 人 · ${activeAssignment(t.id)?.dealerName || '暂未认领'}` }}</small></button>
        </div>
        <div v-if="selected.tables?.length" class="battle-pages" aria-label="比赛详情页面">
          <button :class="{on:!clockPage}" @click="clockPage=false">桌位</button>
          <button :class="{on:clockPage}" @click="showClockPage">盲注时钟</button>
        </div>
        <div v-if="isMttBattle && isBattleController" class="mtt-controller-actions">
          <button v-if="selected.battle.status===0" @click="openSeating">开放落座</button>
          <button v-if="selected.battle.status===1" @click="startBattle">开始比赛</button>
          <button v-if="selected.battle.status===2" @click="openSettlement">按全场掉落顺序结算</button>
          <button v-if="selected.battle.status===2" @click="showMovePlan">拼桌 / 迁座</button>
          <button v-if="clockPage && selected.battle.status===2 && clockState?.phase==='RUNNING'" @click="controlClock('PAUSE')">暂停时钟</button>
          <button v-if="clockPage && selected.battle.status===2 && clockState?.phase==='PAUSED'" @click="controlClock('RESUME')">继续时钟</button>
        </div>
        <div v-if="clockPage && selected.tables?.length" class="clock-page">
          <div class="clock-top"><span>{{ selected.battle.name }} · {{ isMultiBattle ? '公共时钟' : selected.tables[0]?.tableName }}</span><button @click="loadClock().catch(fail)">刷新</button></div>
          <div v-if="clockState" class="clock-card">
            <div class="clock-status"><span>{{ clockPhase(clockState.phase) }}</span><span>{{ clockStage(clockState.current) }} / {{ clockState.totalStages }} 阶段</span></div>
            <div class="clock-main"><small>{{ clockStage(clockState.current) }}</small><strong>{{ clockTime(clockSeconds) }}</strong><span>本级剩余时间</span></div>
            <div v-if="clockState.current?.kind === 'BLIND'" class="clock-blinds"><div><small>小盲</small><b>{{ clockState.current.smallBlind }}</b></div><div><small>大盲</small><b>{{ clockState.current.bigBlind }}</b></div><div><small>Ante</small><b>{{ clockState.current.ante }}</b></div></div>
            <p v-else-if="clockState.current?.kind === 'BREAK'" class="clock-break">休息阶段</p>
            <div class="clock-next"><span>下一阶段</span><b>{{ clockStage(clockState.next) }}<template v-if="clockState.next?.kind === 'BLIND'"> · {{ clockState.next.smallBlind }} / {{ clockState.next.bigBlind }} · Ante {{ clockState.next.ante }}</template></b></div>
          </div>
          <div v-else class="st-h5-card">正在读取盲注时钟…</div>
          <div v-if="canControlClock && clockState && !['UNCONFIGURED','VOID','NOT_STARTED'].includes(clockState.phase)" class="clock-controls">
            <template v-if="clockState.phase === 'FINISHED'"><button class="clock-primary" :disabled="clockSubmitting" @click="controlClock('PREVIOUS')">退回上一级</button></template>
            <template v-else>
            <button v-if="clockState.phase === 'RUNNING'" class="clock-primary" :disabled="clockSubmitting" @click="controlClock('PAUSE')">暂停时钟</button>
            <button v-else class="clock-primary" :disabled="clockSubmitting" @click="controlClock('RESUME')">继续时钟</button>
            <div><button :disabled="clockSubmitting" @click="controlClock('PREVIOUS')">上一级</button><button :disabled="clockSubmitting" @click="controlClock('NEXT')">下一级</button></div>
            <div><button :disabled="clockSubmitting" @click="controlClock('SUBTRACT_MINUTE')">− 1 分钟</button><button :disabled="clockSubmitting" @click="controlClock('ADD_MINUTE')">＋ 1 分钟</button></div>
            </template>
            <p>人工调整需填写原因，操作会记录在服务端。</p>
          </div>
          <p v-else-if="clockState?.phase === 'UNCONFIGURED'" class="muted">请先在后台配置本场比赛的盲注表。</p>
          <p v-else-if="clockState && !canControlClock && clockState.phase === 'RUNNING'" class="muted">{{ isMultiBattle ? '只有本场总控店长可以控制公共时钟。' : '只有本桌主荷官或店长可以控制时钟。' }}</p>
          <p class="clock-swipe-hint">向右滑动返回桌位</p>
        </div>
        <template v-else>
        <div class="timeline"><div><span>开放</span><b>{{ fmt(selected.battle.openTime) || '—' }}</b></div><div><span>实际开局</span><b>{{ fmt(selected.battle.startTime) || '—' }}</b></div><div><span>玩家</span><b>{{ selected.players.length }} 人</b></div></div>
        <div class="quick-actions"><button v-if="selected.battle.status===0 && canRunBattle" @click="openSeating">开放落座</button><button v-if="selected.battle.status===1 && canRunBattle" @click="startBattle">开始比赛</button><button v-if="(selected.battle.status===0||selected.battle.status===1) && canRunBattle" @click="joinOpen=true;loadPlayers().catch(fail)">代报名</button><button @click="reloadBattle">刷新现场</button><button v-if="selected.battle.status===2 && canRunBattle" class="gold" @click="openSettlement">结算</button><button v-if="selected.battle.status<3 && canRunBattle" class="danger" @click="voidBattle">作废比赛</button></div>
        <details v-if="isMultiBattle && selected.battle.status===2" ref="movePlanPanel" class="st-h5-card mtt-plan-panel">
          <summary>手动拼桌 <span v-if="pendingMovePlans.length" class="tag-gold">{{ pendingMovePlans.length }} 人待扫码</span></summary>
          <p class="muted">店长选择要腾空的桌，为该桌每位玩家指定目标桌；玩家扫描目标桌任意空座的原二维码后，才会迁座并释放原座。</p>
          <div v-if="pendingMovePlans.length" class="mtt-plan-list">
            <b>当前迁座计划</b>
            <div v-for="p in pendingMovePlans" :key="p.id">{{ p.name }} · {{ p.fromTableName }} {{ p.fromSeatNo }} 号座 → {{ p.toTableName }} <span>待玩家扫码</span><button v-if="isBattleController" class="h5-btn ghost sm" @click="cancelMovePlan(p)">取消安排</button></div>
          </div>
          <div v-for="t in selected.tables.filter((t:any)=>sourceMoveState(t).total && !t.closedAt)" :key="'close'+t.id" class="mtt-close-row">
            <span><b>{{ t.tableName }}</b><small>待扫码 {{ sourceMoveState(t).pending }} 人 · 原桌仍有 {{ sourceMoveState(t).remaining }} 人</small></span>
            <button v-if="isBattleController" class="h5-btn gold sm" :disabled="sourceMoveState(t).pending>0 || sourceMoveState(t).remaining>0" @click="finishMoveSource(t)">完成拼桌</button>
          </div>
          <p v-if="isBattleController && selected.tables.some((t:any)=>t.closedAt)" class="muted">来源桌已关闭。请到“盲注时钟”页自行点击继续时钟。</p>
          <template v-if="isBattleController && !pendingMovePlans.length">
            <label class="muted" for="mtt-source">腾空牌桌</label>
            <select id="mtt-source" class="st-select" :value="planSourceId" @change="choosePlanSource(Number(($event.target as HTMLSelectElement).value))">
              <option :value="0">选择来源桌</option>
              <option v-for="t in selected.tables" :key="t.id" :value="t.id" :disabled="!selected.players.some((p:any)=>p.status===1 && p.tableId===t.id)">{{ t.tableName }} · {{ selected.players.filter((p:any)=>p.status===1 && p.tableId===t.id).length }} 人</option>
            </select>
            <div v-for="p in planSourcePlayers" :key="p.playerId" class="mtt-plan-player">
              <span><b>{{ p.name }}</b><small>{{ p.seatNo }} 号座 · {{ p.sid }}</small></span>
              <select v-model.number="planTargets[p.playerId]" class="st-select">
                <option :value="0">目标桌</option><option v-for="t in selected.tables.filter((t:any)=>t.id!==planSourceId)" :key="t.id" :value="t.id">{{ t.tableName }}</option>
              </select>
            </div>
            <p v-if="planSourcePlayers.length" class="muted">目标桌容量：<span v-for="t in planCapacity.filter((t:any)=>t.id!==planSourceId)" :key="t.id" :class="{'error':t.occupied+t.incoming>t.seatCount}">{{ t.tableName }} {{ t.occupied }}＋{{ t.incoming }} / {{ t.seatCount }}　</span></p>
            <button class="h5-btn gold" :disabled="!planReady || planSubmitting" @click="submitMovePlan">{{ planSubmitting ? '提交中…' : '确认拼桌计划' }}</button>
          </template>
          <p v-else-if="!isBattleController && !pendingMovePlans.length" class="muted">由本场总控店长安排拼桌。</p>
        </details>
        <div class="st-h5-card assignment-panel">
          <div class="st-h5-row"><h3>牌桌负责人</h3><span class="muted">自行认领、店长交接</span></div>
          <p class="muted">每名荷官同一时间只负责一张进行中的牌桌。未认领的牌桌可自行认领；切换前请店长撤销或交接。</p>
          <div class="assignment-row" v-for="t in visibleBattleTables" :key="t.id">
            <div><b>{{ t.tableName }}</b><small>{{ activeAssignment(t.id) ? `主荷官：${activeAssignment(t.id).dealerName}` : '暂未认领' }}</small></div>
            <span v-if="activeAssignment(t.id)?.dealerId===currentUserId && isDealer" class="pill">我负责</span>
            <button v-else-if="isDealer && !activeAssignment(t.id) && selected.battle.status<3 && !t.closedAt" class="h5-btn gold sm" :disabled="assignmentSubmitting===t.id" @click="claimTable(t)">认领本桌</button>
            <span v-else-if="!isManager" class="muted">仅当前主荷官可写</span>
            <div v-if="isManager && !t.closedAt" class="assignment-manager">
              <select v-model.number="transferTargets[t.id]" class="st-select"><option :value="0">选择接任荷官</option><option v-for="d in staffDealers" :key="d.id" :value="d.id">{{ d.displayName || d.nickname }} · {{ d.username }}</option></select>
              <button class="h5-btn gold sm" :disabled="assignmentSubmitting===t.id || selected.battle.status>=3" @click="transferTable(t)">交接</button>
              <button v-if="activeAssignment(t.id)" class="h5-btn danger sm" :disabled="assignmentSubmitting===t.id" @click="revokeTable(t)">撤销</button>
            </div>
          </div>
          <details v-if="isManager" class="assignment-audit"><summary>查看认领历史与玩家操作记录</summary>
            <h4>认领 / 交接 / 撤销</h4><div v-for="a in assignmentBoard.assignments" :key="a.id"><small>{{ a.tableName }} · {{ a.dealerName }} · {{ a.source }} · {{ fmt(a.startedAt) }} → {{ a.endedAt ? fmt(a.endedAt) : '当前有效' }} · {{ a.endReason || '在岗' }}</small></div>
            <h4>玩家动作</h4><div v-for="o in assignmentBoard.operations" :key="'o'+o.id"><small>{{ o.actionType }} · {{ o.playerName || '比赛' }} · 操作人 {{ o.operatorName || o.operatorId }} · {{ fmt(o.createdAt) }}</small></div>
            <h4>成功与失败审计</h4><div v-for="a in assignmentBoard.audits" :key="'a'+a.id"><small>{{ a.result }} · {{ a.action }} · {{ a.operatorName || a.operatorId }} · {{ fmt(a.createdAt) }}</small></div>
          </details>
        </div>
        <div v-if="selected.battle.status===2" class="st-h5-card live-rules"><b>现场事件按本场快照执行</b><p class="muted">Rebuy：{{ liveRule('rebuy').qty }} 张游戏卡 / {{ tieredRebuy && !liveRule('rebuy').chips ? '当前未开放' : liveRule('rebuy').chips + ' 码' }} · 每人 {{ liveRule('rebuy').limit || '不限' }} 次 · {{ liveCutoffText('rebuy') }}</p><p class="muted">Add-on：{{ liveRule('addon').qty }} 张游戏卡 / {{ liveRule('addon').chips }} 码 · 每人 {{ liveRule('addon').limit || '不限' }} 次 · {{ liveCutoffText('addon') }}</p><p class="muted">筹码归零先询问；拒绝后才掉落。两类事件均不另收现金。</p></div>
        <h3 class="sub">桌位视图 <span class="muted" style="font-weight:400">· 每 8 秒自动刷新</span></h3>
        <div class="dealer-tables">
          <div class="dealer-table-card" v-for="t in visibleBattleTables" :key="t.id">
            <div class="dealer-table-head"><b>{{ t.tableName }}</b><span>{{ t.closedAt ? '已关闭' : `${t.seatCount} 人桌` }}</span></div>
            <div class="dealer-table-stage" :class="{ten:Number(t.seatCount)===10,six:Number(t.seatCount)===6}">
              <div class="dealer-oval"><span>ST</span></div>
              <div class="dealer-pos">DEALER</div>
              <button type="button" v-for="n in t.seatCount" :key="n" class="dealer-table-seat" :class="{busy:seatOf(t.id,n),pending:seatOf(t.id,n)?.status===5,playing:seatOf(t.id,n)?.status===1}" :style="dealerSeatStyle(t,n)" :disabled="!seatOf(t.id,n) && selected.battle.status!==1" :title="seatOf(t.id,n) ? `${seatOf(t.id,n).name} · ${playerStatus(seatOf(t.id,n).status)}` : `${t.tableName} ${n}号座`" @click="dealerSeatClick(t,n)">
                <span class="dealer-seat-no">{{ n }}</span>
                <span class="dealer-seat-avatar"><img v-if="seatOf(t.id,n)?.avatarUrl" :src="seatOf(t.id,n).avatarUrl" alt="" /><span v-else>{{ seatOf(t.id,n) ? String(seatOf(t.id,n).name || '?').slice(0,1) : '○' }}</span></span>
                <span v-if="seatOf(t.id,n)?.status===5" class="dealer-seat-pending-dot" title="待付游戏卡" aria-label="待付游戏卡"></span>
                <span v-else-if="seatOf(t.id,n)?.status===1" class="dealer-seat-playing-dot" title="游戏中" aria-label="游戏中"></span>
                <b>{{ seatOf(t.id,n)?.name || '空座' }}</b>
                <small v-if="seatOf(t.id,n)?.status===5">待付游戏卡 {{ pendingCountdown(seatOf(t.id,n)) }}</small>
                <small v-else-if="seatOf(t.id,n)?.status===1" class="dealer-seat-playing-text">正在游戏中</small>
                <small v-if="pendingPlanFor(seatOf(t.id,n))" class="dealer-seat-move-text">待迁至 {{ pendingPlanFor(seatOf(t.id,n)).toTableName }}</small>
                <small v-if="seatOf(t.id,n)?.status===1" class="dealer-seat-event-counts">Rebuy {{ seatOf(t.id,n).rebuyCount || 0 }} 次<br />Add-on {{ seatOf(t.id,n).addOnCount || 0 }} 次</small>
              </button>
            </div>
          </div>
        </div>
        <div v-if="selected.battle.status===1" class="st-h5-card"><p class="muted">点击空座可代落座；顾客也可扫描该座位码自行确认。开赛前请核对各桌人数。</p></div>
        <p class="clock-swipe-hint">向左滑动查看盲注时钟 →</p>
        </template>
      </template>
    </template>

    <template v-if="tab === 'orders'">
      <p v-if="isDealer" class="muted">仅显示本人当前负责牌桌的酒水订单；下单时已扣酒卡，送达后确认完成。</p>
      <div class="seg three"><button :class="{on:orderView==='active'}" @click="orderView='active'">进行中 ({{ orderCount('active') }})</button><button :class="{on:orderView==='done'}" @click="orderView='done'">已完成 ({{ orderCount('done') }})</button><button :class="{on:orderView==='closed'}" @click="orderView='closed'">已关闭 ({{ orderCount('closed') }})</button></div>
      <div class="list"><div class="order" v-for="o in filteredOrders" :key="o.id"><div class="order-top"><b>#{{ o.id }} · {{ o.playerName }}</b><span class="pill">{{ orderStatus(o.status) }}</span></div><div class="order-meta">{{ o.deliveryType==='DRINK_CARD' ? '饮品酒卡单' : o.deliveryType==='PACKAGE_POS' ? '套餐 POS 单' : '历史现金订单' }} · {{ o.itemCount }} 行商品 · SID {{ o.sid }}</div><div class="order-meta">{{ o.deliveryPosition || '位置未填写' }}<template v-if="o.remark"> · {{ o.remark }}</template></div><div v-if="o.deliveryType==='DRINK_CARD'" class="order-card-consume">下单时已扣 {{ drinkCard(o.drinkCardUnits) }} · 送达确认不再扣卡</div><div v-else class="order-meta">应收 {{ money(o.totalCent) }} · 已收 {{ money(o.paidCent) }} · 已退 {{ money(o.refundedCent) }}</div><div class="card-actions" v-if="o.deliveryType==='DRINK_CARD'"><button v-if="o.status===1 && permitted('order:deliver')" class="h5-btn gold sm" @click="deliverOrder(o)">确认送达</button><span v-else-if="o.status===1" class="muted">无交付权限</span><span v-else class="muted">已送达</span></div><div class="card-actions" v-else-if="o.deliveryType!=='PACKAGE_POS'"><button v-if="o.status===0||o.status===1" class="h5-btn gold sm" @click="payOrder(o)">历史单收款</button><button v-if="o.status===0||o.status===1" class="h5-btn ghost sm" @click="deliverOrder(o)">交付</button><button v-if="o.paidCent>o.refundedCent" class="h5-btn danger sm" @click="refundOrder(o)">历史单退款</button></div><p v-if="o.deliveryType==='DRINK_CARD' && o.status!==2" class="muted">取消、退款、返卡及有效期规则待商家确认，当前不可操作。</p></div><div v-if="!filteredOrders.length" class="empty">暂无该状态订单</div></div>
    </template>

    <template v-if="tab === 'players' || tab === 'packages'">
      <template v-if="!assets"><div class="search"><input v-model="keyword" placeholder="SID / 名称 / 手机号" @keyup.enter="loadPlayers().catch(fail)" /><button @click="loadPlayers().catch(fail)">搜索</button></div><div v-if="tab === 'players'" class="card-actions"><button class="h5-btn gold" @click="createPlayer">＋ 新增玩家</button></div><div class="list"><div class="player-row clickable" v-for="p in players" :key="p.sid" @click="openPlayer(p)"><div><b>{{ p.name }}</b><small>{{ p.sid }} · {{ p.phone || '—' }}</small></div><div class="money"><b>{{ money(p.principalCent) }}</b><small>本金 · 赠金 {{ money(p.bonusCent) }}</small></div></div></div></template>
      <template v-else><button class="back" @click="assets=null">‹ 返回玩家列表</button><div class="battle-head"><div><h2>{{ assets.player.name }}</h2><p>{{ assets.player.sid }}</p></div></div><div v-if="tab === 'players'"><div class="wallet"><div><small>本金</small><b>{{ money(assets.wallet.principalCent) }}</b></div><div><small>赠金</small><b>{{ money(assets.wallet.bonusCent) }}</b></div></div><div class="card-actions"><button class="h5-btn ghost sm" @click="adjustWallet">余额调整</button><button class="h5-btn ghost sm" @click="adjustItem">券卡调整</button></div></div><h3 class="sub">券卡批次</h3><div class="batch" v-for="b in assets.itemBatches" :key="b.id"><span>{{ b.itemName }}<small v-if="b.itemType==='DRINK_CARD'"> · {{ b.remaining }} Units</small></span><b>{{ b.itemType==='DRINK_CARD' ? (b.remaining/1000).toFixed(1) : b.remaining }} {{ b.unit }}</b></div><template v-if="tab === 'players'"><h3 class="sub">欠费</h3><div class="batch" v-for="d in assets.debts" :key="d.id"><span>{{ d.bizType }} · {{ d.remark || '欠费' }}</span><b>{{ money(d.amountCent-d.paidCent) }}</b><button v-if="d.status===0" class="mini" @click="clearDebt(d)">清欠</button></div></template></template>
      <div v-if="assets && permitted('order:create') && permitted('payment:create')" class="st-h5-card">
        <h3>确认 POS 套餐入账</h3>
        <p class="muted">请核对顾客 {{ assets.player.name }}（{{ assets.player.sid }}）在 POS 的实收套餐；确认后创建订单并发游戏卡、酒卡。</p>
        <select v-model.number="chosenPackage" class="st-select" @change="packageKey='';posReceived=false">
          <option :value="0">选择实际购买的套餐</option>
          <option v-for="p in packages" :key="p.id" :value="p.id">{{ p.name }} · {{ money(p.priceCent) }} · 游戏卡 {{ p.gameCardQty }} 张 / 酒卡 {{ p.drinkCardQty }} 张</option>
        </select>
        <select v-model="posMethod" class="st-select"><option value="POS_QR">POS 扫码</option><option value="POS_CARD">POS 刷卡</option></select>
        <label class="muted"><input v-model="posReceived" type="checkbox" /> 已在 POS 收到该顾客对应套餐款项</label>
        <button class="h5-btn gold" :disabled="confirmingPackage || !chosenPackage || !posReceived" @click="confirmPackage">{{ confirmingPackage ? '处理中…' : '确认订单及两类卡入账' }}</button>
        <p v-if="!packages.length" class="muted">商家尚未配置可用的游戏卡/酒卡套餐</p>
      </div>
    </template>

    <template v-if="tab === 'gifts'">
      <div v-if="isManager" class="st-h5-card"><h3>自选礼包核销</h3>
        <div class="search"><input type="tel" v-model="giftPhone" placeholder="玩家完整手机号" @input="clearGiftSearch" @keyup.enter="searchChoices"><button @click="searchChoices">查询</button></div>
        <p v-if="giftSearchDone && !choiceRows.length" class="muted">该手机号在本店没有待领的自选礼包</p>
        <div v-for="v in choiceRows" :key="v.code" class="st-h5-card"><b>{{ v.playerName }} · {{ v.choice.name || v.giftName }}</b>
          <p>{{ v.choice.battleName || v.giftName }} · 请选择 {{ v.choice.count }} 件</p>
          <label v-for="o in v.choice.options" :key="o" class="room-choice"><input type="checkbox" v-model="v.selected" :value="o" :disabled="!v.selected.includes(o) && v.selected.length>=v.choice.count"> {{ o }}</label>
          <button class="h5-btn gold" :disabled="claimBusy || v.selected.length!==v.choice.count" @click="claimChoice(v)">确认交付并核销</button></div>
      </div>
      <div class="st-h5-card"><h3>礼包核销</h3><p class="muted">输入礼包码后六位，支持粘贴完整 GIFT-XXXXXX；前导零请保留。先核对持有人、礼包和状态，再确认核销。</p><div class="search"><input v-model="redeemCode" inputmode="text" autocomplete="off" placeholder="输入礼包码后六位" @input="voucherPreview=null" @keyup.enter="lookupGift" /><button @click="lookupGift">查询</button></div><div v-if="voucherPreview" class="st-h5-card"><b>{{ voucherPreview.giftName }}</b><p>{{ voucherPreview.playerName }} · SID {{ voucherPreview.playerSid }}</p><p class="muted">{{ voucherPreview.status===1?'已核销':voucherPreview.expired||voucherPreview.status===2?'已过期/作废':!voucherPreview.stockAvailable?'实物库存不足':'待核销' }} · 有效期 {{ fmt(voucherPreview.expireAt) }}</p><template v-if="voucherPreview.choice"><p>自选礼包，请选择 {{ voucherPreview.choice.count }} 件不同礼品</p><label v-for="o in voucherPreview.choice.options" :key="o" class="room-choice"><input type="checkbox" v-model="voucherPreview.selected" :value="o" :disabled="!voucherPreview.selected.includes(o) && voucherPreview.selected.length>=voucherPreview.choice.count"> {{ o }}</label><button v-if="voucherPreview.redeemable && isManager" class="h5-btn gold" :disabled="claimBusy || voucherPreview.selected.length!==voucherPreview.choice.count" @click="claimChoice(voucherPreview,true)">{{ claimBusy?'核销中…':'确认交付并核销' }}</button><p v-else-if="voucherPreview.redeemable" class="muted">自选礼包仅本店店长可核销</p></template><button v-else-if="voucherPreview.redeemable && permitted('gift:redeem')" class="h5-btn gold" :disabled="redeeming" @click="redeemGift">{{ redeeming?'核销中…':'确认核销此礼包' }}</button></div><div v-if="redeemResult" class="ok">已核销 {{ redeemResult.giftName }} · {{ redeemResult.code }}</div></div>
      <template v-if="permitted('gift:view')"><h3 class="sub">门店礼包</h3><div class="batch" v-for="g in gifts" :key="g.id"><span>{{ g.name }}<small>{{ g.category }} · {{ g.description }}</small></span><b>{{ (g.contents||[]).length }} 项</b></div><div v-if="!gifts.length" class="empty">暂无礼包</div></template>

    </template>

    <template v-if="tab === 'overview'">
      <template v-if="permitted('dealer:operation')"><div class="seg three"><button v-for="p in (['today','yesterday','seven'] as const)" :key="p" :class="{on:overviewPeriod===p}" @click="overviewPeriod=p;loadOverview().catch(fail)">{{ {today:'今日',yesterday:'昨日',seven:'近7日'}[p] }}</button></div>
      <div class="st-h5-grid"><div class="st-h5-stat"><div class="k">套餐 POS 实收</div><div class="v">{{ money(overview.packageSalesCent) }}</div></div><div class="st-h5-stat"><div class="k">套餐订单</div><div class="v">{{ overview.packageOrders || 0 }}</div></div><div class="st-h5-stat"><div class="k">报名 / Rebuy / Add-on 游戏卡消耗</div><div class="v">{{ overview.gameCardsConsumed || 0 }} 张</div></div><div class="st-h5-stat"><div class="k">饮品酒卡消耗</div><div class="v">{{ drinkCard(overview.drinkCardUnitsConsumed) }}</div></div><div class="st-h5-stat"><div class="k">进行中比赛</div><div class="v">{{ overview.activeBattles || 0 }}</div></div><div class="st-h5-stat"><div class="k">我的工时</div><div class="v">{{ overview.workMinutes || 0 }} 分</div></div></div>
      <h3 class="sub">酒卡消费榜</h3><div class="seg"><button :class="{on:rankingPeriod==='week'}" @click="rankingPeriod='week';rankingPage=1;loadConsumptionRanking().catch(fail)">近7日</button><button :class="{on:rankingPeriod==='month'}" @click="rankingPeriod='month';rankingPage=1;loadConsumptionRanking().catch(fail)">本月</button></div><div class="player-row" v-for="(r,i) in consumptionRanking" :key="r.sid"><b>{{ (rankingPage-1)*20+i+1 }} · {{ r.name }}</b><span>{{ drinkCard(r.units) }}</span></div><div v-if="!consumptionRanking.length" class="empty">暂无消费记录</div><div class="card-actions"><button class="h5-btn ghost sm" :disabled="rankingPage===1" @click="rankingPage--;loadConsumptionRanking().catch(fail)">上一页</button><button class="h5-btn ghost sm" :disabled="consumptionRanking.length<20" @click="rankingPage++;loadConsumptionRanking().catch(fail)">下一页</button></div></template>
      <template v-if="permitted('dealer:worklog')"><h3 class="sub">我的工时</h3><div class="seg"><button :class="{on:workPeriod==='week'}" @click="workPeriod='week';loadOverview().catch(fail)">近7日</button><button :class="{on:workPeriod==='month'}" @click="workPeriod='month';loadOverview().catch(fail)">本月</button></div><div class="player-row" v-for="w in workLogs" :key="w.id"><div><b>{{ w.battleName }}</b><small>{{ fmt(w.createdAt) }} · {{ w.minutes }} 分钟</small></div><span class="pill">{{ w.status===1?'已确认':'待确认' }}</span></div><div v-if="!workLogs.length" class="empty">暂无工时</div></template>
    </template>

    <button v-if="isDealer && dealerContext.currentTable && (tab!=='matches' || selected?.battle?.id !== Number(dealerContext.currentTable.battleId))" class="return-table" @click="returnToCurrentTable">返回我负责的{{ dealerContext.currentTable.tableName }}<span v-if="dealerContext.pendingCount" class="return-count">{{ dealerContext.pendingCount }} 单待送达</span></button>

    <nav class="bottom" :style="{gridTemplateColumns:`repeat(${Object.values(visibleTabs).filter(Boolean).length + (canSwitchStore ? 1 : 0)},1fr)`}"><button v-if="visibleTabs.matches" :class="{on:tab==='matches'}" @click="goTab('matches')"><i>🏆</i>比赛</button><button v-if="visibleTabs.orders" :class="{on:tab==='orders'}" @click="goTab('orders')"><i class="order-nav-icon">🍸<em v-if="isDealer && dealerContext.pendingCount" class="order-dot"></em></i>酒水</button><button v-if="visibleTabs.players" :class="{on:tab==='players'}" @click="goTab('players')"><i>👥</i>玩家</button><button v-if="visibleTabs.packages" :class="{on:tab==='packages'}" @click="goTab('packages')"><i>🎫</i>套餐</button><button v-if="visibleTabs.gifts" :class="{on:tab==='gifts'}" @click="goTab('gifts')"><i>🎁</i>礼包</button><button v-if="visibleTabs.overview" :class="{on:tab==='overview'}" @click="goTab('overview')"><i>📊</i>概况</button><button v-if="canSwitchStore" @click="storeModal=true"><i>🏪</i>换店</button></nav>

    <div v-if="storeModal" class="modal-bg" @click.self="!switching && (storeModal=false)"><div class="modal"><div class="modal-head"><b>切换门店</b><button class="ghost" :disabled="switching" @click="storeModal=false">关闭</button></div><p class="muted">切换后重新签发会话并清空旧店数据。</p><button class="batch store-choice" :class="{current:s.id===profile?.user?.storeId}" v-for="s in (profile?.stores || []).filter((s:any)=>s.status!==0)" :key="s.id" :disabled="switching || s.id===profile?.user?.storeId" @click="changeStore(s.id)"><span>{{ s.name }}<small>ID {{ s.id }} · {{ s.address || '暂无地址' }}</small></span><b>{{ s.id===profile?.user?.storeId ? '当前门店' : (switching ? '切换中…' : '切换') }}</b></button><button class="primary" style="margin-top:12px" :disabled="switching" @click="doLogout">退出登录</button></div></div>

    <div v-if="seatTarget" class="modal-bg" @click.self="seatTarget=null"><div class="modal"><div class="modal-head"><b>代选座 · {{ seatTarget.tableName }} {{ seatTarget.seatNo }} 号</b><button class="ghost" @click="seatTarget=null">关闭</button></div><p class="muted">仅选择本场已报名且未落座的玩家。</p><select v-model="seatSid" class="st-select"><option value="">选择玩家</option><option v-for="p in selected?.players?.filter((x:any)=>x.status===0&&!x.tableId) || []" :key="p.sid" :value="p.sid">{{ p.name }} · {{ p.sid }}</option></select><button class="primary" :disabled="!seatSid||seating" @click="seatPlayer">{{ seating?'落座中…':'确认代落座' }}</button></div></div>
    <div v-if="joinOpen" class="modal-bg" @click.self="joinOpen=false"><div class="modal"><div class="modal-head"><b>代报名 · {{ selected?.battle?.name }}</b><button class="ghost" @click="joinOpen=false">关闭</button></div><p class="muted">按商家比赛模板扣所选玩家的游戏卡；请先核对本人和卡余额。</p><div class="search"><input v-model="keyword" placeholder="按 SID / 昵称搜索" @keyup.enter="loadPlayers().catch(fail)"><button @click="loadPlayers().catch(fail)">搜索</button></div><select v-model="joinSid" class="st-select"><option value="">选择玩家</option><option v-for="p in players" :key="p.sid" :value="p.sid">{{ p.name }} · {{ p.sid }}</option></select><button class="primary" :disabled="!joinSid||joiningPlayer" @click="joinPlayer">{{ joiningPlayer?'报名中…':'确认代报名' }}</button></div></div>

    <div v-if="playerAction" class="modal-bg" @click.self="!eventSubmitting && (playerAction=null)"><div class="modal">
      <div class="modal-head"><b>{{ playerAction.name }} · 玩家现场操作</b><button class="ghost" :disabled="eventSubmitting" @click="playerAction=null">关闭</button></div>
      <p class="confirm">SID {{ playerAction.sid }} · {{ playerTableName(playerAction) }} {{ playerAction.seatNo || '—' }} 号座 · {{ playerStatus(playerAction.status) }}</p>
      <p v-if="playerAction.status===5" class="muted">座位保留倒计时 {{ pendingCountdown(playerAction) }}；到期未报名会自动释放。</p>
      <p v-if="selected?.battle?.status===2 && playerAction.status===1" class="confirm">系统记录筹码 {{ playerAction.chips ?? 0 }} · 请核对现场发码</p>
      <div class="event-stats"><div><small>Rebuy 次数</small><b>{{ playerAction.rebuyCount || 0 }} 次</b></div><div><small>Add-on 次数</small><b>{{ playerAction.addOnCount || 0 }} 次</b></div></div>
      <p class="muted">可用游戏卡 {{ playerAction.gameCardBalance ?? 0 }} 张。操作由服务端复核原座、次数、截止和余额。</p>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <div v-if="packageSeatEligible(playerAction, selected?.battle?.status) && permitted('order:create') && permitted('payment:create')" class="player-package-section">
        <h3>套餐菜单</h3>
        <p class="muted">请先核对玩家向你报的套餐，并在 POS 实际收款后选择；确认入账会发游戏卡与酒卡。</p>
        <button v-for="pkg in playerPackages" :key="pkg.id" type="button" class="player-package-choice" @click="choosePlayerPackage(pkg)">
          <span><b>{{ pkg.name }}</b><small>游戏卡 {{ pkg.gameCardQty }} 张 · 酒卡 {{ pkg.drinkCardQty }} 张</small></span><strong>{{ money(pkg.priceCent) }}</strong>
        </button>
        <p v-if="!playerPackages.length" class="muted">本场暂无可用套餐，请检查门店套餐配置。</p>
      </div>
      <button v-if="playerAction.status===5 && canOperatePlayer(playerAction)" class="h5-btn danger" :disabled="eventSubmitting" @click="cancelPendingSeat">取消待付占座并释放座位</button>
      <template v-if="selected?.battle?.status===2 && playerAction.status===1 && canOperatePlayer(playerAction)">
        <div v-if="Number(playerAction.chips)===0" class="zero-prompt">玩家筹码已归零：先询问是否 Rebuy；只有明确拒绝后才掉落。</div>
        <button v-if="Number(playerAction.chips)>0" class="primary event-btn" :disabled="eventSubmitting" @click="markChipsZero">确认筹码归零并询问 Rebuy</button>
        <button v-if="Number(playerAction.chips)===0 && liveRule('rebuy').qty>0 && (!tieredRebuy || liveRule('rebuy').chips>0)" class="primary event-btn" :disabled="eventSubmitting" @click="runLiveEvent('rebuy')">同意 Rebuy · 扣 {{ liveRule('rebuy').qty }} 张 / 发 {{ liveRule('rebuy').chips }} 码</button>
        <p v-if="liveRule('rebuy').qty>0" class="muted">Rebuy {{ liveCutoffText('rebuy') }} · 每人 {{ liveRule('rebuy').limit || '不限' }} 次</p>
        <button v-if="liveRule('addon').qty>0" class="ghost event-btn" :disabled="eventSubmitting" @click="runLiveEvent('addon')">办理 Add-on · 扣 {{ liveRule('addon').qty }} 张 / 发 {{ liveRule('addon').chips }} 码</button>
        <p v-if="liveRule('addon').qty>0" class="muted">Add-on {{ liveCutoffText('addon') }} · 每人 {{ liveRule('addon').limit || '不限' }} 次 · 不改变人数</p>
        <div class="modal-actions"><button class="danger" :disabled="eventSubmitting" @click="dropPlayer">{{ Number(playerAction.chips)===0 ? '拒绝 Rebuy 并掉落' : '掉落并释放座位' }}</button><button :disabled="eventSubmitting" @click="withdrawPlayer">退赛</button></div>
      </template>
      <p v-else-if="playerAction.status!==5" class="muted">当前账号不能操作这位玩家。本桌主荷官：{{ activeAssignment(playerAction.tableId)?.dealerName || '尚未认领' }}。请用已认领的荷官账号登录；店长只能监控或交接。</p>
      <p v-else-if="!permitted('order:create') || !permitted('payment:create')" class="muted">当前账号没有套餐 POS 收款权限，请联系有权限的荷官。</p>
    </div></div>
    <div v-if="playerPackageConfirm" class="modal-bg package-confirm-bg" @click.self="!playerPackageSubmitting && (playerPackageConfirm=null)"><div class="modal">
      <div class="modal-head"><b>确认 POS 已收款</b><button class="ghost" :disabled="playerPackageSubmitting" @click="playerPackageConfirm=null">关闭</button></div>
      <p class="confirm">是否确认 POS 已收到 {{ playerPackageConfirm.tableName }} {{ playerPackageConfirm.seatNo }} 号座玩家 {{ playerPackageConfirm.playerName }}（{{ playerPackageConfirm.sid }}）的 {{ money(playerPackageConfirm.priceCent) }}？</p>
      <p class="muted">套餐「{{ playerPackageConfirm.name }}」：游戏卡 {{ playerPackageConfirm.gameCardQty }} 张、酒卡 {{ playerPackageConfirm.drinkCardQty }} 张。确认后会创建已收款订单，并将两种卡发到该玩家资产。</p>
      <label class="label" for="player-package-pos-method">POS 收款方式</label>
      <select id="player-package-pos-method" v-model="playerPackageMethod" :disabled="playerPackageSubmitting"><option value="POS_QR">POS 扫码</option><option value="POS_CARD">POS 刷卡</option></select>
      <div class="modal-actions"><button :disabled="playerPackageSubmitting" @click="playerPackageConfirm=null">取消</button><button class="primary" :disabled="playerPackageSubmitting" @click="confirmPlayerPackage">{{ playerPackageSubmitting ? '入账中…' : '确认已收款并发卡' }}</button></div>
    </div></div>
    <div v-if="settlePrompt" class="modal-bg"><div class="modal">
      <div class="modal-head"><b>{{ isMttBattle ? '全场仅剩一名玩家' : '本桌仅剩一名玩家' }}</b></div>
      <p class="muted">其他玩家已掉落，是否现在结算？排名将按{{ isMttBattle ? '全场' : '本桌' }}掉落顺序自动计算。</p>
      <div class="modal-actions"><button @click="settlePrompt=false">稍后结算</button><button class="primary" @click="openSettlement">现在结算</button></div>
    </div></div>
    <div v-if="settleOpen" class="modal-bg" @click.self="!settleSubmitting && (settleOpen=false)"><div class="modal">
      <div class="modal-head"><b>{{ isMttBattle ? 'MTT 全场自动排名预览' : singleTableSettlement ? '单桌自动排名预览' : '按最新玩家名单结算' }}</b><button class="ghost" :disabled="settleSubmitting" @click="settleOpen=false">关闭</button></div>
      <p class="muted">{{ automaticSettlement ? '名次由服务端按掉落记录计算；积分和奖品来自本场模板。确认时服务端会重新核对。' : '填写需要记录的名次和得分；留空名次的玩家不参与本次排名，名次不可重复。' }}</p>
      <div class="settle-row" v-for="r in settleRows" :key="r.sid"><b>{{ r.name }}</b><template v-if="automaticSettlement"><span>第 {{ r.rank }} 名</span><span>{{ r.score }} 积分</span></template><template v-else><input v-model.number="r.rank" type="number" min="1" step="1" placeholder="名次" /><input v-model.number="r.score" type="number" min="0" step="1" placeholder="得分" /></template></div>
      <button class="primary" :disabled="settleSubmitting" @click="submitSettlement">{{ settleSubmitting ? '结算中…' : '确认结算，结算后只读' }}</button>
    </div></div>

    <div v-if="actionDialog" class="modal-bg" @click.self="closeActionDialog"><div class="modal">
      <div class="modal-head"><b>{{ actionDialog.title }}</b><button class="ghost" :disabled="actionSubmitting" @click="closeActionDialog">关闭</button></div>
      <p v-if="actionDialog.description" class="muted">{{ actionDialog.description }}</p>
      <div v-for="f in actionDialog.fields" :key="f.key" class="action-field">
        <label>{{ f.label }}</label>
        <select v-if="f.type==='select'" v-model="f.value" :disabled="actionSubmitting"><option v-for="o in f.options" :key="o.value" :value="o.value">{{ o.label }}</option></select>
        <textarea v-else-if="f.type==='textarea'" v-model="f.value" :disabled="actionSubmitting"></textarea>
        <input v-else v-model="f.value" :type="f.type==='number'?'number':'text'" :disabled="actionSubmitting" />
      </div>
      <p v-if="actionError" class="error">{{ actionError }}</p>
      <div class="modal-actions"><button :disabled="actionSubmitting" @click="closeActionDialog">取消</button><button class="primary" :disabled="actionSubmitting" @click="submitActionDialog">{{ actionSubmitting?'处理中…':'确认' }}</button></div>
    </div></div>

    <div v-if="createOpen" class="modal-bg" @click.self="createOpen=false"><div class="modal">
      <div class="modal-head"><b>创建比赛</b><span>步骤 {{ step }}/4</span></div>
      <div class="steps"><i v-for="n in 4" :key="n" :class="{on:n<=step}"></i></div>
      <div v-if="step===1">
        <p class="label">选择后台比赛模板</p>
        <select v-model.number="form.templateId" @change="form.roomIds=[]"><option v-for="t in templates" :key="t.id" :value="t.id">{{ t.name }} · {{ t.tableMode==='MULTI' ? '多桌' : '单桌' }}</option></select>
        <p v-if="!templates.length" class="muted">后台暂无启用的比赛模板，请先在比赛配置中启用模板。</p>
        <p v-if="cardCosts(selectedTemplate?.config)" class="muted">游戏卡：报名 {{ cardCosts(selectedTemplate?.config).entryQty }} 张 · Rebuy {{ cardCosts(selectedTemplate?.config).rebuyQty }} 张 · Add-on {{ cardCosts(selectedTemplate?.config).addOnQty }} 张</p>
        <p v-if="selectedTemplate?.config?.chipConfig" class="muted">筹码：报名 {{ selectedTemplate.config.chipConfig.initial }} · Rebuy {{ rebuySummary(selectedTemplate.config) }} · Add-on {{ selectedTemplate.config.chipConfig.addOnChips ?? '待配置' }}</p>
        <p v-else-if="selectedTemplate?.config?.startingChips" class="muted">旧版模板：入场券 {{ selectedTemplate.config.ticketQty || 1 }} 张 · 初始筹码 {{ selectedTemplate.config.startingChips }}；未配置游戏卡扫码报名。</p>
      </div>
      <div v-if="step===2">
        <p class="label">选用牌桌（{{ isMulti ? '至少两桌' : '单桌' }}）</p>
        <div v-for="r in rooms" :key="r.id" class="room-choice"><label><input type="checkbox" :checked="form.roomIds.includes(r.id)" :disabled="!isMulti && !form.roomIds.includes(r.id) && form.roomIds.length>0" @change="toggleRoom(r.id)" />{{ r.name }} · {{ r.seatCount }} 座</label></div>
        <p v-if="!rooms.length" class="muted">暂无可用牌桌</p>
      </div>
      <div v-if="step===3"><p class="label">比赛名称</p><input v-model="form.name" placeholder="例如：听雨赛" /><p class="label">开放报名时间</p><DateTimePicker v-model="form.openTime" mode="datetime" placeholder="选择开放报名时间" /><p class="muted" style="margin-top:4px">点击时间框选择日期和时间，无需手动输入格式</p></div>
      <div v-if="step===4" class="confirm"><p>类型：{{ selectedTemplate?.name }}</p><p>牌桌：{{ rooms.filter(r=>form.roomIds.includes(r.id)).map(r=>r.name).join(' / ') }}</p><p>名称：{{ form.name }}</p><p>开放：{{ form.openTime.replace('T',' ') }}</p></div>
      <p v-if="error" class="error">{{ error }}</p>
      <div class="modal-actions"><button v-if="step>1" :disabled="creating" @click="step--">上一步</button><button v-if="step<4" class="primary" @click="nextStep">下一步</button><button v-else class="primary" :disabled="creating" @click="submitCreate">{{ creating ? '创建中…' : '提交' }}</button></div>
    </div></div>
  </div>
</template>

<style scoped>
.login{min-height:100vh;padding:70px 24px;background:radial-gradient(70% 50% at 50% 0%,#221b10,#0b0b0c 70%);position:relative;z-index:1}
.login-brand{display:flex;align-items:center;gap:10px;margin-bottom:24px}.brand-mark{width:34px;height:34px;border-radius:50%;border:1px solid #c9aa6e;display:grid;place-items:center;color:#c9aa6e;font-family:Georgia,serif;font-size:19px;background:radial-gradient(circle at 35% 30%,rgba(201,170,110,.35),transparent 65%)}.login-brand b{display:block;font-size:12px;letter-spacing:.14em}.login-brand small{display:block;font-family:var(--st-mono);font-size:8px;letter-spacing:.18em;color:var(--st-muted-2)}
h1{font-size:32px;margin:8px 0 4px}.login p{color:var(--st-muted);font-size:12px}.login input{display:block;width:100%;margin:10px 0;padding:12px;background:#141416;color:var(--st-text);border:1px solid #343438;border-radius:8px;outline:none}.login .primary{width:100%;margin-top:8px;padding:13px;border:0;border-radius:8px;background:#c9aa6e;color:#1b150b;font-weight:800}.login small{display:block;color:#6f6961;margin-top:12px;font-size:10px}.remember{display:flex;align-items:center;gap:8px;color:var(--st-muted);font-size:11px;margin:12px 0}.login .remember input{display:inline-block;width:16px;height:16px;margin:0;padding:0;accent-color:#c9aa6e}.error{color:#e0565f;font-size:11px}.session-error{padding:8px 10px;background:#2a1012;border:1px solid #5c2025;border-radius:7px}.store-choice{width:100%;color:var(--st-text);text-align:left;cursor:pointer}.store-choice.current{border-color:#c9aa6e}.store-choice:disabled{cursor:default;opacity:.75}
.h5{max-width:430px;margin:0 auto;min-height:100vh;padding:18px 16px 92px;position:relative;overflow:hidden}.wm{position:fixed;inset:0;z-index:0;pointer-events:none;display:flex;align-items:center;justify-content:center;font-size:18px;color:rgba(201,170,110,.035);transform:rotate(-28deg);white-space:nowrap}.h5>*:not(.wm):not(.bottom):not(.modal-bg):not(.return-table){position:relative;z-index:1}
.h5-head{display:flex;justify-content:space-between;align-items:flex-start;gap:10px;margin-bottom:14px}.h5-head h1{font-size:23px;margin:0;line-height:1.2}.h5-head p{font-size:11px;color:var(--st-muted);margin:4px 0 0;line-height:1.5}.head-btn{background:transparent;border:1px solid #3d3d3d;color:#cfc7bb;border-radius:6px;padding:7px 10px;font-size:11px}
.hero-actions{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin:12px 0}.h5-btn{display:flex;align-items:center;justify-content:center;min-height:44px;border-radius:9px;border:1px solid #c9aa6e;background:#c9aa6e;color:#1b150b;font-size:13px;font-weight:700;padding:0 10px}.h5-btn.gold{background:#c9aa6e;border-color:#c9aa6e;color:#1b150b}.h5-btn.ghost{background:transparent;border-color:#3d3d3d;color:#cfc7bb}.h5-btn.danger{background:transparent;border-color:#6d262c;color:#f08a8f}.h5-btn.sm{min-height:36px;font-size:11px}.h5-btn.primary{background:#c9aa6e;border-color:#c9aa6e;color:#1b150b}
.seg{display:grid;grid-template-columns:1fr 1fr;gap:6px;border:1px solid #3a332c;border-radius:999px;padding:4px;margin-bottom:12px}.seg.three{grid-template-columns:repeat(3,minmax(0,1fr))}.seg button{border:0;background:transparent;color:#9c9489;border-radius:999px;padding:9px 8px;font-size:12px}.seg button.on{background:#2a241b;color:#e8d3ad;border:1px solid #5a4a30}
.list{margin-top:8px}.match,.order,.player-row,.table-card,.wallet div,.batch{background:#1b1916;border:1px solid #ffffff14;border-radius:10px}.match{padding:14px;margin-bottom:10px}.match-top{display:flex;justify-content:space-between;align-items:center}.match-top b{font-size:14px}.meta{display:flex;gap:8px;align-items:center;font-size:10px;color:#9c9489;padding:5px 0;border-bottom:1px solid #ffffff0a}.meta b{color:#d8d0c4;font-weight:500}.card-actions{display:flex;gap:6px;margin-top:9px}.card-actions>*{flex:1}.pill{font-size:9px;color:#c9aa6e;border:1px solid #5a4a30;background:#181410;padding:3px 7px;border-radius:999px;white-space:nowrap}.pill.s2{color:#e0565f;border-color:#5c2025;background:#1b1113}.pill.s3{color:#7fc79a;border-color:#2f5a3e;background:#101a14}.pill.s4{color:#918980;border-color:#343438;background:#101012}
.empty{text-align:center;color:#6f6961;font-size:11px;padding:24px 0}.back{background:transparent;border:0;color:#9c9489;font-size:12px;padding:4px 0 10px}.battle-head{background:#1b1916;border:1px solid #ffffff14;border-radius:12px;padding:14px}.battle-head h2{font-size:17px;margin:0}.battle-head p{font-size:10px;color:#9c9489;margin:4px 0 6px}.chips{display:flex;gap:5px}.tag-gold{font-size:9px;border:1px solid #2f5a3e;color:#7fc79a;border-radius:999px;padding:3px 7px}
.timeline{display:grid;grid-template-columns:1fr 1fr 1fr;gap:8px;margin:10px 0}.timeline div{background:#1b1916;border:1px solid #ffffff14;border-radius:8px;padding:9px}.timeline span{display:block;font-size:9px;color:#9c9489}.timeline b{display:block;font-size:10px;margin-top:2px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.quick-actions{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin:12px 0}.quick-actions button{background:#1b1916;border:1px solid #3d3d3d;color:#cfc7bb;border-radius:8px;min-height:46px;padding:8px 10px;font-size:11px}.quick-actions .gold{background:#c9aa6e;color:#1b150b;border-color:#c9aa6e;font-weight:700}.quick-actions .danger{color:#e0565f;border-color:#5c2025}
.sub{font-size:13px;margin:14px 0 7px;color:#cfc7bb}.tables{display:grid;gap:8px}.table-card{padding:12px}.table-title{font-size:11px;color:#c9aa6e;text-align:center;margin-bottom:6px}.table-oval{background:radial-gradient(ellipse at center,#2f7f63 0%,#1f5a47 70%,#173f33 100%);border:2px solid #48a180;border-radius:50%/42%;padding:16px;display:grid;grid-template-columns:repeat(3,1fr);gap:5px;min-height:170px;align-content:center}.seat{background:rgba(0,0,0,.35);border:1px solid #ffffff20;border-radius:5px;padding:3px;text-align:center;font-size:7px;color:#cfc7bb;min-height:30px}.seat.busy{background:#c9aa6e;color:#1b150b;font-weight:700}.seat small{display:block;font-size:7px;opacity:.6}.dealer-seat{text-align:center;font-size:9px;color:#9c9489;margin-top:5px}
.player-row{display:flex;justify-content:space-between;align-items:center;padding:12px;margin-bottom:8px}.player-row b{font-size:12px}.player-row small{display:block;color:#9c9489;font-size:9px;margin-top:3px}.player-row.clickable{cursor:pointer}.money{text-align:right}.money b{display:block;font-size:12px}.money small{font-size:9px;color:#9c9489}
.order{padding:11px;margin-bottom:7px}.order-top{display:flex;justify-content:space-between;font-size:12px}.order-meta{font-size:9px;color:#9c9489;margin-top:5px}.order-card-consume{font-size:11px;color:#d5ad74;margin-top:7px}.search{display:flex;gap:6px;margin:8px 0}.search input{flex:1;background:#171514;border:1px solid #3a352e;color:#f5f2eb;border-radius:7px;padding:10px;font-size:12px}.search button{background:#c9aa6e;color:#1b150b;border:0;border-radius:7px;padding:0 12px;font-weight:700}.wallet{display:grid;grid-template-columns:1fr 1fr;gap:7px;margin:8px 0}.wallet div{padding:9px}.wallet small{display:block;color:#9c9489;font-size:9px}.wallet b{display:block;font-size:16px;margin-top:3px}.batch{display:flex;align-items:center;gap:6px;padding:9px;margin-bottom:5px;font-size:11px}.batch b{margin-left:auto;color:#d5ad74}.batch small{display:block;color:#6f6961;font-size:9px}.mini{background:#b52a32;border:0;color:#fff;border-radius:4px;padding:4px 6px;font-size:9px}.ok{color:#7fc79a;font-size:11px}.muted{color:#9c9489;font-size:10px;line-height:1.5}
.h5>.bottom{position:fixed;left:50%;bottom:0;transform:translateX(-50%);width:100%;max-width:430px}.bottom{position:fixed;left:50%;bottom:0;transform:translateX(-50%);width:100%;max-width:430px;display:grid;grid-template-columns:repeat(6,1fr);padding:7px 0 13px;background:#101012;border-top:1px solid #242428;z-index:10}.bottom button{border:0;background:transparent;color:#8a857c;display:flex;flex-direction:column;align-items:center;gap:2px;font-size:9px}.bottom button i{width:20px;height:20px;border:1px solid currentColor;border-radius:6px;display:grid;place-items:center;font-size:10px;font-style:normal}.bottom button.on{color:#c9aa6e}.bottom button.on i{border-color:#c9aa6e;background:rgba(201,170,110,.14)}.order-nav-icon{position:relative}.order-dot{position:absolute;right:-6px;top:-5px;width:9px;height:9px;border-radius:50%;background:#e44c56;border:2px solid #101012;box-sizing:content-box}.h5>.return-table{position:fixed;z-index:11;bottom:calc(70px + env(safe-area-inset-bottom,0px));left:50%;transform:translateX(-50%);width:min(390px,calc(100vw - 32px));padding:10px 14px;border:1px solid #c9aa6e;border-radius:999px;background:#241d15;color:#ead1a0;font-size:12px;font-weight:700;box-shadow:0 4px 20px #0009}.return-count{margin-left:8px;color:#f08a8f}
.modal-bg{position:fixed;inset:0;background:rgba(0,0,0,.75);backdrop-filter:blur(4px);display:flex;align-items:flex-end;justify-content:center;z-index:30}.modal{width:100%;max-width:430px;background:#141416;border-radius:16px 16px 0 0;padding:16px;border-top:1px solid #5a4a30;max-height:82vh;overflow:auto}.modal-head{display:flex;justify-content:space-between;align-items:center;padding-bottom:10px;border-bottom:1px solid #2b2b2f;margin-bottom:10px}.modal-head b{font-size:14px}.modal-head span{font-size:10px;color:#9c9489}.ghost{background:transparent;color:#9c9489;border:1px solid #343438;border-radius:6px;padding:5px 8px;font-size:10px}.steps{display:flex;gap:5px;margin:8px 0}.steps i{height:3px;flex:1;background:#2b2b2f;border-radius:2px}.steps i.on{background:#c9aa6e}.label{color:#9c9489;font-size:11px;margin:8px 0 5px}.modal select,.modal input,.modal textarea,.action-field textarea{width:100%;background:#0b0b0c;border:1px solid #343438;color:#f4ede1;border-radius:6px;padding:10px;margin-bottom:6px;font-size:12px}.room-choice label{display:flex;align-items:center;gap:9px;padding:8px 3px;font-size:12px}.modal .room-choice input{width:18px;height:18px;margin:0;padding:0;accent-color:#c9aa6e}.confirm p{font-size:12px;color:#cfc7bb;margin:5px 0}.modal-actions{display:flex;gap:8px;margin-top:12px}.modal-actions button{flex:1;border:1px solid #343438;border-radius:7px;padding:10px;background:#141416;color:#cfc7bb;font-size:12px}.modal-actions .primary{background:#c9aa6e;color:#1b150b;border:0;font-weight:800}.modal .primary{width:100%;padding:10px;border:0;border-radius:7px;background:#c9aa6e;color:#1b150b;font-weight:800}
.assignment-panel{margin:8px 0}.assignment-panel h3{margin:0;font-size:13px}.assignment-row{display:flex;align-items:center;gap:8px;flex-wrap:wrap;border-top:1px solid #2b2b2f;padding:9px 0}.assignment-row>div:first-child{flex:1;min-width:110px}.assignment-row b{display:block;font-size:12px}.assignment-row small{display:block;color:#9c9489;font-size:9px;margin-top:3px;line-height:1.5}.assignment-manager{display:flex;gap:5px;align-items:center;width:100%}.assignment-manager .st-select{flex:1;min-width:0}.assignment-audit{border-top:1px solid #343438;margin-top:5px;padding-top:8px}.assignment-audit summary{cursor:pointer;color:#d5ad74;font-size:11px}.assignment-audit h4{font-size:10px;color:#d5ad74;margin:10px 0 4px}.assignment-audit div{padding:2px 0}.live-rules{margin:8px 0}.live-rules>b{font-size:12px}.event-stats{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin:10px 0}.event-stats div{background:#0b0b0c;border:1px solid #343438;border-radius:7px;padding:10px}.event-stats small{display:block;color:#9c9489;font-size:10px}.event-stats b{display:block;color:#e8d3ad;font-size:18px;margin-top:4px}.event-btn{margin-top:8px;min-height:48px}.zero-prompt{background:#2a241b;border:1px solid #5a4a30;color:#e8d3ad;border-radius:7px;padding:10px;font-size:11px;line-height:1.6;margin:10px 0}.modal-actions .danger{color:#f08a8f;border-color:#6d262c}.settle-row{display:grid;grid-template-columns:1fr 80px 90px;gap:7px;align-items:center;margin-bottom:6px}.settle-row b{font-size:12px}.settle-row input{margin:0;min-width:0}

/* P08：窄屏、安全区、键盘视口与离线状态。 */
.login{min-height:100dvh}.login input{box-sizing:border-box;min-height:48px}.h5{min-height:100dvh;padding-bottom:calc(92px + env(safe-area-inset-bottom,0px))}
.offline-banner{margin:0 0 10px;padding:10px 12px;border:1px solid #8a6a2f;border-radius:8px;background:#2a241b;color:#e8d3ad;font-size:11px;line-height:1.6}
.h5-btn,.h5-btn.sm,.event-btn{min-height:48px}.head-btn{min-width:48px}.head-btn,.back,.quick-actions button,.seg button,.search button,.search input,.modal .primary,.modal-actions button,.modal-head .ghost,.mini{min-height:48px}.seat{min-height:48px;font-size:9px}.seat small{font-size:8px}
.bottom{padding-bottom:calc(13px + env(safe-area-inset-bottom,0px))}.bottom button{min-height:48px}.h5>.modal-bg{position:fixed}.modal{box-sizing:border-box;max-height:82dvh;padding-bottom:calc(16px + env(safe-area-inset-bottom,0px));scroll-padding-block:16px calc(96px + env(safe-area-inset-bottom,0px));overscroll-behavior:contain}.modal-actions{position:sticky;bottom:0;z-index:2;background:#141416;padding:12px 0 4px}.modal select,.modal input,.modal textarea{box-sizing:border-box;min-height:48px}.action-field{margin-bottom:8px}.action-field label{display:block;color:#9c9489;font-size:11px;margin-bottom:5px}.action-field textarea{height:76px;padding:10px;resize:vertical;background:#0b0b0c;border:1px solid #343438;color:#f4ede1;border-radius:6px;font-size:12px}.room-choice label{min-height:48px}

/* dealer battle table view */
.dealer-tables{display:grid;gap:12px}.dealer-table-card{background:#12100f;border:1px solid #3f2d25;border-radius:12px;padding:12px}.dealer-table-head{display:flex;justify-content:space-between;align-items:center;border-bottom:1px solid #33251f;padding-bottom:8px;margin-bottom:8px}.dealer-table-head b{font-size:14px;color:#f1cf78}.dealer-table-head span{font-size:10px;color:#9d9184}.dealer-table-stage{position:relative;height:min(540px,142vw);min-height:480px;border-radius:16px;background:radial-gradient(ellipse at 50% 48%,#4b2020 0%,#241313 32%,#100909 64%,#070707 100%);border:1px solid #3b211c;box-shadow:inset 0 0 45px #000;overflow:hidden}.dealer-oval{position:absolute;left:50%;top:54%;width:66%;height:30%;transform:translate(-50%,-50%);border-radius:50%;background:radial-gradient(ellipse at center,#321414,#1b1111 55%,#0b0808);border:8px solid #8d5d37;box-shadow:0 0 0 4px #2c1712,0 0 0 9px #704a31,0 16px 34px #000,inset 0 0 30px #000;display:grid;place-items:center}.dealer-oval span{font-family:Georgia,serif;font-weight:900;font-size:58px;color:#b22a2c;text-shadow:0 0 18px #e03a3e88;transform:skewY(-4deg);letter-spacing:-6px;opacity:.9}.dealer-pos{position:absolute;left:50%;top:35%;transform:translate(-50%,-50%);border:1px solid #8f6a40;background:#0c0b0a;color:#e9c882;border-radius:6px;padding:8px 11px;font-size:9px;letter-spacing:1px;z-index:3;box-shadow:0 4px 16px #000}.dealer-table-seat{position:absolute;transform:translate(-50%,-50%);width:64px;min-height:80px;border:1px solid #4d3322;border-radius:9px;background:linear-gradient(180deg,#1b1411,#0b0908);color:#b9aa98;padding:7px 3px 5px;display:flex;flex-direction:column;align-items:center;gap:2px;z-index:2;box-shadow:0 4px 12px #0008}.dealer-table-seat.busy{border-color:#9d7442;background:linear-gradient(180deg,#2b1c13,#100c09);color:#f2d79f}.dealer-table-seat:disabled{opacity:.7}.dealer-seat-no{position:absolute;left:-4px;top:-3px;width:20px;height:20px;border-radius:50%;background:#d5ad74;color:#1b130b;font-size:10px;font-weight:800;display:grid;place-items:center;border:2px solid #0b0908}.dealer-seat-avatar{width:28px;height:28px;border-radius:50%;display:grid;place-items:center;background:#2b2018;color:#d5ad74;overflow:hidden;font-size:12px;margin-top:1px}.dealer-seat-avatar img{width:100%;height:100%;object-fit:cover}.dealer-table-seat b{font-size:9px;line-height:1.15;max-width:100%;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;word-break:break-all;text-align:center}.dealer-table-seat small{font-size:7px;line-height:1.15;color:#b9a17c;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:100%}.dealer-table-stage.ten .dealer-table-seat{width:56px;min-height:76px;padding:7px 2px 4px}.dealer-table-stage.ten .dealer-seat-avatar{width:25px;height:25px}.dealer-table-stage.ten .dealer-table-seat b{font-size:8px}.dealer-table-stage.ten .dealer-table-seat small{font-size:7px}.dealer-table-stage.ten .dealer-seat-no{width:18px;height:18px;font-size:9px}
@media(max-width:380px){.h5{padding-left:12px;padding-right:12px}.bottom button{font-size:8px}.table-oval{padding:12px;gap:6px}.settle-row{grid-template-columns:minmax(0,1fr) 64px 72px}}
@media(max-height:600px){.modal{max-height:calc(100dvh - 12px);border-radius:12px 12px 0 0}.modal-actions{position:static}}
.dealer-table-seat.pending{border-color:#ed963c;background:linear-gradient(180deg,#382111,#160d08)}.dealer-seat-pending-dot{width:9px;height:9px;border-radius:50%;background:#ff9d33;box-shadow:0 0 0 2px #2a170b,0 0 8px #ff9d33;flex:none}
.dealer-table-seat.playing{border-color:#4caf73;background:linear-gradient(180deg,#142b20,#0b1510);box-shadow:0 0 0 1px #3b8e5d,0 0 16px #36b86b55}.dealer-seat-playing-dot{width:9px;height:9px;border-radius:50%;background:#62d988;box-shadow:0 0 0 2px #102218,0 0 8px #62d988;flex:none}.dealer-table-seat small.dealer-seat-playing-text{color:#79dea0}
.player-package-section{border-top:1px solid #3a3024;margin-top:14px;padding-top:12px}.player-package-section h3{font-size:13px;color:#e8c47a;margin:0 0 8px}.player-package-choice{width:100%;min-height:62px;display:flex;align-items:center;justify-content:space-between;gap:10px;text-align:left;margin-top:10px;padding:10px 12px;border:1px solid #5a4a30;border-radius:8px;background:#211a12;color:#f4ede1}.player-package-choice b,.player-package-choice small{display:block}.player-package-choice b{font-size:12px}.player-package-choice small{font-size:10px;color:#b7a58d;margin-top:4px}.player-package-choice strong{font-size:12px;color:#f1cf78;white-space:nowrap}.package-confirm-bg{z-index:40}.package-confirm-bg .confirm{line-height:1.7;margin:14px 0}.package-confirm-bg .muted{line-height:1.7;margin-bottom:12px}
.dealer-table-seat small.dealer-seat-event-counts{white-space:normal;line-height:1.15;color:#b5d8bd;text-overflow:clip}
.battle-pages{display:grid;grid-template-columns:1fr 1fr;gap:4px;padding:4px;margin:4px 0 14px;border:1px solid #3a3024;border-radius:10px;background:#100e0d}.battle-pages button{min-height:44px;border:0;border-radius:7px;background:transparent;color:#9c9489;font-size:12px}.battle-pages button.on{background:#2a2117;color:#f0d49b;font-weight:700}.clock-page{min-height:65dvh}.clock-top{display:flex;justify-content:space-between;align-items:center;gap:10px;color:#d9c49f;font-size:12px;margin-bottom:10px}.clock-top button{min-height:40px;padding:0 12px;background:#1b1916;color:#cfc7bb;border:1px solid #3d3d3d;border-radius:7px}.clock-card{padding:18px;border:1px solid #665032;border-radius:16px;background:radial-gradient(circle at 50% 30%,#302315 0%,#17120e 56%,#0e0c0b 100%);box-shadow:0 18px 40px #0007}.clock-status{display:flex;justify-content:space-between;gap:8px;color:#d5ad74;font-size:11px}.clock-status span:last-child{color:#a69b89}.clock-main{text-align:center;padding:34px 0 28px}.clock-main small{display:block;color:#e5c484;font-size:17px}.clock-main strong{display:block;color:#f5e6c4;font-size:clamp(58px,17vw,86px);font-variant-numeric:tabular-nums;font-family:var(--st-mono),monospace;letter-spacing:-.06em;line-height:1.2}.clock-main span{font-size:11px;color:#9c9489}.clock-blinds{display:grid;grid-template-columns:repeat(3,1fr);gap:8px}.clock-blinds div{padding:11px 5px;text-align:center;border:1px solid #4c3828;border-radius:9px;background:#0d0c0b}.clock-blinds small{display:block;color:#9c9489;font-size:10px}.clock-blinds b{display:block;margin-top:4px;color:#f2d49a;font-size:21px}.clock-break{text-align:center;font-size:19px;color:#e5c484}.clock-next{display:flex;justify-content:space-between;gap:10px;align-items:center;margin-top:16px;padding-top:14px;border-top:1px solid #4c3828;font-size:11px}.clock-next span{color:#9c9489}.clock-next b{color:#d7c5a2;text-align:right}.clock-controls{display:grid;gap:8px;margin-top:14px}.clock-controls>div{display:grid;grid-template-columns:1fr 1fr;gap:8px}.clock-controls button{min-height:48px;border:1px solid #5a4a30;border-radius:8px;background:#211a13;color:#e8d3ad;font-size:12px}.clock-controls button.clock-primary{background:#c9aa6e;color:#1b150b;font-weight:800}.clock-controls button:disabled{opacity:.5}.clock-controls p,.clock-swipe-hint{color:#8f8578;text-align:center;font-size:10px;line-height:1.5}.clock-swipe-hint{margin:18px 0}
</style>
<style>
.mtt-room-tabs{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:7px;margin:12px 0}
.mtt-room-tabs button{min-width:0;text-align:left;min-height:64px;padding:9px;border:1px solid #49352a;border-radius:9px;background:#16110f;color:#f0dfc7}
.mtt-room-tabs button.on{border-color:#cfaa69;background:#2b2116;box-shadow:inset 0 0 0 1px #a7834a}
.mtt-room-tabs b,.mtt-room-tabs small{display:block;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.mtt-room-tabs b{font-size:12px}.mtt-room-tabs small{margin-top:6px;color:#a99b88;font-size:10px}
.mtt-plan-panel{margin:8px 0}.mtt-plan-panel summary{cursor:pointer;font-size:13px;font-weight:700;color:#e8d3ad}.mtt-plan-panel summary .tag-gold{margin-left:7px}.mtt-plan-panel>p{line-height:1.6}.mtt-plan-panel .st-select{width:100%;margin:6px 0 10px}.mtt-plan-player{display:flex;align-items:center;gap:8px;padding:8px 0;border-top:1px solid #343438}.mtt-plan-player span{flex:1;min-width:0}.mtt-plan-player b,.mtt-plan-player small{display:block;overflow:hidden;text-overflow:ellipsis}.mtt-plan-player b{font-size:12px}.mtt-plan-player small{font-size:9px;color:#9c9489;margin-top:3px}.mtt-plan-player .st-select{width:130px;margin:0}.mtt-plan-list{border:1px solid #5a4a30;border-radius:8px;padding:9px;margin:10px 0}.mtt-plan-list>b{font-size:11px;color:#d5ad74}.mtt-plan-list div{font-size:10px;color:#cfc7bb;padding:6px 0;border-top:1px solid #343438}.mtt-plan-list span,.dealer-seat-move-text{color:#e8bd72}
.mtt-controller-actions{display:grid;grid-template-columns:1fr 1fr;gap:7px;margin:8px 0}.mtt-controller-actions button{min-height:44px;padding:7px;border:1px solid #ad8952;border-radius:8px;background:#2a2117;color:#e8d3ad;font-size:11px}.mtt-controller-actions button:first-child{background:#c9aa6e;color:#1b150b;font-weight:700}.mtt-close-row{display:flex;align-items:center;gap:8px;padding:9px 0;border-top:1px solid #343438}.mtt-close-row span{flex:1}.mtt-close-row b,.mtt-close-row small{display:block}.mtt-close-row b{font-size:12px}.mtt-close-row small{font-size:10px;color:#9c9489;margin-top:4px}.mtt-close-row button{min-width:96px}.mtt-plan-list button{margin-top:4px}
</style>
