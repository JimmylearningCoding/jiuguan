<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import CardHistory from './CardHistory.vue'
import ActivityPosters from './ActivityPosters.vue'
import { customerAvatarUpload, customerLogin, customerLogout, customerMe, customerPasswordLogin, customerPasswordRegister, customerProfileAvatarUpload, customerRefresh, customerRegister, customerSetPassword, customerCaptcha, customerSms, customerStores, customerSwitchStore, http, newUuid, type ApiResult } from '@somtop/api-client'

const token = ref(sessionStorage.getItem('somtop.accessToken') || '')
const phone = ref('')
const code = ref('')
const loginMode = ref<'sms' | 'password' | 'register'>('sms')
const password = ref('')
const PASSWORD_RULE = '密码须为 8-32 位，同时包含大写字母、小写字母和数字，不能包含空格'
function validPassword(value: string) { return /^(?=.*[A-Z])(?=.*[a-z])(?=.*[0-9])\S{8,32}$/.test(value || '') }
const initialParams = new URLSearchParams(location.search)
const sourceStoreId = Number(initialParams.get('storeId') || 0)
const storeId = ref(sourceStoreId || Number(localStorage.getItem('somtop.customer.storeId') || 0))
const stores = ref<any[]>([])
const storeModal = ref(false)
const switching = ref(false)
const debugCode = ref('')
const loading = ref(false)
const error = ref('')
const notice = ref('')
const noBattleOpen = ref(false); const noBattleRefreshing = ref(false); const noBattleRefreshed = ref(false)
const online = ref(navigator.onLine)
const privacyOpen = ref(false)
const privacyAccepted = ref(localStorage.getItem('somtop.customer.privacy') === 'accepted')
const loginOpen = ref(false)
const publicLoading = ref(false)
const registrationOpen = ref(false)
const passwordProfile = ref(false)
const registrationToken = ref('')
const regNickname = ref('')
const regPassword = ref('')
const regPasswordConfirm = ref('')
const regAvatarUrl = ref('')
const regAvatarPreview = ref('')
const regAgreed = ref(false)
const regUploading = ref(false)
const regSubmitting = ref(false)
const regError = ref('')
const agreementOpen = ref(false)
const cropOpen = ref(false)
const cropSrc = ref('')
const cropImage = ref<HTMLImageElement | null>(null)
const cropZoom = ref(1)
const cropOffsetX = ref(0)
const cropOffsetY = ref(0)
const cropDragging = ref(false)
const cropStart = { x: 0, y: 0, ox: 0, oy: 0 }
const cropNaturalW = ref(0)
const cropNaturalH = ref(0)
const cropBaseScale = ref(1)
const cropUploading = ref(false)
const manualSeatOpen = ref(false)
const manualRoom = ref(0); const manualSeatNo = ref(0); const manualSeatError = ref('')
const manualRooms = ref<any[]>([]); const manualDetail = ref<any>(null); const manualLoading = ref(false)
const profileOpen = ref(false); const profileName = ref(''); const profileError = ref(''); const profileSaving = ref(false)
const profileAvatarUrl = ref(''); const profileAvatarPreview = ref('/default-avatar.svg')
const profileSection = ref<'logs' | 'orders' | 'gifts' | 'settings' | null>(null)
const passwordOpen = ref(false); const newPassword = ref(''); const newPasswordConfirm = ref(''); const passwordError = ref(''); const passwordSaving = ref(false)
const passwordWasSet = ref(false); const passwordSuccess = ref(false)
const smsSeconds = ref(0)
let smsTimer: ReturnType<typeof setInterval> | undefined
const seatIntent = ref<{ storeId: number; battleId: number; tableId: number; roomId: number; seatNo: number } | null>(null)
const boundBooth = ref<{ id: number; name: string; storeId: number } | null>(null)
const seatResult = ref<any>(null)
const seating = ref(false)
const tab = ref<'home' | 'ranking' | 'rank' | 'order' | 'profile'>('home')

const me = ref<any>(null)
const home = ref<any>({})
const rankingType = ref<'rank' | 'card'>('rank')
const rankingPeriod = ref<'all' | 'week' | 'month'>('all')
const rankPanel = ref<'rewards'|'logs'|'tiers'>('rewards')
const rankings = ref<any[]>([])
const myRanking = computed(() => rankings.value.find((r:any) => r.isMe))
const rankData = ref<any>({})
const orders = ref<any[]>([])
const catalog = ref<any>({ categories: [], items: [] })
const packages = ref<any[]>([])
const selectedPackageId = ref<number>(0)
const packageMenuOpen = ref(false)
const rebuyMenuOpen = ref(false)
const playingSeat = computed(() => currentSeat.value?.status === 1 && currentSeat.value.battleStatus === 2)
function openRebuyMenu() {
  if (!playingSeat.value) return
  rebuyMenuOpen.value = true
  loadPackages().catch(fail)
  loadHome().catch(fail)
}
const cartOpen = ref(false)
const servicePackageOpen = ref<any>(null)
const onlinePayment = ref<{enabled:boolean, provider:string|null, mock:boolean}>({ enabled:false, provider:null, mock:false })
const onlinePaymentSession = ref<any>(null)
const onlinePaymentTitle = ref('')
const onlinePaymentContext = ref<'service'|'battle'|'rebuy'>('service')
const packageCheckout = ref<any>(null)
const packageCheckoutOrigin = ref<'battle'|'rebuy'>('battle')
const onlinePaymentBusy = ref(false)
const onlinePaymentRefreshing = ref(false)
let onlinePaymentTimer: ReturnType<typeof setInterval> | undefined
const serviceRefreshing = ref(false)
const joining = ref(false)
const cart = ref<any[]>([])
const activeCategory = ref<number | null>(null)
const deliveryPosition = ref('')
const deliveryLocations = ref<{tables:any[],booths:any[]}>({tables:[],booths:[]})
const orderRemark = ref('')
const submittingOrder = ref(false)
const drinkCardShortageOpen = ref(false)
const orderKey = ref('')
const assets = ref<any>(null)
const assetNotOpened = ref(false)
const debts = ref<any[]>([])
const gifts = ref<any[]>([])
const cardKinds = ['GAME_CARD', 'DRINK_CARD'] as const
const cardHistoryRefresh = ref(0)
const walletLogs = ref<any[]>([])
const journey = ref<any[]>([])
const assetPanel = ref<'cards'|'wallet'>('cards')
const battleDetail = ref<any>(null)
const currentSeat = ref<any>(null)
const seatRemovalNotice = ref<'DEALER_CANCELLED' | 'EXPIRED' | null>(null)
const seatClock = ref(Date.now())
let seatClockTimer: ReturnType<typeof setInterval> | undefined
let currentSeatTimer: ReturnType<typeof setInterval> | undefined
const pendingDeadline = ref(0)
const battleOpen = ref(false)
const battleStatusOpen = ref(false)
const battleRooms = ref<any[]>([])
const activeRoomId = ref(0)
const battleRoomsLoading = ref(false)
const seatPositions9 = [
  { left: '68%', top: '10%' }, { left: '86%', top: '32%' }, { left: '86%', top: '58%' },
  { left: '72%', top: '84%' }, { left: '50%', top: '84%' }, { left: '28%', top: '84%' },
  { left: '14%', top: '58%' }, { left: '14%', top: '32%' }, { left: '32%', top: '10%' }
]
const seatPositions10 = [
  { left: '68%', top: '10%' }, { left: '86%', top: '32%' }, { left: '86%', top: '58%' },
  { left: '78%', top: '84%' }, { left: '60%', top: '84%' }, { left: '40%', top: '84%' },
  { left: '22%', top: '84%' }, { left: '14%', top: '58%' }, { left: '14%', top: '32%' },
  { left: '32%', top: '10%' }
]
const seatPositions6 = [
  { left: '68%', top: '12%' }, { left: '86%', top: '40%' }, { left: '68%', top: '80%' },
  { left: '32%', top: '80%' }, { left: '14%', top: '40%' }, { left: '32%', top: '12%' }
]
const activeTableId = ref<number | null>(null)
const activeTable = computed(() => (battleDetail.value?.tables || []).find((t: any) => t.id === activeTableId.value))
const activeRoom = computed(() => battleRooms.value.find((r: any) => r.roomId === activeRoomId.value) || battleRooms.value[0] || null)
const myBattlePlayer = computed(() => (battleDetail.value?.players || []).find((p: any) => p.isMe))
const myBattleSeatTable = computed(() => (battleDetail.value?.tables || []).find((t: any) => t.id === myBattlePlayer.value?.tableId))
const activeDeliveryPosition = computed(() => currentSeat.value?.seatNo
  ? `${currentSeat.value.tableName} ${currentSeat.value.seatNo}号座`
  : deliveryPosition.value)
const seatCountdown = computed(() => {
  const seconds = Math.max(0, Math.ceil((pendingDeadline.value - seatClock.value) / 1000))
  return `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`
})
function setCurrentSeat(seat: any) {
  currentSeat.value = seat?.seatNo ? seat : null
  if (!playingSeat.value) rebuyMenuOpen.value = false
  if (playingSeat.value && seat.chips != null && Number(seat.chips) === 0) {
    const key = `somtop.rebuyMenu.${storeId.value}.${seat.battlePlayerId}`
    const round = String(seat.rebuyCount ?? 0)
    if (sessionStorage.getItem(key) !== round) {
      sessionStorage.setItem(key, round)
      openRebuyMenu()
    }
  }
  pendingDeadline.value = seat?.status === 5 && seat.pendingSeconds != null
    ? Date.now() + Number(seat.pendingSeconds) * 1000 : 0
}
async function loadCurrentSeat() {
  if (!token.value) { setCurrentSeat(null); return }
  setCurrentSeat(await get<any>('/v1/customer/current-seat'))
}
async function returnToCurrentBattle() {
  await loadCurrentSeat()
  const seat = currentSeat.value
  if (!seat) { error.value = '当前没有有效的比赛座位'; return }
  try {
    await loadBattleRooms(seat.battleId, seat.tableId)
    history.pushState({ battlePage: true }, '', `${location.pathname}?storeId=${storeId.value}#/battle/${seat.battleId}/table/${seat.tableId}`)
  } catch (e) { fail(e) }
}
const myBattleStatus = computed(() => {
  if (!myBattlePlayer.value) return '尚未报名本场'
  return ({ 0: '已报名，待落座', 1: '已落座', 2: '已掉落', 3: '已退赛', 4: '已移除', 5: '待付游戏卡' } as Record<number, string>)[myBattlePlayer.value.status] || '参赛状态待确认'
})
const battlePackages = computed(() => packages.value.filter((p:any) => p.gameCardItemId === battleDetail.value?.battle?.gameCard?.itemId))
const menuPackages = computed(() => rebuyMenuOpen.value
  ? packages.value.filter((p:any) => p.gameCardItemId === currentSeat.value?.gameCardItemId)
  : battlePackages.value)
function closePackageMenu() {
  rebuyMenuOpen.value = false
  packageMenuOpen.value = false
}
const selectedBattlePackage = computed(() => battlePackages.value.find((p:any) => p.id === selectedPackageId.value))
const seatPackages = computed(() => packages.value.filter((p:any) => p.gameCardItemId === seatResult.value?.gameCardItemId))

const currentStore = computed(() => home.value.store || {})
const brandName = computed(() => String(home.value.brandName || currentStore.value.name || 'STARRIVER').trim() || 'STARRIVER')
watch(brandName, (value) => { document.title = `${value} 顾客端` }, { immediate: true })
const myAssets = computed(() => assets.value || home.value.assets || {})
const cartTotalUnits = computed(() => cart.value.reduce((s, x) => s + x.units * x.quantity, 0))
const drinkItems = computed(() => (catalog.value.items || []).filter((i: any) => i.itemType === 'PRODUCT' && i.sellStatus === 1))
const serviceCategories = computed(() => (catalog.value.categories || []).filter((c: any) => c.status === 1).sort((a: any, b: any) => (a.sort || 0) - (b.sort || 0) || a.id - b.id))
const servicePackageItems = computed(() => (catalog.value.items || []).filter((i: any) => i.itemType === 'PACKAGE' && i.sellStatus === 1))
const packageCategory = computed(() => serviceCategories.value.find((c: any) => c.name === '套餐'))
const servicePackages = computed(() => packages.value.map((p: any) => {
  const meta = servicePackageItems.value.find((i: any) => Number(i.id) === Number(p.id))
  return { ...p, categoryId: meta?.categoryId ?? packageCategory.value?.id ?? null, iconUrl: meta?.iconUrl || '' }
}))
const selectedServiceCategory = computed(() => serviceCategories.value.find((c: any) => c.id === activeCategory.value) || serviceCategories.value[0] || null)
const visibleServicePackages = computed(() => {
  const cat = selectedServiceCategory.value
  return cat ? servicePackages.value.filter((p: any) => Number(p.categoryId) === Number(cat.id)) : []
})
const visibleDrinkItems = computed(() => {
  const cat = selectedServiceCategory.value
  return cat ? drinkItems.value.filter((i: any) => Number(i.categoryId) === Number(cat.id)) : []
})
const serviceWalletBalance = computed(() => Number(myAssets.value.principalCent || 0) + Number(myAssets.value.bonusCent || 0))
const cartCount = computed(() => cart.value.reduce((sum, x) => sum + Number(x.quantity || 0), 0))
const CATEGORY_ICON_PATHS: Record<string, string> = {
  '套餐': 'M3.5 8.5h17v11h-17z M2.5 5.5h19v3h-19z M12 5.5v14 M8 5.5c-1.6 0-2.7-.8-2.7-1.9S6.6 1.7 8.2 1.7c2.2 0 3.8 3.8 3.8 3.8 M15.8 5.5c1.6 0 2.7-.8 2.7-1.9s-1.1-1.9-2.7-1.9c-2.2 0-3.8 3.8-3.8 3.8',
  '精酿': 'M5 8h10v11a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V8z M15 10h2.2a1.8 1.8 0 0 1 1.8 1.8v3.4a1.8 1.8 0 0 1-1.8 1.8H15 M8 5c0-1.2 1.1-2.2 2.5-2.2S13 3.8 13 5 M7.5 12h5 M7.5 15h5',
  '啤酒': 'M10 2.5h4v3l1 3v10a2 2 0 0 1-2 2h-2a2 2 0 0 1-2-2v-10l1-3v-3z M10 8.5h4 M10 12h4 M10 15.5h4',
  '软饮': 'M6.5 6h11l-1.2 14h-8.6L6.5 6z M8.2 10h7.6 M12 2.5l-1 8 M9 2.5h6',
  '食品': 'M4 12h16c0 4.4-3.6 8-8 8s-8-3.6-8-8z M8 9c0-1.2 1-1.8 1-3S8 4 8 3 M12 9c0-1.2 1-1.8 1-3S12 4 12 3 M16 9c0-1.2 1-1.8 1-3S16 4 16 3'
}
const PACKAGE_ICON_PATH = 'M8 3.5h8v4.8a4 4 0 0 1-8 0V3.5z M6 5H3.5v1.5A3 3 0 0 0 6.5 9.5 M18 5h2.5v1.5a3 3 0 0 1-3 3 M12 12.3v3.7 M8.5 20h7 M9.5 16h5 M9.5 16v4 M14.5 16v4'
function categoryIconPath(name: string) { return CATEGORY_ICON_PATHS[name] || CATEGORY_ICON_PATHS['套餐'] }
function serviceItemIconPath(item: any) {
  const cat = serviceCategories.value.find((c: any) => Number(c.id) === Number(item?.categoryId))
  return categoryIconPath(cat?.name || '套餐')
}
function serviceUnitsText(units: any) {
  const n = Number(units || 0) / 1000
  return `${Number.isInteger(n) ? n : Number(n.toFixed(2))} 张酒卡`
}
function packageSummary(p: any) {
  const parts: string[] = []
  if (Number(p?.gameCardQty) > 0) parts.push(`游戏卡 ${p.gameCardQty} 张`)
  if (Number(p?.drinkCardQty) > 0) parts.push(`酒卡 ${p.drinkCardQty} 张`)
  return parts.length ? `含${parts.join('、')}` : '店内套餐'
}
const nextTier = computed(() => {
  const tiers = rankData.value.tiers || []
  const score = rankData.value.score || 0
  return tiers.find((t: any) => t.minScore > score) || null
})
const progress = computed(() => {
  const t = nextTier.value
  if (!t) return 100
  const base = rankData.value.tier?.minScore || 0
  const span = Math.max(1, t.minScore - base)
  return Math.min(100, Math.max(0, Math.round(((rankData.value.score - base) / span) * 100)))
})

function ok(msg: string) { notice.value = msg; error.value = ''; setTimeout(() => { notice.value = '' }, 4000) }
function clearSession() {
  sessionStorage.removeItem('somtop.accessToken')
  sessionStorage.removeItem('somtop.storeId')
  token.value = ''; me.value = null
  resetPrivateData()
}
/** 扫码进入指定门店时，必须让登录态跟随扫码门店，不能沿用另一个租户的旧会话。 */
async function reconcileScannedStoreSession(): Promise<'none'|'switched'|'logged_out'> {
  if (!sourceStoreId || !token.value) return 'none'
  let current: any
  try {
    current = await customerMe()
  } catch {
    try { await customerLogout() } catch { /* ignore */ }
    clearSession()
    storeId.value = sourceStoreId
    localStorage.setItem('somtop.customer.storeId', String(sourceStoreId))
    return 'logged_out'
  }
  if (Number(current?.storeId) === sourceStoreId) return 'none'
  try {
    await customerSwitchStore(sourceStoreId)
    token.value = sessionStorage.getItem('somtop.accessToken') || ''
    storeId.value = sourceStoreId
    localStorage.setItem('somtop.customer.storeId', String(sourceStoreId))
    resetPrivateData()
    notice.value = '已切换到扫码门店，正在刷新数据'
    return 'switched'
  } catch {
    // 跨租户扫码不能沿用旧租户身份；退出现有顾客会话，回到扫码门店的公开页/登录页。
    try { await customerLogout() } catch { /* ignore */ }
    clearSession()
    storeId.value = sourceStoreId
    localStorage.setItem('somtop.customer.storeId', String(sourceStoreId))
    notice.value = '该门店与当前登录账号不属于同一租户，请重新登录'
    return 'logged_out'
  }
}
function fail(e: unknown, authRequest = false) {
  const status = (e as any)?.response?.status
  const code = (e as any)?.code
  const message = (e as any)?.response?.data?.message
  if (status === 401) {
    if (authRequest) { error.value = message || '手机号或验证码错误，请重新获取验证码'; return }
    clearSession(); error.value = '登录已过期，请重新登录'; return
  }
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
function money(c: number | undefined | null) { return '¥' + ((c || 0) / 100).toFixed(2) }
function orderStatusText(o: any) {
  if (o.deliveryType === 'DRINK_CARD') return ({ 0: '核销处理中', 1: '待交付', 2: '已交付', 3: '已关闭', 4: '已退款' } as any)[o.status] || '—'
  return ({ 0: '待确认', 1: '处理中', 2: '已完成', 3: '已关闭', 4: '已退款' } as any)[o.status] || '—'
}
function cardUnits(units: number | null | undefined) { return `${((units || 0) / 1000).toFixed(1)} 张酒卡` }
function specText(sku: any) {
  if (sku?.specsJson) {
    const raw = String(sku.specsJson).trim()
    try {
      const value = JSON.parse(raw)
      if (typeof value === 'string' && value.trim()) return value.trim()
      if (value && typeof value === 'object') return Object.entries(value).map(([k, v]) => `${k}:${v}`).join(' · ')
    } catch { /* 兼容旧数据或非 JSON 文本。 */ }
    if (raw) return raw
  }
  return '标准规格'
}
function giftStatus(s: number) { return ({ 0: '可用', 1: '已核销', 2: '已过期', 3: '已作废' } as any)[s] || '—' }
function battleStatus(s: number) { return ({ 0: '未开始', 1: '开放落座', 2: '进行中', 3: '已结算', 4: '已作废' } as any)[s] || '—' }
function battleLogType(s: string) { return ({ BATTLE_JOIN: '比赛报名', BATTLE_REBUY: 'Rebuy', BATTLE_ADD_ON: 'Add-on', BATTLE_REWARD: '名次奖励', BATTLE_REFUND: '比赛作废退回' } as any)[s] || s }
function battleLogQty(log: any) {
  if (log.itemType === 'DRINK_CARD') return `${log.changeQty > 0 ? '+' : ''}${(Number(log.changeQty || 0) / 1000).toFixed(1)} 张酒卡`
  return `${log.changeQty > 0 ? '+' : ''}${log.changeQty} ${log.unit || '张'}`
}
function eventLimitText(n: number | undefined) { return Number(n) > 0 ? ` / 上限 ${n} 次` : ' / 不限次数' }
function eventCutoffText(start: string | undefined, minutes: number | undefined) {
  if (!Number(minutes)) return '不限时间'
  if (!start) return `开局后 ${minutes} 分钟截止`
  const d = new Date(String(start).replace(' ', 'T'))
  d.setMinutes(d.getMinutes() + Number(minutes))
  return `${d.toLocaleString('zh-CN', { hour12: false })} 截止`
}

async function get<T>(path: string): Promise<T> {
  const res = await http.get<ApiResult<T>>(path)
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}
async function post<T>(path: string, body: any = {}): Promise<T> {
  ensureOnline()
  const res = await http.post<ApiResult<T>>(path, body)
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}

function acceptPrivacy() {
  localStorage.setItem('somtop.customer.privacy', 'accepted')
  privacyAccepted.value = true; privacyOpen.value = false; error.value = ''
}
function rejectPrivacy() {
  localStorage.removeItem('somtop.customer.privacy')
  privacyAccepted.value = false; privacyOpen.value = false
  error.value = '同意隐私提示后才能使用手机号登录'
}
const captcha = ref<{id:string; image:string} | null>(null)
const pictureCode = ref('')
const smsBusy = ref(false)
const confirmingPhone = ref(false)
const confirmPassword = ref('')
const confirmCode = ref('')
const confirmBusy = ref(false)
watch([tab, token, storeId, battleOpen], () => { confirmingPhone.value = false })
watch(confirmingPhone, () => {
  confirmPassword.value = ''; confirmCode.value = ''; debugCode.value = ''; resetPicture()
})
async function verifyMyPhone() {
  if (confirmBusy.value) return
  if (!confirmPassword.value || !/^\d{6}$/.test(confirmCode.value)) {
    error.value = '请输入当前登录密码和 6 位短信验证码'; return
  }
  confirmBusy.value = true
  error.value = ''
  try {
    const result = await http.post<ApiResult<{verified:boolean}>>('/v1/customer/me/phone/confirm',
      { password: confirmPassword.value, code: confirmCode.value })
    if (result.code !== 0 || !result.data.verified) throw new Error(result.message)
    me.value.phoneVerificationRequired = false
    confirmingPhone.value = false
    ok('手机号已验证，可以使用短信登录了')
  } catch (e) { fail(e) } finally { confirmBusy.value = false }
}
const challengePhone = computed(() => confirmingPhone.value ? me.value?.phone : phone.value)
function resetPicture() {
  captcha.value = null
  pictureCode.value = ''
}
const pictureInput = ref<HTMLInputElement | null>(null)
watch(captcha, value => { if (value) pictureInput.value?.focus() }, { flush: 'post' })
function cancelCaptcha() {
  if (smsBusy.value) return
  resetPicture()
  error.value = ''
}
watch([phone, storeId, loginMode, loginOpen], () => { resetPicture(); code.value = ''; debugCode.value = '' })
function startSmsCountdown(seconds = 60) {
  const until = Date.now() + seconds * 1000
  smsSeconds.value = seconds
  if (smsTimer) clearInterval(smsTimer)
  smsTimer = setInterval(() => {
    smsSeconds.value = Math.max(0, Math.ceil((until - Date.now()) / 1000))
    if (!smsSeconds.value && smsTimer) { clearInterval(smsTimer); smsTimer = undefined }
  }, 1000)
}
async function loadPicture() {
  pictureCode.value = ''
  const store = storeId.value, mobile = challengePhone.value, mode = loginMode.value, confirming = confirmingPhone.value
  const result = await customerCaptcha(store, mobile)
  if ((loginOpen.value || confirming) && confirming === confirmingPhone.value && store === storeId.value && mobile === challengePhone.value && loginMode.value === mode) captcha.value = result
}
async function sendCode(refresh = false) {
  const confirming = confirmingPhone.value
  const registering = !confirming && loginMode.value === 'register'
  if ((!registering && smsSeconds.value > 0) || smsBusy.value) return
  error.value = ''
  if (!confirming && !privacyAccepted.value) { privacyOpen.value = true; return }
  if (!storeId.value) { error.value = '请选择门店'; return }
  if (!/^1\d{10}$/.test(challengePhone.value)) { error.value = '请输入正确的 11 位手机号'; return }
  if (registering) {
    if (!validPassword(regPassword.value)) { error.value = PASSWORD_RULE; return }
    if (regPassword.value !== regPasswordConfirm.value) { error.value = '两次输入的密码不一致'; return }
    if (!regAgreed.value) { error.value = '请先阅读并同意用户协议'; return }
  }
  smsBusy.value = true
  const challenge = refresh ? null : captcha.value
  try {
    ensureOnline()
    if (!challenge) { await loadPicture(); return }
    if (!/^\d{4}$/.test(pictureCode.value)) { error.value = '请先输入图片中的 4 位数字'; return }
    if (registering) {
      await customerPasswordRegister(storeId.value, phone.value, regPassword.value, challenge.id, pictureCode.value, regAgreed.value)
      resetPicture()
      regPassword.value = ''; regPasswordConfirm.value = ''; regAgreed.value = false
      loginMode.value = 'password'
      // The password account already has an authenticated session. Collect its
      // profile before booting the home page or following a scanned table link.
      passwordProfile.value = true
      registrationToken.value = ''
      regNickname.value = ''; regError.value = ''
      regAvatarUrl.value = ''; regAvatarPreview.value = '/default-avatar.svg'
      loginOpen.value = false; registrationOpen.value = true
      return
    }
    const r = await customerSms(storeId.value, challengePhone.value, challenge.id, pictureCode.value, confirming)
    resetPicture()
    debugCode.value = r?.debugCode || ''
    startSmsCountdown()
    ok('短信验证码已发送，5 分钟内有效')
  } catch (e) {
    fail(e, true)
    const wait = error.value.match(/请 (\d+) 秒后重发短信验证码/)
    if (wait) { resetPicture(); startSmsCountdown(Number(wait[1])) }
    else if (challenge && (e as any)?.response?.status === 400) {
      try { await loadPicture() } catch (err) { resetPicture(); fail(err, true) }
    } else resetPicture()
  } finally { smsBusy.value = false }
}
async function doLogin() {
  error.value = ''
  if (!privacyAccepted.value) { privacyOpen.value = true; return }
  if (!storeId.value || !/^1\d{10}$/.test(phone.value) || !/^\d{6}$/.test(code.value)) { error.value = '请填写门店、手机号和 6 位验证码'; return }
  try {
    ensureOnline()
    const result: any = await customerLogin(storeId.value, phone.value, code.value)
    if (result.registrationRequired) {
      registrationToken.value = result.registrationToken || ''
      regNickname.value = ''; regPassword.value = ''; regPasswordConfirm.value = ''
      regAvatarUrl.value = ''; regAvatarPreview.value = '/default-avatar.svg'
      regAgreed.value = false; regError.value = ''
      loginOpen.value = false; registrationOpen.value = true
      return
    }
    token.value = sessionStorage.getItem('somtop.accessToken') || ''
    localStorage.setItem('somtop.customer.storeId', String(storeId.value))
    code.value = ''; debugCode.value = ''
    await boot()
    loginOpen.value = false
  } catch (e) { fail(e, true) }
}

async function doPasswordLogin() {
  error.value = ''
  if (!privacyAccepted.value) { privacyOpen.value = true; return }
  if (!storeId.value || !/^1\d{10}$/.test(phone.value)) { error.value = '请填写门店和 11 位手机号'; return }
  if (!password.value) { error.value = '请输入登录密码'; return }
  loading.value = true
  try {
    ensureOnline()
    await customerPasswordLogin(storeId.value, phone.value, password.value)
    await finishPasswordLogin()
  } catch (e) { fail(e, true) } finally { loading.value = false }
}

async function finishPasswordLogin() {
    token.value = sessionStorage.getItem('somtop.accessToken') || ''
    localStorage.setItem('somtop.customer.storeId', String(storeId.value))
    password.value = ''; code.value = ''; debugCode.value = ''
    await boot()
    loginOpen.value = false
}

function switchLoginMode(next: 'sms' | 'password' | 'register') {
  if (smsBusy.value || loading.value || next === loginMode.value) return
  password.value = ''; regPassword.value = ''; regPasswordConfirm.value = ''; regAgreed.value = false
  loginMode.value = next
  error.value = ''
  debugCode.value = ''
}

function onRegistrationAvatar(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) { regError.value = '仅支持 JPG / PNG / WebP 图片'; return }
  if (file.size > 5 * 1024 * 1024) { regError.value = '头像不能超过 5MB'; return }
  regError.value = ''
  if (cropSrc.value) URL.revokeObjectURL(cropSrc.value)
  cropSrc.value = URL.createObjectURL(file)
  cropZoom.value = 1; cropOffsetX.value = 0; cropOffsetY.value = 0
  cropOpen.value = true
}

function onProfileAvatar(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) { profileError.value = '仅支持 JPG / PNG / WebP 图片'; return }
  if (file.size > 5 * 1024 * 1024) { profileError.value = '头像不能超过 5MB'; return }
  profileError.value = ''
  if (cropSrc.value) URL.revokeObjectURL(cropSrc.value)
  cropSrc.value = URL.createObjectURL(file)
  cropZoom.value = 1; cropOffsetX.value = 0; cropOffsetY.value = 0
  cropOpen.value = true
}

function onCropImageLoad() {
  const img = cropImage.value
  if (!img) return
  cropNaturalW.value = img.naturalWidth; cropNaturalH.value = img.naturalHeight
  cropBaseScale.value = 280 / Math.min(cropNaturalW.value, cropNaturalH.value)
  clampCrop()
}

function cropLimit(axis: 'x' | 'y') {
  const natural = axis === 'x' ? cropNaturalW.value : cropNaturalH.value
  const scaled = natural * cropBaseScale.value * cropZoom.value
  return Math.max(0, (scaled - 280) / 2)
}
function clampCrop() {
  const mx = cropLimit('x'), my = cropLimit('y')
  cropOffsetX.value = Math.max(-mx, Math.min(mx, cropOffsetX.value))
  cropOffsetY.value = Math.max(-my, Math.min(my, cropOffsetY.value))
}
function onCropZoom() {
  clampCrop()
}
function startCropDrag(e: PointerEvent) {
  cropDragging.value = true
  cropStart.x = e.clientX; cropStart.y = e.clientY
  cropStart.ox = cropOffsetX.value; cropStart.oy = cropOffsetY.value
  ;(e.currentTarget as HTMLElement).setPointerCapture?.(e.pointerId)
}
function moveCropDrag(e: PointerEvent) {
  if (!cropDragging.value) return
  const maxX = cropLimit('x'), maxY = cropLimit('y')
  cropOffsetX.value = Math.max(-maxX, Math.min(maxX, cropStart.ox + e.clientX - cropStart.x))
  cropOffsetY.value = Math.max(-maxY, Math.min(maxY, cropStart.oy + e.clientY - cropStart.y))
}
function endCropDrag() { cropDragging.value = false }
function closeCrop() {
  cropOpen.value = false; cropDragging.value = false
  if (cropSrc.value) URL.revokeObjectURL(cropSrc.value)
  cropSrc.value = ''
}
async function confirmCrop() {
  const img = cropImage.value
  if (!img || cropUploading.value) return
  const side = 280 / (cropBaseScale.value * cropZoom.value)
  const sx = cropNaturalW.value / 2 - side / 2 - cropOffsetX.value / (cropBaseScale.value * cropZoom.value)
  const sy = cropNaturalH.value / 2 - side / 2 - cropOffsetY.value / (cropBaseScale.value * cropZoom.value)
  const canvas = document.createElement('canvas'); canvas.width = 512; canvas.height = 512
  const ctx = canvas.getContext('2d'); if (!ctx) return
  ctx.fillStyle = '#0b0b0b'; ctx.fillRect(0, 0, 512, 512)
  ctx.drawImage(img, sx, sy, side, side, 0, 0, 512, 512)
  cropUploading.value = true; regError.value = ''; profileError.value = ''
  try {
    const blob = await new Promise<Blob | null>(resolve => canvas.toBlob(resolve, 'image/jpeg', 0.9))
    if (!blob) throw new Error('头像处理失败')
    const file = new File([blob], 'avatar.jpg', { type: 'image/jpeg' })
    if (passwordProfile.value) {
      const uploaded: any = await customerProfileAvatarUpload(file)
      regAvatarUrl.value = uploaded.url
      if (regAvatarPreview.value.startsWith('blob:')) URL.revokeObjectURL(regAvatarPreview.value)
      regAvatarPreview.value = URL.createObjectURL(file)
    } else if (registrationOpen.value) {
      const uploaded: any = await customerAvatarUpload(file, registrationToken.value)
      regAvatarUrl.value = uploaded.url
      if (regAvatarPreview.value.startsWith('blob:')) URL.revokeObjectURL(regAvatarPreview.value)
      regAvatarPreview.value = URL.createObjectURL(file)
    } else {
      const uploaded: any = await customerProfileAvatarUpload(file)
      profileAvatarUrl.value = uploaded.url
      profileAvatarPreview.value = uploaded.url
    }
    closeCrop()
  } catch (e) {
    const message = (e as any)?.response?.data?.message || (e as any)?.message || '头像上传失败'
    if (registrationOpen.value) regError.value = message
    else profileError.value = message
  } finally { cropUploading.value = false }
}

function closeRegistration() {
  if (regAvatarPreview.value.startsWith('blob:')) URL.revokeObjectURL(regAvatarPreview.value)
  regAvatarPreview.value = ''; regAvatarUrl.value = ''
  passwordProfile.value = false
  registrationOpen.value = false; registrationToken.value = ''
}

async function backToLogin() {
  if (passwordProfile.value) {
    closeRegistration()
    await finishPasswordLogin()
    return
  }
  closeRegistration()
  loginOpen.value = true
}

async function submitRegistration() {
  if (regSubmitting.value) return
  regError.value = ''
  if (!regNickname.value.trim()) { regError.value = '请设置昵称'; return }
  if (passwordProfile.value) {
    regSubmitting.value = true
    try {
      ensureOnline()
      const result = await http.patch<ApiResult<unknown>>('/v1/customer/profile', {
        nickname: regNickname.value.trim(), avatarUrl: regAvatarUrl.value || '/default-avatar.svg'
      })
      if (result.code !== 0) throw new Error(result.message)
      closeRegistration()
      await finishPasswordLogin()
      ok('会员资料已保存')
    } catch (e) {
      regError.value = (e as any)?.message || '资料保存失败，请重试'
    } finally { regSubmitting.value = false }
    return
  }
  if (!validPassword(regPassword.value)) { regError.value = PASSWORD_RULE; return }
  if (regPassword.value !== regPasswordConfirm.value) { regError.value = '两次输入的密码不一致'; return }
  if (!regAgreed.value) { regError.value = '请先阅读并同意用户协议'; return }
  regSubmitting.value = true
  try {
    ensureOnline()
    await customerRegister(registrationToken.value, regNickname.value.trim(), regAvatarUrl.value || '/default-avatar.svg', true, regPassword.value)
    token.value = sessionStorage.getItem('somtop.accessToken') || ''
    localStorage.setItem('somtop.customer.storeId', String(storeId.value))
    closeRegistration()
    regPassword.value = ''; regPasswordConfirm.value = ''
    code.value = ''; debugCode.value = ''
    await boot(); ok('注册成功，欢迎加入')
  } catch (e) { regError.value = (e as any)?.message || '注册失败，请稍后重试' } finally { regSubmitting.value = false }
}
async function doLogout() { try { if (navigator.onLine) await customerLogout() } finally { clearSession(); storeModal.value = false; seatResult.value = null; error.value = ''; notice.value = ''; await loadPublicHome() } }

function resetPrivateData() {
  home.value = {}; rankings.value = []; rankData.value = {}; orders.value = []; catalog.value = { categories: [], items: [] }
  cart.value = []; cartOpen.value = false; servicePackageOpen.value = null; serviceRefreshing.value = false; assets.value = null; debts.value = []; gifts.value = []; walletLogs.value = []; journey.value = []; packages.value = []; selectedPackageId.value = 0
  activeCategory.value = null; deliveryPosition.value = ''; orderRemark.value = ''; orderKey.value = ''; submittingOrder.value = false
  battleDetail.value = null; battleOpen.value = false; battleStatusOpen.value = false; packageMenuOpen.value = false; seatResult.value = null; activeTableId.value = null
  drinkCardShortageOpen.value = false; seatRemovalNotice.value = null
  onlinePayment.value = { enabled:false, provider:null, mock:false }; onlinePaymentSession.value = null; onlinePaymentTitle.value = ''
  onlinePaymentContext.value = 'service'; packageCheckout.value = null
  profileSection.value = null; profileOpen.value = false; profileSaving.value = false
  onlinePaymentBusy.value = false; onlinePaymentRefreshing.value = false
  stopOnlinePaymentPolling()
  setCurrentSeat(null); boundBooth.value = null
  tab.value = 'home'
}
async function loadStores() {
  const list = await customerStores(token.value ? undefined : (sourceStoreId || undefined))
  stores.value = list || []
  if (!token.value && !stores.value.some(s => s.id === storeId.value)) storeId.value = stores.value[0]?.id || 0
}
async function changeStore(id: number) {
  if (switching.value) return
  if (id === storeId.value) {
    localStorage.setItem('somtop.customer.storeId', String(id))
    storeModal.value = false
    return
  }
  switching.value = true; error.value = ''
  try {
    ensureOnline()
    if (token.value) {
      await customerSwitchStore(id)
      token.value = sessionStorage.getItem('somtop.accessToken') || ''
      resetPrivateData()
      if (seatIntent.value?.storeId !== id) seatIntent.value = null
    }
    storeId.value = id
    if (boundBooth.value?.storeId !== id) boundBooth.value = null
    localStorage.setItem('somtop.customer.storeId', String(id))
    storeModal.value = false
    await loadStores()
    if (!token.value) { await loadPublicHome(); return }
    if (await boot()) ok('已切换门店，数据已刷新')
  } catch (e) { fail(e) } finally { switching.value = false }
}

async function boot() {
  loading.value = true; error.value = ''
  try {
    me.value = await customerMe()
    if (me.value?.audience !== 'customer') { clearSession(); throw new Error('当前会话不是顾客端会话，请重新登录') }
    storeId.value = Number(me.value.storeId)
    localStorage.setItem('somtop.customer.storeId', String(storeId.value))
    await Promise.all([loadHome(), loadRankings(), loadRank(), loadOrders(), loadCatalog(), loadAssets(), loadStores(), loadPackages(), loadCurrentSeat(), loadDeliveryLocations()])
    await loadOnlinePaymentAvailability()
    if (!await syncBattleRoute()) return false
    const roomId = Number(initialParams.get('roomId') || 0)
    const seatNo = Number(initialParams.get('seatNo') || 0)
    if (sourceStoreId === storeId.value && roomId && seatNo) {
      if (!await querySeat(roomId, seatNo)) return false
    }
    await openScannedBooth()
    return true
  } catch (e) { fail(e); return false } finally { loading.value = false }
}

async function openScannedBooth() {
  const boothId = Number(initialParams.get('boothId') || 0)
  if (!boothId || !sourceStoreId) return
  if (sourceStoreId !== storeId.value) {
    boundBooth.value = null
    error.value = '吧台二维码属于其他门店，请先切换门店'
    return
  }
  const r = await http.get<ApiResult<any>>('/v1/customer/public/booth', { params: { storeId: sourceStoreId, boothId } })
  if (r.code !== 0) throw new Error(r.message)
  boundBooth.value = { id: Number(r.data.id), name: r.data.name, storeId: sourceStoreId }
  deliveryPosition.value = `${r.data.name}（${r.data.boothNo}号）`
  tab.value = 'order'
  if (!token.value) openLogin()
}
async function loadPublicHome() {
  if (!storeId.value) { const list = await customerStores(sourceStoreId || undefined); stores.value = list || []; storeId.value = stores.value[0]?.id || 0 }
  if (!storeId.value) return
  publicLoading.value = true
  try {
    const r = await http.get<ApiResult<any>>('/v1/customer/public/home', { params: { storeId: storeId.value } })
    if (r.code !== 0) throw new Error(r.message)
    home.value = r.data
    await loadDeliveryLocations()
    if (!loginOpen.value) error.value = ''
  } catch (e) { fail(e) } finally { publicLoading.value = false }
}
function openLogin() {
  error.value = ''
  loginOpen.value = true
  if (!privacyAccepted.value) privacyOpen.value = true
}
async function loadDeliveryLocations() {
  if (!storeId.value) return
  try {
    const r = await http.get<ApiResult<any>>('/v1/customer/public/delivery-locations', { params: { storeId: storeId.value } })
    if (r.code === 0) deliveryLocations.value = { tables: r.data.tables || [], booths: r.data.booths || [] }
  } catch { deliveryLocations.value = { tables: [], booths: [] } }
}
async function loadHome() {
  home.value = await get<any>('/v1/customer/home')
  if (token.value) await loadCurrentSeat()
}
async function loadPackages() { packages.value = await get<any[]>('/v1/customer/packages') }
async function openService() {
  tab.value = 'order'
  try { await Promise.all([loadCatalog(), loadOrders(), loadPackages(), loadAssets()]) } catch (e) { fail(e) }
}
async function refreshService() {
  if (serviceRefreshing.value) return
  serviceRefreshing.value = true
  try {
    await Promise.all([loadHome(), loadCatalog(), loadOrders(), loadPackages(), loadAssets(), loadDeliveryLocations()])
    ok('店内服务已刷新')
  } catch (e) { fail(e) } finally { serviceRefreshing.value = false }
}
function openServicePackage(p: any) { error.value = ''; servicePackageOpen.value = p }

async function loadOnlinePaymentAvailability() {
  if (!token.value) { onlinePayment.value = { enabled:false, provider:null, mock:false }; return }
  try {
    onlinePayment.value = await get<any>('/v1/customer/online-payments/availability')
  } catch {
    onlinePayment.value = { enabled:false, provider:null, mock:false }
  }
}
function stopOnlinePaymentPolling() {
  if (onlinePaymentTimer) { clearInterval(onlinePaymentTimer); onlinePaymentTimer = undefined }
}
async function refreshAfterOnlinePayment() {
  try { await Promise.all([loadHome(), loadAssets(), loadOrders(), loadPackages()]) } catch (e) { fail(e) }
  if (battleOpen.value) await refreshBattle()
}
async function refreshOnlinePaymentStatus(silent = false) {
  const p = onlinePaymentSession.value
  if (!p || onlinePaymentRefreshing.value) return
  onlinePaymentRefreshing.value = true
  try {
    const latest = await get<any>(`/v1/customer/online-payments/${p.id}`)
    onlinePaymentSession.value = latest
    if (latest.status === 'PAID' && latest.fulfillStatus === 'FULFILLED') {
      stopOnlinePaymentPolling()
      await refreshAfterOnlinePayment()
      if (!silent) ok('支付成功，套餐权益已到账')
    } else if (latest.status === 'CLOSED' || latest.status === 'FAILED') {
      stopOnlinePaymentPolling()
    }
  } catch (e) { if (!silent) fail(e) } finally { onlinePaymentRefreshing.value = false }
}
function startOnlinePaymentPolling() {
  stopOnlinePaymentPolling()
  onlinePaymentTimer = setInterval(() => {
    if (document.hidden || !onlinePaymentSession.value) return
    if (['PAID', 'CLOSED', 'FAILED'].includes(onlinePaymentSession.value.status) && onlinePaymentSession.value.fulfillStatus === 'FULFILLED') return
    void refreshOnlinePaymentStatus(true)
  }, 2000)
}
async function startOnlinePackagePayment(p: any = servicePackageOpen.value, context: 'service'|'battle'|'rebuy' = 'service') {
  if (!p || onlinePaymentBusy.value || !onlinePayment.value.enabled) return
  error.value = ''
  onlinePaymentBusy.value = true
  onlinePaymentContext.value = context
  try {
    const res = await http.post<ApiResult<any>>('/v1/customer/online-payments/packages', { packageId: p.id },
      { headers: { 'Idempotency-Key': newUuid() } })
    if (res.code !== 0) throw new Error(res.message)
    onlinePaymentTitle.value = p.name
    onlinePaymentSession.value = res.data
    servicePackageOpen.value = null
    packageCheckout.value = null
    if (res.data.provider !== 'mock' && res.data.payUrl) {
      window.location.assign(res.data.payUrl)
      return
    }
    startOnlinePaymentPolling()
  } catch (e) { fail(e) } finally { onlinePaymentBusy.value = false }
}
async function mockOnlinePayment() {
  const p = onlinePaymentSession.value
  if (!p || p.provider !== 'mock' || onlinePaymentBusy.value) return
  onlinePaymentBusy.value = true
  try {
    const res = await http.post<ApiResult<any>>(`/v1/customer/online-payments/${p.id}/mock-pay`)
    if (res.code !== 0) throw new Error(res.message)
    onlinePaymentSession.value = res.data
    await refreshOnlinePaymentStatus(true)
  } catch (e) { fail(e) } finally { onlinePaymentBusy.value = false }
}
function openOnlinePaymentPayUrl() {
  const url = onlinePaymentSession.value?.payUrl
  if (url) window.location.assign(url)
}
function closeOnlinePayment() {
  stopOnlinePaymentPolling()
  onlinePaymentSession.value = null
  onlinePaymentTitle.value = ''
}
function onlinePaymentStatusText(p: any) {
  if (!p) return ''
  if (p.status === 'CREATED') return '等待支付'
  if (p.status === 'CLOSED') return '支付已关闭'
  if (p.status === 'FAILED') return '支付失败'
  if (p.status === 'PAID' && p.fulfillStatus === 'FULFILLED') return '支付成功，权益已到账'
  if (p.status === 'PAID') return '支付成功，权益发放中'
  return '处理中'
}
function onlinePaymentSuccessHint() {
  if (onlinePaymentContext.value === 'battle') return '游戏卡和酒卡已到账，可继续消耗游戏卡报名。'
  if (onlinePaymentContext.value === 'rebuy') return '游戏卡和酒卡已到账，请刷新当前桌况后继续比赛。'
  return '支付成功，游戏卡和酒卡已到账。'
}
function openPackageCheckout(p: any, origin: 'battle'|'rebuy') {
  error.value = ''
  packageCheckoutOrigin.value = origin
  packageCheckout.value = p
}
function closePackageCheckout() { packageCheckout.value = null }
function choosePosFromCheckout() {
  const p = packageCheckout.value
  if (!p) return
  selectedPackageId.value = p.id
  packageCheckout.value = null
  closePackageMenu()
}
function choosePackageForPos(p: any) {
  selectedPackageId.value = p.id
  closePackageMenu()
}
function selectMenuPackage(p: any) {
  if (onlinePayment.value.enabled) {
    const origin: 'battle'|'rebuy' = rebuyMenuOpen.value ? 'rebuy' : 'battle'
    openPackageCheckout(p, origin)
    closePackageMenu()
    return
  }
  choosePackageForPos(p)
}
async function confirmPackageCheckout() {
  const p = packageCheckout.value
  if (!p) return
  const origin = packageCheckoutOrigin.value
  packageCheckout.value = null
  await startOnlinePackagePayment(p, origin)
}
async function copyServicePackage() {
  const p = servicePackageOpen.value
  if (!p) return
  try {
    await navigator.clipboard.writeText(p.name)
    ok('套餐名称已复制，请向荷官报套餐名称')
  } catch { error.value = '复制失败，请直接向荷官报套餐名称' }
}

async function openPackageMenu() {
  try {
    await Promise.all([loadHome(), loadPackages()])
    packageMenuOpen.value = true
  } catch (e) { fail(e) }
}
async function refreshCards() {
  try {
    const [, , battleRefreshed] = await Promise.all([loadHome(), loadPackages(), refreshBattle()])
    if (battleRefreshed) ok('资产和套餐已刷新')
  } catch(e) { fail(e) }
}
async function joinBattle() {
  if (joining.value || !battleDetail.value?.battle?.id) return
  if (myBattlePlayer.value && myBattlePlayer.value.status !== 5) {
    ok(myBattlePlayer.value.status === 0 ? '你已报名，正在等待落座' : myBattlePlayer.value.status === 1 ? '你已落座，无需重复报名' : '当前参赛状态不能重复报名')
    return
  }
  if (!battleDetail.value.battle.gameCard) { error.value = '本场尚未配置游戏卡报名'; return }
  joining.value = true
  try {
    const entryQty = Number(battleDetail.value.battle.gameCard.entryQty || 0)
    if ((battleDetail.value.battle.entryCardBalance || 0) < entryQty) {
      // POS 收款后资产可能刚入账，先拉取服务端最新余额，避免按钮因旧数据被禁用/误报。
      const latest = await get<any>(`/v1/customer/battles/${battleDetail.value.battle.id}`)
      battleDetail.value = latest
      await loadHome()
      if ((battleDetail.value.battle.entryCardBalance || 0) < entryQty) {
        error.value = `游戏卡不足：需要 ${entryQty} 张，可用 ${battleDetail.value.battle.entryCardBalance || 0} 张。若刚到账，请点击“已付款？刷新资产”后再试。`
        return
      }
    }
    battleDetail.value = await post<any>(`/v1/customer/battles/${battleDetail.value.battle.id}/join`)
    await loadHome()
    const intent = seatIntent.value
    if (intent && intent.battleId === battleDetail.value.battle.id) {
      if (battleDetail.value.players?.some((p:any)=>p.isMe && p.status===1 && p.tableId===intent.tableId && p.seatNo===intent.seatNo)) {
        seatResult.value = null
        await loadBattleRooms(intent.battleId, intent.tableId)
        ok(`${intent.seatNo} 号座报名成功，游戏卡已扣除`)
        return
      }
      await querySeat(intent.roomId, intent.seatNo)
      if (seatResult.value?.found && !seatResult.value.occupied && seatResult.value.myPlayer?.status === 0) {
        const seated = await confirmSeat()
        if (seated) {
          await loadBattleRooms(intent.battleId, intent.tableId)
          ok(`${intent.seatNo} 号座已确认，荷官端可看到你的座位`)
        } else {
          ok('游戏卡报名成功，请确认座位')
        }
      } else {
        ok('游戏卡报名成功，请确认所选座位')
      }
    } else {
      ok('游戏卡报名成功')
    }
  } catch (e) { fail(e) } finally { joining.value = false }
}
async function loadRankings() { rankings.value = await get<any[]>(`/v1/customer/rankings?type=${rankingType.value}&period=${rankingPeriod.value}`) }
async function loadRank() { rankData.value = await get<any>('/v1/customer/rank') }
function assetMissing(e: unknown) {
  const x:any = e
  return String(x?.message || '').includes('资产尚未开通') || x?.status === 404
}
async function loadOrders() {
  try { const r = await get<any>('/v1/customer/orders?page=1&pageSize=30'); orders.value = r.rows || [] }
  catch (e) { if (assetMissing(e)) { orders.value = []; assetNotOpened.value = true; return } throw e }
}
async function loadCatalog() { catalog.value = await get<any>('/v1/catalog/public') }
async function loadAssets() {
  try {
    const r = await get<any>('/v1/customer/profile')
    if (r.customer) me.value = { ...me.value, ...r.customer }
    if (!r.player || !r.player.sid) {
      assetNotOpened.value = true; assets.value = {}; debts.value = []; gifts.value = []; walletLogs.value = []; journey.value = []
      return
    }
    assetNotOpened.value = false
    assets.value = r.assets || {}
    const d = await get<any[]>('/v1/customer/debts')
    debts.value = d || []
    gifts.value = await get<any[]>('/v1/customer/gifts')
    await loadWalletLogs()
    cardHistoryRefresh.value++
    journey.value = await get<any[]>('/v1/customer/journey')
  } catch (e) {
    if (assetMissing(e)) {
      assetNotOpened.value = true; assets.value = {}; debts.value = []; gifts.value = []; walletLogs.value = []; journey.value = []
      return
    }
    throw e
  }
}
async function loadWalletLogs() { const r = await get<any>('/v1/customer/assets/logs?type=wallet&page=1&pageSize=20'); walletLogs.value = r.rows || [] }
async function loadProfilePage() { try { await Promise.all([loadAssets(), loadOrders(), loadRank()]) } catch (e) { fail(e) } }
function openSetPassword() {
  passwordWasSet.value = Boolean(me.value?.passwordSet)
  newPassword.value = ''; newPasswordConfirm.value = ''; passwordError.value = ''
  passwordSuccess.value = false
  passwordOpen.value = true
}
function closePasswordModal() {
  if (passwordSaving.value) return
  passwordOpen.value = false
  passwordSuccess.value = false
}
function finishPasswordSuccess() {
  const message = passwordWasSet.value ? '登录密码修改成功' : '登录密码设置成功'
  closePasswordModal()
  ok(message)
}
async function submitSetPassword() {
  if (passwordSaving.value) return
  passwordError.value = ''
  if (!validPassword(newPassword.value)) { passwordError.value = PASSWORD_RULE; return }
  if (newPassword.value !== newPasswordConfirm.value) { passwordError.value = '两次输入的密码不一致'; return }
  passwordSaving.value = true
  try {
    ensureOnline()
    await customerSetPassword(newPassword.value)
    try { me.value = await customerMe() } catch { if (me.value) me.value = { ...me.value, passwordSet: true } }
    newPassword.value = ''; newPasswordConfirm.value = ''
    passwordError.value = ''
    passwordSuccess.value = true
  } catch (e) { passwordError.value = e instanceof Error ? e.message : '设置密码失败' } finally { passwordSaving.value = false }
}
async function changeRanking(t: 'rank' | 'card') { rankingType.value = t; try { await loadRankings() } catch (e) { fail(e) } }
async function changePeriod(p: 'all' | 'week' | 'month') { rankingPeriod.value = p; try { await loadRankings() } catch (e) { fail(e) } }
function openFirstBattle() { if (home.value.battles?.length) { openBattle(home.value.battles[0]); return } noBattleRefreshed.value=false; noBattleOpen.value=true }
function closeNoBattle(){ noBattleOpen.value=false; noBattleRefreshed.value=false }
async function refreshNoBattle(){
  if(noBattleRefreshing.value) return
  noBattleRefreshing.value=true; noBattleRefreshed.value=false
  try {
    if(token.value) await loadHome(); else await loadPublicHome()
    if(home.value.battles?.length){ noBattleOpen.value=false; noBattleRefreshed.value=false; openBattle(home.value.battles[0]); return }
    noBattleRefreshed.value=true
  } catch(e){ fail(e) } finally { noBattleRefreshing.value=false }
}
function battleRoute() {
  if (location.hash === '#/battles') return { battlesPage: true, battleId: null, tableId: null }
  const match = location.hash.match(/^#\/battle\/(\d+)(?:\/table\/(\d+))?$/)
  return match ? { battleId: Number(match[1]), tableId: match[2] ? Number(match[2]) : null } : null
}
async function showBattle(id: number, tableId: number | null = null) {
  const detail = await get<any>(`/v1/customer/battles/${id}`)
  battleDetail.value = detail
  if (!packages.value.some((p:any) => p.id === selectedPackageId.value && p.gameCardItemId === detail.battle.gameCard?.itemId)) selectedPackageId.value = 0
  activeTableId.value = detail.tables?.some((t: any) => t.id === tableId) ? tableId : (detail.tables?.[0]?.id ?? null)
  battleOpen.value = true
}
async function syncBattleRoute(): Promise<boolean> {
  const route: any = battleRoute()
  if (!route) { battleOpen.value = false; battleDetail.value = null; return true }
  if (route.battlesPage || !route.battleId) { await openBattlesPage(); return true }
  try {
    battleOpen.value = true
    await loadBattleRooms(route.battleId, route.tableId)
    return true
  } catch (e) { battleOpen.value = false; battleDetail.value = null; fail(e); return false }
}
async function loadBattleRooms(preferBattleId?: number | null, preferTableId?: number | null) {
  if (!storeId.value) return
  battleRoomsLoading.value = true
  try {
    const r: any = await get<any>(`/v1/customer/public/battle-rooms?storeId=${storeId.value}`)
    battleRooms.value = r.rooms || []
    let room = battleRooms.value.find((x: any) => preferBattleId && preferTableId && x.battleId === preferBattleId && x.tableId === preferTableId)
      || battleRooms.value.find((x: any) => preferBattleId && x.battleId === preferBattleId)
      || battleRooms.value.find((x: any) => x.roomId === activeRoomId.value)
      || battleRooms.value.find((x: any) => x.status === 'ACTIVE')
      || battleRooms.value[0]
    if (room) {
      activeRoomId.value = room.roomId
      if (room.battleId && token.value) await showBattle(room.battleId, preferTableId || room.tableId)
      else { battleDetail.value = null; activeTableId.value = 0 }
    }
  } catch (e) { fail(e) } finally { battleRoomsLoading.value = false }
}
async function selectBattleRoom(room: any) {
  battleStatusOpen.value = false
  activeRoomId.value = room.roomId
  if (room.battleId) {
    try {
      await showBattle(room.battleId, room.tableId)
      history.replaceState(history.state, '', `${location.pathname}?storeId=${storeId.value}#/battle/${room.battleId}/table/${room.tableId}`)
    } catch (e) { fail(e) }
  } else {
    battleDetail.value = null; activeTableId.value = 0
    history.replaceState(history.state, '', `${location.pathname}?storeId=${storeId.value}#/battle/${room.roomId}`)
  }
}
function roomSeat(seatNo: number) {
  return (activeRoom.value?.seats || []).find((s: any) => s.seatNo === seatNo)
}
function seatStyle(n: number) {
  const count = activeRoom.value?.seatCount || 9
  const positions = count === 10 ? seatPositions10 : (count === 6 ? seatPositions6 : seatPositions9)
  return positions[(n - 1) % positions.length]
}
function isMySeat(n: number) { return myBattlePlayer.value?.tableId === activeRoom.value?.tableId && myBattlePlayer.value?.seatNo === n }
function roomStatusText(room: any) {
  if (!room || room.status !== 'ACTIVE') return '空闲'
  return room.battleStatus === 0 ? '等待开赛' : room.battleStatus === 1 ? '开放落座' : room.battleStatus === 2 ? '进行中' : '已结束'
}
function seatLabel(seat: any) {
  if (!seat || seat.status === 'EMPTY') return '空座'
  return seat.playerName || '已入座'
}
async function goHome() {
  packageMenuOpen.value = false
  battleStatusOpen.value = false
  battleOpen.value = false; battleDetail.value = null; activeRoomId.value = 0
  const homePath = location.pathname.replace(/\/battles\/?$/, '') || '/'
  history.replaceState(null, '', `${homePath}?storeId=${storeId.value}`)
  if (token.value) { tab.value = 'home'; await loadHome().catch(fail) } else await loadPublicHome().catch(fail)
}
async function battlePrimary() {
  if (!activeRoom.value?.battleId) { await goHome(); return }
  if (!token.value) { await loginFromBattle(); return }
  if (!battleDetail.value || battleDetail.value.battle?.id !== activeRoom.value.battleId) {
    try { await showBattle(activeRoom.value.battleId, activeRoom.value.tableId) } catch (e) { fail(e) }
    return
  }
  if (myBattlePlayer.value?.seatNo) {
    battleStatusOpen.value = true
    return
  }
  await openManualSeat(activeRoomId.value)
}
async function loginFromBattle() { await goHome(); openLogin() }
async function openBattlesPage() {
  battleOpen.value = true
  await loadBattleRooms()
}
function isBattlesPath() { return /\/battles\/?$/.test(location.pathname) }
async function openBattle(b: any) {
  try {
    battleOpen.value = true
    await loadBattleRooms(b.id)
    history.pushState({ battlePage: true }, '', `${location.pathname}?storeId=${storeId.value}#/battle/${b.id}`)
  } catch (e) { fail(e) }
}
function selectBattleTable(id: number) {
  activeTableId.value = id
  history.replaceState(history.state, '', `${location.pathname}?storeId=${storeId.value}#/battle/${battleDetail.value.battle.id}/table/${id}`)
}
function closeBattle() {
  battleStatusOpen.value = false
  if (history.state?.battlePage) history.back()
  else {
    const homePath = location.pathname.replace(/\/battles\/?$/, '') || '/'
  history.replaceState(null, '', `${homePath}?storeId=${storeId.value}`)
    battleOpen.value = false; battleDetail.value = null
  }
}
async function refreshBattle(): Promise<boolean> {
  try {
    await loadBattleRooms(battleDetail.value?.battle?.id || activeRoom.value?.battleId || 0, activeTableId.value)
    await loadCurrentSeat()
    if (token.value) await loadHome()
    return true
  } catch (e) { fail(e); return false }
}
async function querySeat(roomId: number, seatNo: number, targetStoreId = storeId.value): Promise<boolean> {
  try {
    seatIntent.value = null; seatResult.value = null
    error.value = ''
    if (targetStoreId !== storeId.value) { error.value = '二维码属于其他门店，请先切换门店'; return false }
    if (token.value) await loadCurrentSeat()
    const r: any = await get<any>(`/v1/customer/seat?roomId=${roomId}&seatNo=${seatNo}`)
    const detail = r.found ? await get<any>(`/v1/customer/battles/${r.battleId}`) : null
    seatIntent.value = r.found ? { storeId: targetStoreId, battleId: r.battleId, tableId: r.tableId, roomId, seatNo } : null
    seatResult.value = { ...r, roomId, seatNo, gameCardItemId: detail?.battle?.gameCard?.itemId,
      myPlayer: detail?.players?.find((p:any) => p.isMe) }
    if (!packages.value.some((p:any) => p.id === selectedPackageId.value && p.gameCardItemId === seatResult.value.gameCardItemId)) selectedPackageId.value = 0
    if (!r.found) error.value = r.moveHint || '未找到当前门店可落座的比赛'
    return true
  } catch (e) { fail(e); return false }
}
const seatResultIsCurrent = computed(() => !!seatResult.value && !!currentSeat.value
  && currentSeat.value.battleId === seatResult.value.battleId
  && currentSeat.value.tableId === seatResult.value.tableId
  && currentSeat.value.seatNo === seatResult.value.seatNo)
async function confirmLateSeat() {
  const intent = seatIntent.value
  const offer = seatResult.value?.lateOffer
  if (!intent || !offer || seating.value || intent.storeId !== storeId.value) return
  seating.value = true
  error.value = ''
  try {
    await post('/v1/customer/battles/' + intent.battleId + '/late-join',
      { roomId:intent.roomId, tableId:intent.tableId, seatNo:intent.seatNo, offer })
    seatResult.value = null
    await loadBattleRooms(intent.battleId, intent.tableId)
    await loadCurrentSeat()
    history.pushState({ battlePage:true }, '', location.pathname + '?storeId=' + storeId.value + '#/battle/' + intent.battleId + '/table/' + intent.tableId)
    ok(intent.seatNo + ' 号座补位成功，请联系荷官领取 ' + offer.chips + ' 筹码')
  } catch (e) {
    fail(e)
    const message = error.value
    await querySeat(intent.roomId, intent.seatNo)
    error.value = message
  } finally { seating.value = false }
}
async function openSeatBattle() {
  const intent = seatIntent.value
  if (!intent || seating.value) return
  seating.value = true
  try {
    const alreadySeated = currentSeat.value?.battleId === intent.battleId
      && currentSeat.value?.tableId === intent.tableId && currentSeat.value?.seatNo === intent.seatNo
    const moving = currentSeat.value?.status === 1 && intent.battleId === currentSeat.value?.battleId
      && seatResult.value?.moveAllowed
    if (currentSeat.value?.status === 1 && !alreadySeated && !moving) {
      error.value = '你正在其他座位游戏中，不能更换座位'
      return
    }
    const targetTableId = intent.tableId
    const targetSeatNo = intent.seatNo
    if (!alreadySeated) {
      await post<any>(`/v1/customer/battles/${intent.battleId}/reserve-seat`,
        { roomId:intent.roomId, tableId:intent.tableId, seatNo:intent.seatNo })
    }
    seatResult.value = null
    await loadBattleRooms(intent.battleId, targetTableId)
    await loadCurrentSeat()
    history.pushState({ battlePage:true }, '', `${location.pathname}?storeId=${storeId.value}#/battle/${intent.battleId}/table/${targetTableId}`)
    ok(alreadySeated ? `已进入 ${targetSeatNo} 号座` : moving ? `已迁至 ${intent.seatNo} 号座` : `${intent.seatNo} 号座已为你保留，待付游戏卡`)
  } catch (e) { fail(e) } finally { seating.value = false }
}
async function confirmSeat(): Promise<boolean> {
  const intent = seatIntent.value
  if (seating.value || !intent || intent.storeId !== storeId.value || !seatResult.value?.found ||
      intent.battleId !== seatResult.value.battleId || intent.tableId !== seatResult.value.tableId ||
      intent.roomId !== seatResult.value.roomId || intent.seatNo !== seatResult.value.seatNo) return false
  seating.value = true
  try {
    battleDetail.value = await post<any>(`/v1/customer/battles/${intent.battleId}/seat`,
      { roomId: intent.roomId, tableId: intent.tableId, seatNo: intent.seatNo })
    activeTableId.value = intent.tableId
    seatResult.value = null
    await loadHome()
    ok(`${intent.seatNo} 号座已确认`)
    return true
  } catch (e) { fail(e); const reason = error.value; await querySeat(intent.roomId, intent.seatNo); error.value = reason; return false } finally { seating.value = false }
}
async function chooseRoomSeat(seatNo: number) {
  const room = activeRoom.value
  if (!room || room.status !== 'ACTIVE') return
  if (!token.value) { await loginFromBattle(); return }
  if (myBattlePlayer.value?.status === 1 && myBattlePlayer.value?.seatNo) {
    if (isMySeat(seatNo)) battleStatusOpen.value = true
    else await querySeat(room.roomId, seatNo)
    return
  }
  if (myBattlePlayer.value?.status === 5 && isMySeat(seatNo)) { battleStatusOpen.value = true; return }
  if (roomSeat(seatNo)?.status !== 'EMPTY') { error.value = '该座位已被占用，请选择空座'; return }
  error.value = ''
  const queried = await querySeat(room.roomId, seatNo)
  if (queried && seatResult.value?.found && seatResult.value.battleId !== room.battleId) {
    seatResult.value = null; seatIntent.value = null
    error.value = '牌桌比赛已变化，请刷新桌况后重试'
  }
}
const manualRoomData = computed(() => manualRooms.value.find((r:any) => r.roomId === manualRoom.value) || null)
const manualSeats = computed(() => manualRoomData.value?.seats || [])
const manualMyPlayer = computed(() => (manualDetail.value?.players || []).find((p:any) => p.isMe))
function manualMine(seat:any) {
  return manualMyPlayer.value?.tableId === manualRoomData.value?.tableId && manualMyPlayer.value?.seatNo === seat?.seatNo
}
function manualOccupiedByOther(seat:any) {
  return seat?.status !== 'EMPTY' && !manualMine(seat)
}
function manualSeatText(seat:any) {
  if (seat?.status === 'EMPTY') return `${seat?.seatNo} 号座 · 空座`
  if (manualMine(seat)) return `${seat.seatNo} 号座 · 我的座位`
  return `${seat.seatNo} 号座 · 已占用${seat.playerName ? ' · ' + seat.playerName : ''}`
}
function manualRoomText(room:any) {
  return room?.status === 'ACTIVE' ? `${room.roomName} · 有赛 · 空${room.emptySeats}位` : `${room.roomName} · 空闲（暂无比赛）`
}
async function loadManualDetail() {
  manualDetail.value = null
  const room = manualRoomData.value
  if (!room?.battleId) return
  try { manualDetail.value = await get<any>(`/v1/customer/battles/${room.battleId}`) } catch { manualDetail.value = null }
}
async function openManualSeat(roomId: number) {
  manualRoom.value = 0; manualSeatNo.value = 0; manualSeatError.value = ''
  manualRooms.value = []; manualDetail.value = null; manualSeatOpen.value = true; manualLoading.value = true
  try {
    const r: any = await get<any>(`/v1/customer/public/battle-rooms?storeId=${storeId.value}`)
    manualRooms.value = (r.rooms || []).filter((room:any) => room.roomId === roomId && room.battleId === activeRoom.value?.battleId)
    const preferred = manualRooms.value.find((x:any) => x.status === 'ACTIVE') || manualRooms.value[0]
    if (preferred) {
      manualRoom.value = preferred.roomId
      if (preferred.status === 'ACTIVE') await loadManualDetail()
    } else manualSeatError.value = '当前牌桌不可选座，请刷新桌况后重试'
  } catch (e) { manualSeatError.value = (e as any)?.message || '桌位加载失败，请稍后重试' }
  finally { manualLoading.value = false }
}
async function submitManualSeat() {
  const room = manualRoomData.value
  const seat = manualSeats.value.find((s:any) => s.seatNo === Number(manualSeatNo.value))
  if (!room || room.status !== 'ACTIVE') { manualSeatError.value='请选择有比赛的牌桌'; return }
  if (!seat || manualOccupiedByOther(seat)) { manualSeatError.value='请选择空闲座位'; return }
  manualSeatError.value = ''; error.value = ''
  const queried = await querySeat(Number(manualRoom.value), Number(manualSeatNo.value))
  if (queried && seatResult.value?.found && seatResult.value.battleId === room.battleId) manualSeatOpen.value=false
  else if (queried) {
    manualSeatError.value = seatResult.value?.found ? '牌桌比赛已变化，请刷新桌况后重试' : '该座位当前不可用，请刷新桌况后重试'
    seatResult.value = null; seatIntent.value = null
  }
}
function addCart(item: any, sku: any) {
  if (!sku || !sku.drinkCardItemId || !Number(sku.unitsPrice)) { error.value = '该规格尚未配置酒卡价格，请联系门店'; return }
  if (cart.value.some(x => x.drinkCardItemId !== sku.drinkCardItemId)) { error.value = '不同酒卡请分单结算'; return }
  const key = `${item.id}:${sku.id}`
  const exists = cart.value.find(x => x.key === key)
  if (exists) exists.quantity = Math.min(99, exists.quantity + 1)
  else cart.value.push({ key, itemId: item.id, skuId: sku.id, name: item.name, spec: specText(sku), units: Number(sku.unitsPrice), drinkCardItemId: sku.drinkCardItemId, quantity: 1 })
  orderKey.value = ''
  ok('已加入酒卡点单')
}
function changeCartQuantity(x: any, delta: number) {
  x.quantity = Math.max(0, Math.min(99, x.quantity + delta))
  if (!x.quantity) cart.value = cart.value.filter(v => v.key !== x.key)
  orderKey.value = ''
}
function removeCart(i: number) { cart.value.splice(i, 1); orderKey.value = '' }
async function submitOrder() {
  if (submittingOrder.value) return
  if (!cart.value.length) { error.value = '购物车为空'; return }
  submittingOrder.value = true; error.value = ''
  try {
    ensureOnline()
    await loadCurrentSeat()
    if (!activeDeliveryPosition.value.trim()) { error.value = '请选择送达位置'; return }
    await loadAssets()
    if (cartTotalUnits.value > Number(myAssets.value.drinkCardUnits || 0)) {
      drinkCardShortageOpen.value = true
      return
    }
    if (!orderKey.value) orderKey.value = newUuid()
    const body = { items: cart.value.map(x => ({ itemId: x.itemId, skuId: x.skuId, quantity: x.quantity })),
      deliveryType: boundBooth.value?.storeId === storeId.value ? `BOOTH:${boundBooth.value.id}` : undefined,
      deliveryPosition: activeDeliveryPosition.value.trim(), remark: orderRemark.value.trim() }
    const res = await http.post<ApiResult<any>>('/v1/customer/orders', body, { headers: { 'Idempotency-Key': orderKey.value } })
    if (res.code !== 0) throw new Error(res.message)
    cart.value = []; orderKey.value = ''; orderRemark.value = ''; cartOpen.value = false
    await Promise.all([loadOrders(), loadAssets(), loadHome()]); tab.value = 'order'; ok(`已核销 ${cardUnits(res.data.order.drinkCardUnits)}，等待荷官交付`)
  } catch (e) {
    const message = (e as any)?.response?.data?.message || (e instanceof Error ? e.message : '')
    if (String(message).includes('券卡余额不足')) {
      drinkCardShortageOpen.value = true
      await loadAssets().catch(() => {})
    } else fail(e)
  } finally { submittingOrder.value = false }
}
async function refreshOrderState() {
  try { await Promise.all([loadOrders(), loadAssets(), loadHome()]); ok('订单与酒卡余额已刷新') } catch (e) { fail(e) }
}
function openProfile() {
  profileName.value = me.value?.nickname || '顾客'
  profileAvatarUrl.value = me.value?.avatarUrl || ''
  profileAvatarPreview.value = me.value?.avatarUrl || '/default-avatar.svg'
  profileError.value = ''; profileOpen.value = true
}
function closeProfile() { if (!profileSaving.value && !cropUploading.value) profileOpen.value = false }
async function submitProfile() {
  const nickname = profileName.value.trim()
  if (profileSaving.value) return
  if (!nickname) { profileError.value = '请输入昵称'; return }
  if (nickname.length > 20) { profileError.value = '昵称不能超过 20 个字符'; return }
  profileSaving.value = true; profileError.value = ''
  try {
    ensureOnline()
    const result = await http.patch<ApiResult<any>>('/v1/customer/profile', { nickname, avatarUrl: profileAvatarUrl.value || null })
    if (result.code !== 0) throw new Error(result.message)
    profileOpen.value = false
    await loadAssets()
    ok('头像与昵称已更新')
  } catch (e) {
    profileError.value = (e as any)?.response?.data?.message || (e as any)?.message || '资料更新失败'
  } finally { profileSaving.value = false }
}
async function toggleProfileSection(section: 'logs' | 'orders' | 'gifts' | 'settings') {
  if (profileSection.value === section) { profileSection.value = null; return }
  profileSection.value = section
  try {
    if (section === 'orders') await loadOrders()
    else if (section === 'logs' || section === 'gifts') await loadAssets()
  } catch (e) { fail(e) }
}
function openProfilePage() {
  tab.value = 'profile'; profileSection.value = null
  loadProfilePage()
}
function formatDateTime(value: unknown) { return value ? String(value).replace('T', ' ').slice(0, 16) : '—' }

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
    if (await boot()) ok('网络已恢复，已刷新服务端权威状态；可用原操作安全重试')
    else notice.value = ''
  } catch (e) { notice.value = ''; fail(e) } finally { reconnecting = false }
}
async function refreshBattleCardBalance() {
  if (!token.value || !battleOpen.value || !battleDetail.value?.battle?.id) return
  const id = battleDetail.value.battle.id
  try {
    const latest = await get<any>(`/v1/customer/battles/${id}`)
    if (battleDetail.value?.battle?.id === id) {
      battleDetail.value = latest
    }
  } catch { /* Keep current battle snapshot; the explicit refresh button remains available. */ }
}
onMounted(async () => {
  seatClockTimer = setInterval(() => { seatClock.value = Date.now() }, 1000)
  currentSeatTimer = setInterval(() => {
    if (!token.value || document.hidden) return
    const pendingSeat = currentSeat.value?.status === 5 ? { ...currentSeat.value } : null
    loadCurrentSeat().then(async () => {
      await refreshBattleCardBalance()
      if (pendingSeat && !currentSeat.value) {
        let reason: 'DEALER_CANCELLED' | 'EXPIRED' = 'EXPIRED'
        try {
          const detail = await get<any>(`/v1/customer/battles/${pendingSeat.battleId}`)
          if (detail.players?.some((p: any) => p.isMe && p.status === 4 && p.ticketStatus === 'DEALER_CANCELLED')) reason = 'DEALER_CANCELLED'
        } catch { /* 座位已释放，仍提示顾客重新确认。 */ }
        if (battleOpen.value) await loadBattleRooms(pendingSeat.battleId, activeTableId.value).catch(() => {})
        seatRemovalNotice.value = reason
      }
    }).catch(() => {})
  }, 10000)
  window.addEventListener('popstate', syncBattleRoute)
  window.addEventListener('hashchange', syncBattleRoute)
  window.addEventListener('offline', handleOffline)
  window.addEventListener('online', handleOnline)
  try {
    // The 30-day refresh cookie lets a QR scan in a new tab/browser session
    // reuse the customer login without sending another SMS.
    if (!token.value) {
      try {
        const restored = await customerRefresh()
        token.value = sessionStorage.getItem('somtop.accessToken') || ''
      } catch { /* no valid refresh cookie: show the public page/login */ }
    }
    const scanSession = await reconcileScannedStoreSession()
    await loadStores()
    if (token.value) {
      await boot()
    } else {
      if (!sourceStoreId && !localStorage.getItem('somtop.customer.storeId') && stores.value.length > 1) {
        storeModal.value = true
      }
      await loadPublicHome()
      await openScannedBooth()
      if (scanSession === 'logged_out') openLogin()
    }
    if (isBattlesPath()) await openBattlesPage()
  } catch (e) { fail(e) }
})
onBeforeUnmount(() => {
  if (regAvatarPreview.value.startsWith('blob:')) URL.revokeObjectURL(regAvatarPreview.value)
  stopOnlinePaymentPolling()
  if (seatClockTimer) clearInterval(seatClockTimer)
  if (currentSeatTimer) clearInterval(currentSeatTimer)
  if (smsTimer) clearInterval(smsTimer)
  window.removeEventListener('popstate', syncBattleRoute)
  window.removeEventListener('hashchange', syncBattleRoute)
  window.removeEventListener('offline', handleOffline)
  window.removeEventListener('online', handleOnline)
})
</script>

<template>
    <section v-if="battleOpen" class="battle-page" aria-label="比赛桌况">
      <div class="battle-shell">
        <div class="battle-toolbar">
          <div class="battle-toolbar-meta">
            <div class="battle-toolbar-title"><b>{{ activeRoom?.roomName || '牌桌' }}</b><strong>{{ activeRoom?.battleName || '暂无比赛' }}</strong><span class="battle-state">{{ roomStatusText(activeRoom) }}</span></div>
            <div class="battle-toolbar-stats"><span v-if="activeRoom?.status==='ACTIVE'">参赛 {{ activeRoom?.playerCount || 0 }} 人</span><span v-else>请等待店员组织比赛</span><span>游戏卡 {{ myAssets.gameCardQty ?? 0 }} 张 · 酒卡 {{ ((myAssets.drinkCardUnits || 0) / 1000).toFixed(1) }} 张</span></div>
          </div>
          <button class="battle-icon-btn" aria-label="刷新桌况" :disabled="battleRoomsLoading" @click="refreshBattle">↻</button>
          <button v-if="!myBattlePlayer?.seatNo && activeRoom?.status==='ACTIVE'" class="battle-icon-btn" style="width:auto;min-width:70px;padding:0 8px;font-size:12px;white-space:nowrap" @click="token ? openManualSeat(activeRoomId) : loginFromBattle()">选座位</button>
        </div>

        <div v-if="battleRooms.length" class="battle-room-tabs">
          <button v-for="room in battleRooms" :key="room.roomId" class="battle-room-tab" :class="{on:room.roomId===activeRoomId}" @click="selectBattleRoom(room)">
            <b>{{ room.roomName }}</b>
            <span v-if="room.status==='ACTIVE'" class="room-active">有赛<small>空{{ room.emptySeats }}位</small></span>
            <span v-else class="room-idle">空闲</span>
          </button>
        </div>

        <div class="battle-seat-stage" :class="{idle:activeRoom?.status!=='ACTIVE', ten:activeRoom?.seatCount===10}">
          <div class="battle-table-bg"><span class="battle-table-logo">ST</span></div>
          <div class="battle-dealer">DEALER</div>
          <button v-for="n in (activeRoom?.seatCount || 9)" :key="n" class="battle-seat" :class="{busy:roomSeat(n)?.status==='OCCUPIED',pending:roomSeat(n)?.status==='PENDING',playing:roomSeat(n)?.status==='OCCUPIED' && activeRoom?.battleStatus!==3,me:isMySeat(n)}" :style="seatStyle(n)" @click="chooseRoomSeat(n)">
            <span class="battle-seat-no">{{ n }}</span>
            <span class="battle-seat-avatar"><img v-if="roomSeat(n)?.avatarUrl" :src="roomSeat(n).avatarUrl" alt="" /><span v-else class="battle-seat-chair">▣</span></span>
            <span v-if="roomSeat(n)?.status==='PENDING'" class="battle-seat-pending-dot" title="待付游戏卡" aria-label="待付游戏卡"></span>
            <span v-else-if="roomSeat(n)?.status==='OCCUPIED' && activeRoom?.battleStatus!==3" class="battle-seat-playing-dot" title="游戏中" aria-label="游戏中"></span>
            <span class="battle-seat-name">{{ seatLabel(roomSeat(n)) }}</span>
            <small v-if="roomSeat(n)?.status==='OCCUPIED' && activeRoom?.battleStatus!==3" class="battle-seat-playing-text">游戏中</small>
          </button>
          <div v-if="activeRoom?.status!=='ACTIVE'" class="battle-idle-hint">暂无比赛<br/><small>请等待店员组织比赛</small></div>
        </div>

      </div>
      <div class="battle-actions">
        <button class="battle-action-secondary" @click="goHome">去首页</button>
        <button v-if="activeRoom?.status==='ACTIVE'" class="battle-action-primary" :disabled="joining" @click="battlePrimary">{{ myBattlePlayer?.status===5 ? '待付游戏卡 · 查看状态' : myBattlePlayer?.seatNo ? '查看我的现场状态' : (joining ? '报名中…' : '选择座位并报名') }}</button>
      </div>
    </section>

    <div v-if="battleOpen && battleStatusOpen && battleDetail" class="c-modal-bg" @click.self="battleStatusOpen=false"><div class="c-modal battle-status-modal">
      <div class="c-row"><h3>比赛与现场状态</h3><button class="st-btn ghost sm" @click="battleStatusOpen=false">关闭</button></div>
        <div v-if="activeRoom?.status==='ACTIVE' && battleDetail" class="battle-detail-card">
          <div class="battle-detail-head"><div><b>{{ battleDetail.battle?.name }}</b><p>{{ currentStore.name }} · {{ battleStatus(battleDetail.battle?.status) }} · {{ battleDetail.players?.length || 0 }} 人</p></div><span class="tag gold">{{ myBattleStatus }}</span></div>
          <p v-if="battleDetail.battle?.gameCard" class="battle-muted">游戏卡：报名 {{ battleDetail.battle.gameCard.entryQty }} 张 · Rebuy {{ battleDetail.battle.gameCard.rebuyQty }} 张 · Add-on {{ battleDetail.battle.gameCard.addOnQty }} 张</p>
          <div v-if="myBattlePlayer" class="battle-live-state">
            <div class="c-row"><b>我的现场状态</b><span v-if="myBattlePlayer.status===5" class="tag seat-pending-tag">待付游戏卡</span><span v-else class="tag gold">筹码 {{ myBattlePlayer.chips || 0 }}</span></div>
            <p v-if="myBattlePlayer.status===5" class="battle-muted">座位保留倒计时 {{ seatCountdown }}；超时未报名将自动释放。</p>
            <p class="battle-muted">可用游戏卡 {{ battleDetail.battle.entryCardBalance || 0 }} 张 · Rebuy {{ myBattlePlayer.rebuyCount || 0 }} 次 · Add-on {{ myBattlePlayer.addOnCount || 0 }} 次</p>
            <p v-if="myBattlePlayer.seatNo" class="battle-muted">当前座位：{{ myBattleSeatTable?.tableName || activeRoom?.roomName }} {{ myBattlePlayer.seatNo }} 号座</p>
          </div>
          <div v-if="!myBattlePlayer || myBattlePlayer.status===5" class="battle-package">
            <p class="battle-muted">{{ myBattlePlayer?.status===5 ? '座位已保留，待消耗游戏卡完成报名。' : (onlinePayment.enabled ? '已有游戏卡可直接报名；余额不足可在套餐菜单在线购买。' : '已有游戏卡可直接报名；余额不足时请联系荷官。') }}</p>
            <p class="battle-muted">我的卡：游戏卡 {{ myAssets.gameCardQty ?? 0 }} 张 · 酒卡 {{ ((myAssets.drinkCardUnits || 0) / 1000).toFixed(1) }} 张</p>
            <button type="button" class="battle-menu-button" @click="openPackageMenu">选择查看菜单 <span>›</span></button>
            <p class="battle-muted">{{ selectedBattlePackage ? `已选择「${selectedBattlePackage.name}」，${onlinePayment.enabled ? '可到店由荷官 POS 收款，也可点菜单在线支付。' : '请向荷官报套餐名称并由荷官 POS 收款。'}` : (onlinePayment.enabled ? '想购买游戏卡时，点开菜单选择套餐，可在线支付，也可到店由荷官 POS 收款。' : '想购买游戏卡时，点开菜单选套餐，再向荷官报套餐名称。') }}</p>
            <p class="battle-muted">本场可用游戏卡 {{ battleDetail.battle.entryCardBalance || 0 }} 张 · 报名需 {{ battleDetail.battle.gameCard?.entryQty || 0 }} 张</p>
            <div class="battle-links"><button class="battle-link-btn" @click="refreshCards">已付款？刷新资产</button><button class="battle-link-btn" :disabled="joining || !battleDetail.battle.gameCard" @click="joinBattle">{{ joining ? '报名中…' : '消耗游戏卡报名' }}</button></div>
          </div>
          <div v-if="playingSeat && battleDetail.battle.id === currentSeat?.battleId" class="battle-package">
            <button type="button" class="battle-menu-button" @click="openRebuyMenu">查看套餐菜单 <span>›</span></button>
            <p v-if="selectedBattlePackage" class="battle-muted">已选「{{ selectedBattlePackage.name }}」，{{ onlinePayment.enabled ? '可到店由荷官 POS 收款，也可点菜单在线支付。' : '请向荷官报套餐名称。' }}</p>
          </div>
          <div v-if="myBattlePlayer" class="battle-logs"><div class="c-row"><b>本场卡与奖励流水</b><button class="privacy-link" @click="refreshBattle">刷新</button></div><div class="c-row battle-log" v-for="l in battleDetail.myItemLogs || []" :key="l.id"><span>{{ battleLogType(l.bizType) }} · {{ l.itemName }}</span><b>{{ battleLogQty(l) }}</b></div><div v-if="!(battleDetail.myItemLogs || []).length" class="c-empty">暂无流水</div></div>
        </div>
    </div></div>

    <div v-if="(battleOpen && packageMenuOpen) || rebuyMenuOpen" class="c-modal-bg package-menu-bg" @click.self="closePackageMenu"><div class="c-modal package-menu-modal">
      <div class="c-row"><h3>套餐菜单</h3><button class="st-btn ghost sm" @click="closePackageMenu">关闭</button></div>
      <p class="battle-muted">现有游戏卡 {{ myAssets.gameCardQty ?? 0 }} 张 · 酒卡 {{ ((myAssets.drinkCardUnits || 0) / 1000).toFixed(1) }} 张</p>
      <p class="battle-muted">{{ onlinePayment.enabled ? '点击套餐可在线支付，或选择到店由荷官 POS 收款并发卡。在线支付成功后自动发卡，仍需按比赛流程消耗游戏卡。' : '选好后把套餐名称告诉荷官，由荷官 POS 收款并发卡；在这里选择不会扣款或发卡。' }}</p>
      <button v-for="p in menuPackages" :key="p.id" type="button" class="package-menu-item" :class="{chosen:selectedPackageId===p.id}" @click="selectMenuPackage(p)">
        <span><b>{{ p.name }}</b><small>游戏卡 {{ p.gameCardQty }} 张 · 酒卡 {{ p.drinkCardQty }} 张</small></span><strong>{{ money(p.priceCent) }}</strong>
      </button>
      <p v-if="!menuPackages.length" class="c-empty">本场暂无可购买的套餐，请联系荷官。</p>
    </div></div>

    <div v-if="(loginOpen || confirmingPhone) && captcha" class="privacy-bg captcha-layer" @click.self="cancelCaptcha" @keydown.esc="cancelCaptcha">
      <form class="captcha-card" role="dialog" aria-modal="true" aria-labelledby="captcha-heading" @submit.prevent="sendCode()">
        <h2 id="captcha-heading">图形验证</h2>
        <p>请输入图中 4 位数字，{{ !confirmingPhone && loginMode==='register' ? '验证后注册并登录' : '验证后发送短信' }}</p>
        <button type="button" class="picture-code" aria-label="换一张图形验证码" :disabled="smsBusy" @click="sendCode(true)">
          <img :src="captcha.image" alt="图形验证码" /><span>换一张</span>
        </button>
        <input ref="pictureInput" v-model="pictureCode" inputmode="numeric" autocomplete="off" maxlength="4" aria-label="图形验证码" placeholder="输入 4 位数字" />
        <p v-if="error" class="captcha-error" role="alert">{{ error }}</p>
        <div class="captcha-actions">
          <button type="button" class="c-primary ghost" :disabled="smsBusy" @click="cancelCaptcha">取消</button>
          <button type="submit" class="c-primary" :disabled="smsBusy || pictureCode.length!==4">{{ smsBusy ? '请稍候…' : !confirmingPhone && loginMode==='register' ? '验证并注册' : '验证并发送' }}</button>
        </div>
      </form>
    </div>
  <div v-if="!token && !battleOpen" class="c-login c-public">
    <div class="c-hero"><img src="/sr-hero.jpg" :alt="brandName" /><button class="store-pill" @click="storeModal=true">{{ currentStore.name || '选择门店' }} ⇄</button></div>
    <p v-if="!online" class="c-offline" role="status">网络已断开：数据可能过期，登录与写操作已暂停。</p>
    <div class="c-card public-welcome">
      <div class="st-kicker" style="color:#c98287">WELCOME TO {{ brandName }}</div>
      <h2>{{ currentStore.name || brandName }} · 会员俱乐部</h2>
      <p class="muted">登录后查看会员资产、比赛桌况、专属活动与酒卡权益。</p>
      <button class="c-primary" @click="openLogin">手机号登录 / 注册</button>
    </div>
    <ActivityPosters :notices="home.notices" />
    <div class="c-section"><h3>店内比赛</h3><span>{{ (home.battles || []).length }} 场</span></div>
    <button type="button" class="c-card battle battle-link" v-for="b in home.battles || []" :key="b.id" @click="openBattle(b)"><div><b>{{ b.name }}</b><p class="muted">{{ b.tableCount > 1 ? `${b.tableCount} 桌` : b.roomName }} · {{ b.playerCount }} 人</p></div><span class="tag gold">{{ battleStatus(b.status) }}</span></button>
    <button v-if="!(home.battles || []).length" type="button" class="c-empty empty-battle-trigger" @click="openFirstBattle">当前暂无比赛 · 点击查看</button>
    <nav class="c-bottom"><button class="on" @click="loadPublicHome().catch(fail)"><i>⌂</i>首页</button><button @click="openLogin"><i>♛</i>荣誉榜</button><button @click="openLogin"><i>◈</i>段位</button><button @click="openLogin"><i>▤</i>服务</button><button @click="openLogin"><i>◉</i>我的</button></nav>
    <div v-if="registrationOpen" class="privacy-bg"><div class="register-card">
      <div class="register-head"><div><div class="st-kicker">WELCOME TO {{ brandName }}</div><h2>完善会员资料</h2></div><button class="register-close" type="button" :disabled="regSubmitting" @click="backToLogin">×</button></div>
      <p v-if="passwordProfile" class="register-desc">注册成功。设置昵称和头像，方便同桌玩家认出你。</p>
      <p v-else class="register-desc">首次登录需要设置昵称和登录密码；头像可上传，不上传将使用默认头像。</p>
      <div class="register-avatar-row"><div class="register-avatar"><img v-if="regAvatarPreview" :src="regAvatarPreview" alt="头像预览" /><span v-else>+</span></div><div><label class="register-upload"><input type="file" accept="image/jpeg,image/png,image/webp" :disabled="regUploading || regSubmitting" @change="onRegistrationAvatar" />{{ regUploading ? '上传中…' : '上传头像（可选）' }}</label><p class="muted">JPG / PNG / WebP，最大 5MB；不选择则使用默认头像</p></div></div>
      <label class="c-field"><span>昵称</span><input v-model="regNickname" maxlength="20" placeholder="起个名字吧" :disabled="regSubmitting" /></label>
      <template v-if="!passwordProfile">
        <label class="c-field"><span>登录密码</span><input v-model="regPassword" type="password" autocomplete="new-password" maxlength="32" placeholder="8-32位，含大小写字母和数字" :disabled="regSubmitting" /></label>
        <label class="c-field"><span>确认登录密码</span><input v-model="regPasswordConfirm" type="password" autocomplete="new-password" maxlength="32" placeholder="再次输入登录密码" :disabled="regSubmitting" /></label>
        <p class="muted" style="font-size:10px;margin:-2px 0 8px">密码须为 8-32 位，同时包含大写字母、小写字母和数字，不能包含空格；之后可以用手机号+密码登录，也可以继续使用验证码登录。</p>
        <label class="register-agree"><input v-model="regAgreed" type="checkbox" :disabled="regSubmitting" /> 阅读并同意<button class="agreement-link" type="button" :disabled="regSubmitting" @click.prevent="agreementOpen=true">《用户协议》</button>与隐私提示</label>
      </template>
      <p v-if="regError" class="error">{{ regError }}</p>
      <button class="c-primary" :disabled="regSubmitting || regUploading" @click="submitRegistration">{{ passwordProfile ? (regSubmitting ? '保存中…' : '保存并进入') : (regSubmitting ? '注册中…' : '完成注册') }}</button>
      <button class="register-back" type="button" :disabled="regSubmitting" @click="backToLogin">{{ passwordProfile ? '使用默认资料进入' : '返回登录' }}</button>
    </div></div>
    <div v-if="agreementOpen" class="agreement-page">
      <header class="agreement-head"><button type="button" @click="agreementOpen=false">‹ 返回</button><b>用户协议</b><span></span></header>
      <main class="agreement-body">
        <h1>用户协议</h1>
        <h2>特别提示</h2>
        <p>请您在使用本店小程序或进入线下酒馆消费前，务必仔细阅读并充分理解本协议，特别是涉及免除或者限制责任的条款、未成年人保护条款、争议解决条款等。当您注册登录小程序或进入酒馆消费时，即表示您已充分阅读、理解并接受本协议的全部内容；如您不同意本协议的任何内容，请立即停止使用本服务。</p>
        <p>本店是为消费者提供酒水、小吃及社交娱乐空间的实体经营场所，消费者在酒馆内的所有消费均需遵守国家法律法规及门店的现场管理规定。运营方有权根据业务发展需要，随时调整线上平台功能或线下酒馆的经营内容。</p>
        <p>本店小程序提供纯绿色、健康、以休闲娱乐为目的的活动。平台内的所有游戏均使用「虚拟积分/金币」进行，严禁利用本平台进行任何形式的违规违法行为。虚拟积分/金币仅用于游戏内的排名与娱乐，不能兑换为法定货币、除门店以外的实物或其他现实世界的财产。</p>
        <h2>1. 本店严禁未成年人进入消费</h2>
        <p>运营方有权在入口处或消费过程中查验消费者的身份证件。若发现未成年人隐瞒年龄进入酒馆消费，运营方有权拒绝提供服务，且不承担因此产生的违约责任。所有用户应提供真实、准确的信息进行注册。未满18周岁的用户不得进行任何形式的充值或付费服务。</p>
        <p>无论是线上还是线下，若发现未成年人冒用成年人身份进行游戏、充值或饮酒，运营方有权在核实后收回相关虚拟财产、拒绝退款，并封禁相关账号或拒绝其进入线下场所。</p>
        <h2>2. 用户在使用本小程序或在线下酒馆消费时，严禁从事以下行为</h2>
        <p>（1）非法交易：利用小程序组织、参与违法活动，或为违法活动提供条件（如建立私群、发布结算信息等）。</p>
        <p>（2）私下进行虚拟积分/金币的买卖、转让、赠与或兑换现金（即「银商」行为）。</p>
        <p>（3）违法违规与破坏秩序：发布或传播违反国家法律法规、危害国家安全、淫秽色情、暴力恐怖的信息；在门店内寻衅滋事、打架斗殴、酗酒闹事、大声喧哗影响他人，或从事任何损害酒馆形象及他人合法权益的行为；侮辱、诽谤、恐吓他人，或侵犯他人的知识产权、商业秘密及隐私权。</p>
        <p>（4）破坏系统安全：对小程序进行反向工程、利用外挂、脚本等非法手段获取虚拟积分或干扰小程序正常运行。</p>
        <h2>3. 线下酒馆注意事项</h2>
        <p>本店允许自带酒水，将收取合理的【开瓶费/服务费】（具体金额以店内明示价目表为准）；运营方承诺所有收费项目均明码标价，不存在强制消费。</p>
        <p>（1）消费者应理性饮酒，对自己的身体健康和饮酒行为负责。若消费者有酒精过敏、心脑血管疾病等不适宜饮酒的医学禁忌，请务必在饮酒前告知服务人员并自行克制。</p>
        <p>（2）因消费者过量饮酒、隐瞒重大疾病或自身不当行为（如醉酒摔倒、斗殴等）导致的人身伤害或财产损失，运营方在尽到合理的安全保障义务（如提醒、劝阻、协助送医等）后，不承担赔偿责任。</p>
        <p>（3）消费者应妥善保管好随身财物。如有遗失或损坏，除运营方存在故意或重大过失外，运营方不承担赔偿责任。</p>
        <h2>附言</h2>
        <p>（1）若用户违反以上提示，运营方有权视情节严重程度，采取包括但不限于警告、禁言、冻结线上账号、永久封号、拒绝提供线下服务、移交司法机关等措施，并有权要求用户赔偿因此给运营方或第三方造成的损失。</p>
        <p>（2）因不可抗力（如自然灾害、战争、黑客攻击、电信部门技术调整、政府行为等）导致的服务中断、数据丢失或线下经营暂停，运营方不承担违约责任，但会尽力减少因此给用户造成的损失。</p>
      </main>
      <footer class="agreement-footer"><button type="button" class="c-primary" @click="agreementOpen=false; regAgreed=true">已阅读并同意</button></footer>
    </div>
    <div v-if="loginOpen" :inert="!!captcha" class="privacy-bg" @click.self="loginOpen=false"><div class="c-login-card login-modal-card">
      <div class="st-kicker" style="color:#c98287">WELCOME TO {{ brandName }}</div><h1>登录 / 注册</h1><p>加入 {{ brandName }} 俱乐部，开启专属体验</p>
      <div class="c-seg three"><button :class="{on:loginMode==='sms'}" @click="switchLoginMode('sms')">验证码登录</button><button :class="{on:loginMode==='password'}" @click="switchLoginMode('password')">密码登录</button><button :class="{on:loginMode==='register'}" @click="switchLoginMode('register')">免短信注册</button></div>
      <div class="c-field"><span>门店</span><select v-model.number="storeId"><option v-for="s in stores" :key="s.id" :value="s.id">{{ s.name }}</option></select></div>
      <div class="c-field"><span>手机号</span><input v-model="phone" inputmode="tel" autocomplete="tel" maxlength="11" placeholder="请输入手机号" /></div>
      <template v-if="loginMode==='sms'">
        <div class="c-field code"><span>短信验证码</span><div><input v-model="code" inputmode="numeric" autocomplete="one-time-code" maxlength="6" placeholder="请输入短信验证码" /><button :disabled="smsSeconds>0 || smsBusy" @click="sendCode()">{{ smsSeconds>0 ? `${smsSeconds}s 后重发` : smsBusy ? '请稍候…' : '发送短信' }}</button></div></div>
      </template>
      <template v-else-if="loginMode==='register'">
        <p class="privacy">仅限新会员，请核对本人手机号。注册后用密码登录，忘记密码请联系店员。</p>
        <label class="c-field"><span>设置密码</span><input v-model="regPassword" type="password" autocomplete="new-password" maxlength="32" placeholder="8–32 位，含大小写字母和数字" /></label>
        <label class="c-field"><span>确认密码</span><input v-model="regPasswordConfirm" type="password" autocomplete="new-password" maxlength="32" placeholder="再次输入密码" /></label>
        <label class="register-agree"><input v-model="regAgreed" type="checkbox" /> 阅读并同意<button type="button" class="agreement-link" @click.prevent="agreementOpen=true">《用户协议》</button>与隐私提示</label>
      </template>
      <template v-else>
        <div class="c-field"><span>登录密码</span><input v-model="password" type="password" autocomplete="current-password" maxlength="32" placeholder="请输入登录密码" /></div>
      </template>
      <p v-if="debugCode" class="debug">本地联调验证码：{{ debugCode }}</p><p v-if="error" class="error">{{ error }}</p>
      <button v-if="loginMode==='sms'" class="c-primary" :disabled="loading" @click="doLogin">{{ loading ? '登录中…' : '验证码登录' }}</button>
      <button v-else-if="loginMode==='register'" class="c-primary" :disabled="smsBusy" @click="sendCode()">{{ smsBusy ? '请稍候…' : '注册并登录' }}</button>
      <button v-else class="c-primary" :disabled="loading" @click="doPasswordLogin">{{ loading ? '登录中…' : '密码登录' }}</button>
      <div v-if="loginMode==='sms'" class="privacy">手机号用于短信验证码或密码登录；头像和昵称仅在主动填写后用于会员身份、排行榜与座位信息展示。<button class="privacy-link" @click="privacyOpen=true">查看隐私提示</button></div>
      <div v-else-if="loginMode==='password'" class="privacy">忘记密码请联系店员。新会员可选择「免短信注册」。</div>
    </div></div>
    <div v-if="privacyOpen" class="privacy-bg"><div class="privacy-modal"><h2>用户隐私保护提示</h2><p>手机号用于短信验证码或密码登录，头像文件和昵称仅在您主动选择或填写后用于展示会员身份、排行榜与比赛座位信息。请确认并同意后继续使用。</p><div><button class="c-primary ghost" @click="rejectPrivacy">拒绝</button><button class="c-primary" @click="acceptPrivacy">同意</button></div></div></div>
  </div>
  <div v-else-if="token && !battleOpen" class="c-app">
    <div class="c-wm">{{ brandName }} · {{ me?.nickname || '顾客' }}</div>
    <p v-if="!online" class="c-offline" role="status">网络已断开：当前数据可能过期；写操作已暂停且不会离线排队，恢复后自动刷新。</p>
    <div v-if="notice" class="c-toast" :class="{ 'service-toast': tab === 'order' }" role="status">{{ notice }}</div>
    <div v-if="error" class="c-error" :class="{ 'service-toast': tab === 'order' }" role="alert">{{ error }}</div>
    <button v-if="currentSeat && tab !== 'order'" type="button" class="current-battle-float" @click="returnToCurrentBattle">
      <b>返回当前比赛</b><small>{{ currentSeat.tableName }} {{ currentSeat.seatNo }}号座 · {{ currentSeat.status===5 ? `待付 ${seatCountdown}` : '游戏中' }}</small>
    </button>
    <div v-show="!battleOpen">
    <template v-if="tab==='home'">
      <div class="c-hero"><img src="/sr-hero.jpg" :alt="brandName" /><button class="store-pill" @click="storeModal=true">{{ currentStore.name || '当前门店' }} ⇄</button></div>
      <div class="c-card member">
        <div class="member-info"><div class="st-kicker" style="color:#c98287">MEMBER CLUB</div><h2>{{ me?.nickname || '会员' }} <span>{{ rankData.tier?.name || '未定级' }}</span></h2><p>{{ rankData.tier?.name || '会员' }} · {{ rankData.score || 0 }} 段位分</p></div>
        <div class="member-balance"><small>游戏卡</small><b>{{ myAssets.gameCardQty ?? 0 }} 张</b><span>酒卡 {{ ((myAssets.drinkCardUnits || 0) / 1000).toFixed(1) }} 张</span></div>
      </div>
      <div class="c-card asset-summary"><span>游戏卡 <b>{{ myAssets.gameCardQty ?? 0 }} 张</b></span><span>酒卡 <b>{{ ((myAssets.drinkCardUnits || 0) / 1000).toFixed(1) }} 张</b></span></div>
      <div v-if="assetNotOpened" class="c-card asset-not-opened"><b>会员资产尚未开通</b><p>请联系门店工作人员开通游戏卡、酒卡和余额账户后使用。</p></div>
      <div class="c-quick">
        <button class="quick-card" @click="openFirstBattle"><div><b>店内比赛</b><p>查看进行中比赛</p></div><span class="suit">♠</span></button>
        <button class="quick-card" @click="openService"><div><b>店内服务</b><p>查看店内服务</p></div><span class="suit gold">♣</span></button>
      </div>
      <ActivityPosters :notices="home.notices" />
      <div class="c-section"><h3>店内比赛</h3><button class="privacy-link" @click="loadHome().catch(fail)">刷新</button><span>{{ home.battles?.length || 0 }} 场</span></div>
      <button type="button" class="c-card battle battle-link" v-for="b in home.battles || []" :key="b.id" @click="openBattle(b)"><div><b>{{ b.name }}</b><p class="muted">{{ b.tableCount > 1 ? `${b.tableCount} 桌` : b.roomName }} · {{ b.playerCount }} 人</p></div><span class="tag gold">{{ battleStatus(b.status) }}</span></button>
      <button v-if="!home.battles?.length" type="button" class="c-empty empty-battle-trigger" @click="openFirstBattle">当前暂无比赛 · 点击查看</button>
    </template>

    <template v-if="tab==='ranking'">
      <div class="c-title">荣誉榜</div>
      <div class="c-seg"><button :class="{on:rankingType==='rank'}" @click="changeRanking('rank')">段位榜</button><button :class="{on:rankingType==='card'}" @click="changeRanking('card')">酒卡榜</button></div>
      <div class="c-seg three"><button :class="{on:rankingPeriod==='week'}" @click="changePeriod('week')">周榜</button><button :class="{on:rankingPeriod==='month'}" @click="changePeriod('month')">月榜</button><button :class="{on:rankingPeriod==='all'}" @click="changePeriod('all')">本赛季</button></div>
      <div class="rank-head"><h2>{{ currentStore.name || '当前门店' }} · {{ rankingType==='rank'?'段位榜':'酒卡榜' }}</h2><p>{{ rankingPeriod==='week'?'本周':rankingPeriod==='month'?'本月':'赛季' }} · {{ rankingType==='rank'?'段位分净增排名':'酒卡获得排名' }}</p></div>
        <div class="c-card rank-list"><div class="rank-row" v-for="r in rankings.filter((x:any)=>x.position<=20)" :key="r.position"><div class="rank-no" :class="{top:r.position<=3}">{{ r.position }}</div><div class="rank-avatar">{{ (r.name||'?').slice(0,1) }}</div><div class="rank-who"><b>{{ r.name }}</b><span>{{ r.tierName || '未定级' }}{{ r.isMe?' · 我':'' }}</span></div><div class="rank-score">{{ rankingType==='card' ? cardUnits(r.score) : (r.score||0) }}<small>{{ rankingType==='card'?'酒卡':'段位分' }}</small></div></div></div>
      <div v-if="myRanking" class="c-card c-row"><b>我的排名：{{ myRanking.position }}</b><span>{{ rankingType==='card'?cardUnits(myRanking.score):`${myRanking.score} 分` }}</span></div>
      <div v-if="!rankings.length" class="c-empty">暂无榜单</div>
    </template>

    <template v-if="tab==='rank'">
      <div class="c-title">段位中心</div>
      <div class="c-card season"><div class="st-kicker" style="color:#d5ad74">CURRENT TIER</div><h2>{{ rankData.tier?.name || '未定级' }}</h2><p>{{ rankData.season?.name || '暂无当前赛季' }} · {{ rankData.score || 0 }} 段位分</p><div class="progress"><i :style="{width:progress+'%'}"></i></div><small v-if="nextTier">距 {{ nextTier.name }} 还差 {{ nextTier.minScore - (rankData.score||0) }} 分</small></div>
      <div class="c-seg three"><button :class="{on:rankPanel==='rewards'}" @click="rankPanel='rewards'">当前权益</button><button :class="{on:rankPanel==='logs'}" @click="rankPanel='logs'">分值记录</button><button :class="{on:rankPanel==='tiers'}" @click="rankPanel='tiers'">段位阶梯</button></div>
      <div v-if="rankPanel==='rewards'" class="c-card"><div class="c-row" v-for="(r,i) in rankData.rewards || []" :key="i"><span>{{ r.itemName || r.rewardType }}</span><b>×{{ r.quantity }}</b></div><div v-if="!rankData.rewards?.length" class="c-empty">当前段位暂无权益</div></div>
      <div v-if="rankPanel==='logs'" class="c-card"><div class="c-row" v-for="(l,i) in rankData.logs || []" :key="i"><span>{{ l.source }} · {{ String(l.createdAt||'').slice(0,16) }}</span><b :class="{plus:l.score>0}">{{ l.score>0?'+':'' }}{{ l.score }}</b></div><div v-if="!rankData.logs?.length" class="c-empty">暂无记录</div></div>
      <div v-if="rankPanel==='tiers'" class="c-card"><div class="c-row" v-for="t in rankData.tiers || []" :key="t.id"><span>{{ t.name }}</span><b>{{ t.minScore }} 分起</b></div><div v-if="!rankData.tiers?.length" class="c-empty">暂无段位配置</div></div>
    </template>

    <template v-if="tab==='order'">
      <div class="service-page">
        <div class="service-head"><h2>店内服务</h2><p>{{ onlinePayment.enabled ? '酒卡点单 · 套餐在线购买' : '酒卡点单 · 套餐咨询' }}</p></div>
        <div class="service-balance">
          <div class="service-balance-item"><small>酒卡余额</small><b>{{ ((myAssets.drinkCardUnits || 0) / 1000).toFixed(1) }}</b><em>张</em></div>
          <div class="service-balance-item"><small>店内余额</small><b>{{ money(serviceWalletBalance) }}</b></div>
          <button type="button" class="service-refresh" :disabled="serviceRefreshing" aria-label="刷新服务数据" @click="refreshService"><span :class="{spin: serviceRefreshing}">↻</span></button>
        </div>
        <div v-if="currentSeat || boundBooth" class="service-location"><div><span>送达位置</span><b>{{ activeDeliveryPosition }}</b></div><button v-if="currentSeat" type="button" class="service-return" @click="returnToCurrentBattle">返回比赛</button></div>
        <div class="service-layout">
          <aside class="service-cats" aria-label="商品品类">
            <button v-for="c in serviceCategories" :key="c.id" type="button" class="service-cat" :class="{on: selectedServiceCategory?.id === c.id}" :aria-pressed="selectedServiceCategory?.id === c.id" @click="activeCategory = c.id">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path :d="categoryIconPath(c.name)" /></svg>
              <span>{{ c.name }}</span>
            </button>
            <div v-if="!serviceCategories.length" class="service-cat-empty">暂无品类</div>
          </aside>
          <section class="service-items" aria-live="polite">
            <button v-for="p in visibleServicePackages" :key="'pkg-' + p.id" type="button" class="service-card" :aria-label="'查看套餐 ' + p.name" @click="openServicePackage(p)">
              <div class="service-card-art">
                <img v-if="p.iconUrl" :src="p.iconUrl" :alt="p.name" />
                <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.35" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path :d="PACKAGE_ICON_PATH" /></svg>
              </div>
              <div class="service-card-body">
                <div class="service-card-head"><h4>{{ p.name }}</h4><span class="service-pos-tag">POS</span></div>
                <p class="service-card-desc">{{ packageSummary(p) }}</p>
                <div class="service-card-foot"><b class="service-price">{{ money(p.priceCent) }}</b><span class="service-plus" aria-hidden="true">＋</span></div>
              </div>
            </button>
            <article v-for="i in visibleDrinkItems" :key="'item-' + i.id" class="service-card">
              <div class="service-card-art">
                <img v-if="i.iconUrl" :src="i.iconUrl" :alt="i.name" />
                <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.35" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path :d="serviceItemIconPath(i)" /></svg>
              </div>
              <div class="service-card-body">
                <div class="service-card-head"><h4>{{ i.name }}</h4></div>
                <p class="service-card-desc">{{ i.description || i.unit || '店内饮品' }}</p>
                <div v-for="sku in i.skus || []" :key="sku.id" class="service-sku">
                  <span class="service-sku-name">{{ specText(sku) }}</span>
                  <span class="service-sku-price">{{ serviceUnitsText(sku.unitsPrice) }}</span>
                  <button type="button" class="service-plus" :disabled="!sku.drinkCardItemId || !sku.unitsPrice" :aria-label="'添加 ' + i.name" @click="addCart(i, sku)">＋</button>
                </div>
                <p v-if="!(i.skus || []).length" class="service-card-desc">暂无可用规格</p>
              </div>
            </article>
            <div v-if="!visibleServicePackages.length && !visibleDrinkItems.length" class="service-empty">当前品类暂无商品</div>
            <div v-if="selectedServiceCategory?.name === '套餐' && visibleServicePackages.length" class="service-package-hint">套餐需向荷官报名称，由荷官 POS 收款后发放游戏卡和酒卡。</div>
          </section>
        </div>
      </div>
      <div class="service-cart-bar">
        <button type="button" class="service-cart-summary" :disabled="!cart.length" aria-label="查看购物车" @click="cartOpen = true">
          <span class="service-cart-icon"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 4h2l2.2 11.2h11.1L20 7H6.2" /><circle cx="9" cy="20" r="1.4" /><circle cx="18" cy="20" r="1.4" /></svg><em v-if="cartCount">{{ cartCount }}</em></span>
          <span class="service-cart-total"><small>总价</small><b>{{ serviceUnitsText(cartTotalUnits) }}</b></span>
        </button>
        <button type="button" class="service-cart-confirm" :disabled="!cart.length" @click="cartOpen = true">确认下单</button>
      </div>
    </template>

    <template v-if="tab==='profile'">
      <div v-if="!profileSection" class="profile-home">
        <div class="c-title">个人中心</div>
        <div class="store-line">📍 当前门店 <b>{{ currentStore.name || '当前门店' }}</b><button class="privacy-link" @click="storeModal=true">切换门店</button></div>
        <div class="c-card profile-card"><div class="profile-top"><div class="avatar"><img v-if="me?.avatarUrl" :src="me.avatarUrl" alt="头像" /><template v-else>{{ (me?.nickname || '顾').slice(0,1) }}</template></div><div><h3>{{ me?.nickname || '顾客' }}</h3><p class="muted">{{ me?.phone }} · SID {{ myAssets.sid || '—' }}</p></div><span class="tag gold">会员</span></div><div class="c-stats"><div><small>游戏卡</small><b>{{ myAssets.gameCardQty || 0 }} 张</b></div><div><small>酒卡</small><b>{{ ((myAssets.drinkCardUnits || 0) / 1000).toFixed(1) }} 张</b></div><div><small>段位</small><b>{{ rankData.tier?.name || '未定级' }}</b></div></div></div>
<div v-if="me?.phoneVerificationRequired" class="c-card phone-check" :inert="!!captcha">
          <div class="c-row"><b>手机号待验证</b><button class="privacy-link" :disabled="smsBusy || confirmBusy" @click="confirmingPhone=!confirmingPhone; error=''">{{ confirmingPhone ? '稍后验证' : '验证手机号' }}</button></div>
          <p class="muted">收不到短信可先用密码登录，短信恢复后再验证。验证后保留原账号和资产。</p>
          <template v-if="confirmingPhone">
            <label class="c-field"><span>当前登录密码</span><input type="password" v-model="confirmPassword" autocomplete="current-password" maxlength="32" placeholder="请输入当前登录密码" /></label>
            <div class="c-field code"><span>发送至 {{ me.phone }}</span><div><input v-model="confirmCode" inputmode="numeric" autocomplete="one-time-code" maxlength="6" placeholder="6 位短信验证码" /><button :disabled="smsSeconds>0 || smsBusy || confirmBusy" @click="sendCode()">{{ smsSeconds>0 ? smsSeconds+'s 后重发' : '发送短信' }}</button></div></div>
            <p v-if="debugCode" class="debug">本地联调验证码：{{ debugCode }}</p>
            <button class="c-primary" :disabled="smsBusy || confirmBusy" @click="verifyMyPhone">{{ confirmBusy ? '验证中…' : '确认验证' }}</button>
          </template>
        </div>

        <div class="profile-entry-grid" aria-label="个人中心功能">
          <button type="button" class="profile-entry" aria-controls="profile-logs" @click="toggleProfileSection('logs')"><span class="profile-entry-suit">♠</span><b>我的流水</b><small>游戏卡与酒卡</small></button>
          <button type="button" class="profile-entry" aria-controls="profile-orders" @click="toggleProfileSection('orders')"><span class="profile-entry-suit red">♥</span><b>我的订单</b><small>{{ orders.length }} 单记录</small></button>
          <button type="button" class="profile-entry" aria-controls="profile-gifts" @click="toggleProfileSection('gifts')"><span class="profile-entry-suit">♣</span><b>我的礼包</b><small>{{ gifts.length }} 份资产</small></button>
          <button type="button" class="profile-entry" aria-controls="profile-settings" @click="toggleProfileSection('settings')"><span class="profile-entry-suit red">♦</span><b>个人设置</b><small>头像、昵称与密码</small></button>
        </div>
        <div class="c-card profile-logout"><button type="button" class="c-primary ghost" @click="doLogout">退出登录</button></div>
      </div>

      <section v-if="profileSection==='logs'" id="profile-logs" class="profile-panel profile-subpage" aria-label="我的流水">
        <div class="profile-panel-head profile-subpage-head"><button type="button" class="profile-panel-back" @click="profileSection=null">‹ 返回</button><h3>我的流水</h3><button type="button" class="privacy-link" @click="loadAssets().catch(fail)">刷新</button></div>
        <CardHistory v-for="kind in cardKinds" :key="storeId + ':' + (myAssets.sid || '') + ':' + kind"
          :kind="kind" :refresh="cardHistoryRefresh" :fetch-logs="get" :format-drink="cardUnits" />
      </section>

      <section v-if="profileSection==='orders'" id="profile-orders" class="profile-panel profile-subpage" aria-label="我的订单">
        <div class="profile-panel-head profile-subpage-head"><button type="button" class="profile-panel-back" @click="profileSection=null">‹ 返回</button><h3>我的订单</h3><button type="button" class="privacy-link" @click="refreshOrderState">刷新</button></div>
        <div class="c-card">
          <div class="order-row" v-for="o in orders" :key="o.id"><div class="c-row"><span>#{{ o.id }} · {{ o.deliveryType==='DRINK_CARD' ? '饮品酒卡单' : '套餐 POS 单' }}</span><b>{{ o.deliveryType==='DRINK_CARD' ? cardUnits(o.drinkCardUnits) : money(o.totalCent) }}</b><span class="tag">{{ orderStatusText(o) }}</span></div><p class="muted">{{ o.itemCount }} 行商品 · {{ o.deliveryPosition || '位置未填写' }}<template v-if="o.remark"> · {{ o.remark }}</template></p></div>
          <div v-if="!orders.length" class="c-empty">暂无订单</div>
        </div>
      </section>

      <section v-if="profileSection==='gifts'" id="profile-gifts" class="profile-panel profile-subpage" aria-label="我的礼包">
        <div class="profile-panel-head profile-subpage-head"><button type="button" class="profile-panel-back" @click="profileSection=null">‹ 返回</button><h3>我的礼包</h3><span>{{ gifts.length }} 份</span></div>
        <div class="c-card profile-gifts">
          <details v-for="g in gifts" :key="g.id" class="profile-gift">
            <summary><span><b>{{ g.giftName }}</b><small class="st-mono">{{ g.code }}</small></span><em class="tag" :class="{gold:g.status===0}">{{ giftStatus(g.status) }}</em></summary>
            <div class="profile-gift-detail">
              <p>完整礼包码：<strong class="st-mono">{{ g.code }}</strong></p>
              <template v-if="g.choice">
                <p>自选规则：{{ g.choice.options.length }} 选 {{ g.choice.count }}<template v-if="g.choice.battleName"> · {{ g.choice.battleName }}</template></p>
                <ul><li v-for="option in g.choice.options" :key="option">{{ option }}</li></ul>
                <p>{{ g.selected ? '已领取：' + g.selected.join('、') : '请联系店长选择并核销' }}</p>
              </template>
              <template v-else-if="g.contents?.length">
                <p>礼包内容：</p><ul><li v-for="(content, index) in g.contents" :key="index">{{ content.rewardName || content.itemName || content.name || '奖励' }} × {{ content.quantity }}</li></ul>
              </template>
              <p v-else>历史礼包内容未留存，请向门店查询。</p>
              <p>获取时间：{{ formatDateTime(g.createdAt) }} · 有效期至：{{ formatDateTime(g.expireAt) }}</p>
              <p v-if="g.sourceBizId">来源：{{ g.sourceBizId }}</p>
            </div>
          </details>
          <div v-if="!gifts.length" class="c-empty">暂无礼包</div>
        </div>
      </section>

      <section v-if="profileSection==='settings'" id="profile-settings" class="profile-panel profile-subpage" aria-label="个人设置">
        <div class="profile-panel-head profile-subpage-head"><button type="button" class="profile-panel-back" @click="profileSection=null">‹ 返回</button><h3>个人设置</h3><span></span></div>
        <div class="c-card profile-settings-card">
          <div class="profile-settings-person"><div class="avatar"><img :src="me?.avatarUrl || '/default-avatar.svg'" alt="当前头像" /></div><div><b>{{ me?.nickname || '顾客' }}</b><small>展示昵称 · SID {{ myAssets.sid || '—' }}</small></div></div>
          <button type="button" class="c-primary" @click="openProfile">修改头像与昵称</button>
        </div>
        <div class="c-card"><div class="c-row"><h3>登录密码</h3><span class="tag" :class="{gold:me?.passwordSet}">{{ me?.passwordSet ? '已设置' : '未设置' }}</span></div><p class="muted">设置后可使用手机号+密码登录，也可以继续使用验证码登录。</p><button type="button" class="c-primary" @click="openSetPassword">{{ me?.passwordSet ? '修改登录密码' : '设置登录密码' }}</button></div>
      </section>

    </template>

    <nav class="c-bottom"><button :class="{on:tab==='home'}" @click="tab='home';loadHome().catch(fail)"><i>⌂</i>首页</button><button :class="{on:tab==='ranking'}" @click="tab='ranking';changePeriod(rankingPeriod)"><i>♛</i>荣誉榜</button><button :class="{on:tab==='rank'}" @click="tab='rank';loadRank().catch(fail)"><i>◈</i>段位</button><button :class="{on:tab==='order'}" @click="openService"><i>▤</i>服务</button><button :class="{on:tab==='profile'}" @click="openProfilePage"><i>◉</i>我的</button></nav>

    </div>


  </div>

    <div v-if="cropOpen" class="crop-bg">
      <div class="crop-card">
        <div class="crop-head"><div><div class="st-kicker">AVATAR</div><h3>裁剪头像</h3></div><button class="crop-close" type="button" :disabled="cropUploading" @click="closeCrop">×</button></div>
        <div class="crop-stage" @pointerdown="startCropDrag" @pointermove="moveCropDrag" @pointerup="endCropDrag" @pointercancel="endCropDrag" @pointerleave="endCropDrag">
          <img ref="cropImage" :src="cropSrc" alt="待裁剪头像" @load="onCropImageLoad" :style="{ width: `${cropNaturalW * cropBaseScale * cropZoom}px`, height: `${cropNaturalH * cropBaseScale * cropZoom}px`, left: `calc(50% + ${cropOffsetX}px)`, top: `calc(50% + ${cropOffsetY}px)` }" />
          <div class="crop-mask"></div>
        </div>
        <div class="crop-controls"><span>缩放</span><input v-model.number="cropZoom" type="range" min="1" max="3" step="0.01" :disabled="cropUploading" @input="onCropZoom" /><span>{{ Math.round(cropZoom * 100) }}%</span></div>
        <p class="crop-hint">拖动图片调整位置 · 使用滑块缩放 · 正方形区域将作为头像</p>
        <div class="crop-actions"><button type="button" :disabled="cropUploading" @click="closeCrop">取消</button><button type="button" class="primary" :disabled="cropUploading || !cropNaturalW" @click="confirmCrop">{{ cropUploading ? '上传中…' : '使用这张头像' }}</button></div>
      </div>
    </div>

    <div v-if="cartOpen" class="c-modal-bg" @click.self="cartOpen=false"><div class="c-modal service-cart-modal" role="dialog" aria-modal="true" aria-labelledby="service-cart-title">
      <div class="c-row"><h3 id="service-cart-title">购物车</h3><span class="tag gold">{{ serviceUnitsText(cartTotalUnits) }}</span><button type="button" class="st-btn ghost sm" @click="cartOpen=false">关闭</button></div>
      <div v-if="!cart.length" class="c-empty">购物车为空</div>
      <div v-for="(x,i) in cart" :key="x.key" class="service-cart-line">
        <div class="service-cart-line-main"><b>{{ x.name }}</b><small>{{ x.spec }} · {{ serviceUnitsText(x.units) }} / 件</small></div>
        <div class="qty"><button type="button" aria-label="减少数量" @click="changeCartQuantity(x,-1)">−</button><b>{{ x.quantity }}</b><button type="button" aria-label="增加数量" @click="changeCartQuantity(x,1)">＋</button></div>
        <button type="button" class="mini" @click="removeCart(i)">删</button>
      </div>
      <select v-if="!currentSeat && !boundBooth" v-model="deliveryPosition" class="order-input" aria-label="送达位置" @change="orderKey = ''">
        <option value="">请选择送达位置</option>
        <optgroup label="吧台"><option value="吧台前">吧台前</option></optgroup>
        <optgroup label="桌子" v-if="deliveryLocations.tables.length"><option v-for="t in deliveryLocations.tables" :key="t.id" :value="t.name">{{ t.name }}</option></optgroup>
        <optgroup label="卡座" v-if="deliveryLocations.booths.length"><option v-for="b in deliveryLocations.booths" :key="b.id" :value="b.name">{{ b.name }}</option></optgroup>
      </select>
      <div v-else class="order-input delivery-bound">{{ activeDeliveryPosition }}</div>
      <textarea v-model="orderRemark" class="order-input" maxlength="255" placeholder="整单备注（可选）"></textarea>
      <button type="button" class="c-primary" style="margin-top:10px" :disabled="submittingOrder || !cart.length" @click="submitOrder">{{ submittingOrder ? '核销中…' : `确认核销 ${serviceUnitsText(cartTotalUnits)} 并下单` }}</button>
      <div class="privacy">提交即由服务端核销本人酒卡，不收取现金、POS、钱包或欠费；余额不足不会生成订单。</div>
    </div></div>

    <div v-if="servicePackageOpen" class="c-modal-bg" @click.self="servicePackageOpen=null"><div class="c-modal service-package-modal" role="dialog" aria-modal="true" aria-labelledby="service-package-title">
      <div class="c-row"><h3 id="service-package-title">套餐详情</h3><button type="button" class="st-btn ghost sm" @click="servicePackageOpen=null">关闭</button></div>
      <div class="service-package-display">
        <div class="service-card-art">
          <img v-if="servicePackageOpen.iconUrl" :src="servicePackageOpen.iconUrl" :alt="servicePackageOpen.name" />
          <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.35" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path :d="PACKAGE_ICON_PATH" /></svg>
        </div>
        <div><h2>{{ servicePackageOpen.name }}</h2><p>{{ packageSummary(servicePackageOpen) }}</p><b class="service-price">{{ money(servicePackageOpen.priceCent) }}</b></div>
      </div>
      <p class="muted" v-if="onlinePayment.enabled">可选择在线支付，支付成功后游戏卡和酒卡自动到账；也可到店由荷官确认 POS 收款。</p>
      <p class="muted" v-else>套餐需向荷官报名称，由荷官完成 POS 收款并发放游戏卡和酒卡；这里不会直接扣款或自动下单。</p>
      <div class="service-package-bags"><span>当前游戏卡 <b>{{ myAssets.gameCardQty ?? 0 }} 张</b></span><span>当前酒卡 <b>{{ ((myAssets.drinkCardUnits || 0) / 1000).toFixed(1) }} 张</b></span></div>
      <button v-if="onlinePayment.enabled" type="button" class="c-primary" :disabled="onlinePaymentBusy" @click="startOnlinePackagePayment(servicePackageOpen, 'service')">{{ onlinePaymentBusy ? '正在创建支付…' : `确认下单 · 在线支付 ${money(servicePackageOpen.priceCent)}` }}</button>
      <button type="button" class="c-primary" :class="{ghost:onlinePayment.enabled}" @click="copyServicePackage">{{ onlinePayment.enabled ? '到店由荷官收款' : '复制套餐名称' }}</button>
    </div></div>

    <div v-if="packageCheckout" class="c-modal-bg package-checkout-bg" @click.self="closePackageCheckout"><div class="c-modal package-checkout-modal" role="dialog" aria-modal="true" aria-labelledby="package-checkout-title">
      <div class="c-row"><h3 id="package-checkout-title">确认套餐</h3><button type="button" class="st-btn ghost sm" @click="closePackageCheckout">关闭</button></div>
      <div class="package-checkout-summary"><div><b>{{ packageCheckout.name }}</b><small>游戏卡 {{ packageCheckout.gameCardQty }} 张 · 酒卡 {{ packageCheckout.drinkCardQty }} 张</small></div><strong>{{ money(packageCheckout.priceCent) }}</strong></div>
      <p class="battle-muted">支付成功后游戏卡和酒卡自动到账；报名、Rebuy 仍需按现有比赛流程消耗游戏卡。</p>
      <p class="battle-muted">当前游戏卡 {{ myAssets.gameCardQty ?? 0 }} 张 · 酒卡 {{ ((myAssets.drinkCardUnits || 0) / 1000).toFixed(1) }} 张</p>
      <button v-if="onlinePayment.enabled" type="button" class="c-primary" :disabled="onlinePaymentBusy" @click="confirmPackageCheckout">{{ onlinePaymentBusy ? '正在创建支付…' : `在线支付 ${money(packageCheckout.priceCent)}` }}</button>
      <button type="button" class="c-primary" :class="{ghost:onlinePayment.enabled}" @click="choosePosFromCheckout">到店由荷官 POS 收款</button>
    </div></div>

    <div v-if="onlinePaymentSession" class="c-modal-bg online-payment-bg" @click.self="closeOnlinePayment"><div class="c-modal online-payment-modal" role="dialog" aria-modal="true" aria-labelledby="online-payment-title">
      <div class="c-row"><h3 id="online-payment-title">在线支付</h3><button type="button" class="st-btn ghost sm" @click="closeOnlinePayment">关闭</button></div>
      <div v-if="onlinePaymentTitle" class="online-payment-summary"><b>{{ onlinePaymentTitle }}</b><span>{{ money(onlinePaymentSession.amountCent) }}</span></div>
      <p class="online-payment-state">{{ onlinePaymentStatusText(onlinePaymentSession) }}</p>
      <p v-if="onlinePaymentSession.status==='CREATED'" class="muted">订单已创建，请在支付页面完成付款。页面关闭后可重新进入套餐购买，不要重复付款。</p>
      <p v-if="onlinePaymentSession.status==='PAID' && onlinePaymentSession.fulfillStatus!=='FULFILLED'" class="muted">支付已确认，权益正在发放，稍后会显示到账结果。</p>
      <p v-if="onlinePaymentSession.status==='PAID' && onlinePaymentSession.fulfillStatus==='FULFILLED'" class="online-payment-success">{{ onlinePaymentSuccessHint() }}</p>
      <p v-if="onlinePaymentSession.provider==='mock' && onlinePaymentSession.status==='CREATED'" class="muted">当前为本地模拟支付渠道，仅开发/测试环境可用。</p>
      <button v-if="onlinePaymentSession.provider==='mock' && onlinePaymentSession.status==='CREATED'" type="button" class="c-primary" :disabled="onlinePaymentBusy" @click="mockOnlinePayment">{{ onlinePaymentBusy ? '处理中…' : '模拟支付成功' }}</button>
      <button v-if="onlinePaymentSession.provider!=='mock' && onlinePaymentSession.status==='CREATED' && onlinePaymentSession.payUrl" type="button" class="c-primary" @click="openOnlinePaymentPayUrl">前往支付</button>
      <button type="button" class="c-primary" :class="{ghost:onlinePaymentSession.status==='CREATED'}" :disabled="onlinePaymentRefreshing" @click="refreshOnlinePaymentStatus()">{{ onlinePaymentRefreshing ? '查询中…' : '刷新支付状态' }}</button>
    </div></div>

    <div v-if="noBattleOpen" class="c-modal-bg no-battle-bg" @click.self="closeNoBattle"><div class="c-modal no-battle-modal" role="dialog" aria-modal="true" aria-labelledby="no-battle-title">
      <div class="c-row"><h3 id="no-battle-title">暂无可参加的比赛</h3><button type="button" class="st-btn ghost sm" @click="closeNoBattle">关闭</button></div>
      <p class="muted">当前门店暂时没有正在报名或进行中的比赛。</p>
      <p class="muted">请稍后刷新查看，或联系门店工作人员了解近期赛程。</p>
      <p v-if="noBattleRefreshed" class="no-battle-refresh-msg">刷新完成，当前仍暂无比赛。</p>
      <div class="no-battle-actions"><button type="button" class="c-primary ghost" :disabled="noBattleRefreshing" @click="refreshNoBattle">{{ noBattleRefreshing ? '刷新中…' : '刷新比赛' }}</button><button type="button" class="c-primary" @click="closeNoBattle">知道了</button></div>
    </div></div>


    <div v-if="manualSeatOpen" class="c-modal-bg" @click.self="manualSeatOpen=false"><div class="c-modal">
      <div class="c-row"><h3>选择座位</h3><button class="st-btn ghost sm" @click="manualSeatOpen=false">关闭</button></div>
      <p class="muted">请选择当前牌桌的空闲座位；已被其他玩家占用的座位不可选择。</p>
      <div class="c-field"><span>牌桌</span><select v-model.number="manualRoom" disabled><option :value="0">请选择牌桌</option><option v-for="room in manualRooms" :key="room.roomId" :value="room.roomId">{{ manualRoomText(room) }}</option></select></div>
      <div class="c-field"><span>座位</span><select v-model.number="manualSeatNo" :disabled="manualLoading || !manualRoom || manualRoomData?.status!=='ACTIVE'"><option :value="0">请选择座位</option><option v-for="seat in manualSeats" :key="seat.seatNo" :value="seat.seatNo" :disabled="manualOccupiedByOther(seat)">{{ manualSeatText(seat) }}</option></select></div>
      <p v-if="manualLoading" class="muted">正在加载本店桌位…</p>
      <p v-if="manualSeatError" class="error">{{ manualSeatError }}</p>
      <button class="c-primary" :disabled="manualLoading || !manualSeatNo" @click="submitManualSeat">确认选择</button>
    </div></div>
    <div v-if="profileOpen" class="c-modal-bg" @click.self="closeProfile"><div class="c-modal" role="dialog" aria-modal="true" aria-labelledby="profile-edit-title">
      <div class="c-row"><h3 id="profile-edit-title">头像与昵称</h3><button type="button" class="st-btn ghost sm" :disabled="profileSaving || cropUploading" @click="closeProfile">关闭</button></div>
      <div class="profile-edit-avatar"><div class="register-avatar"><img :src="profileAvatarPreview || '/default-avatar.svg'" alt="头像预览" /></div><div><label class="register-upload"><input type="file" accept="image/jpeg,image/png,image/webp" :disabled="profileSaving || cropUploading" @change="onProfileAvatar" />{{ cropUploading ? '上传中…' : '选择并裁剪头像' }}</label><p class="muted">JPG / PNG / WebP，最大 5MB；保存资料后生效。</p></div></div>
      <div class="c-field"><span>展示昵称</span><input v-model.trim="profileName" maxlength="20" placeholder="请输入昵称" :disabled="profileSaving" /></div>
      <p v-if="profileError" class="error" role="alert">{{ profileError }}</p>
      <button type="button" class="c-primary" :disabled="profileSaving || cropUploading" @click="submitProfile">{{ profileSaving ? '保存中…' : '保存头像与昵称' }}</button>
    </div></div>
    <div v-if="passwordOpen" class="c-modal-bg" @click.self="closePasswordModal"><div class="c-modal">
      <div class="c-row"><h3>{{ passwordSuccess ? '登录密码' : (passwordWasSet ? '修改登录密码' : '设置登录密码') }}</h3><button class="st-btn ghost sm" :disabled="passwordSaving" @click="closePasswordModal">关闭</button></div>
      <template v-if="passwordSuccess">
        <div class="password-success" role="status" aria-live="polite">
          <div class="password-success-icon" aria-hidden="true">✓</div>
          <h3>{{ passwordWasSet ? '登录密码修改成功' : '登录密码设置成功' }}</h3>
          <p>下次可以使用手机号和密码登录。</p>
          <button class="c-primary" @click="finishPasswordSuccess">完成</button>
        </div>
      </template>
      <template v-else>
        <p class="muted">密码须为 8-32 位，同时包含大写字母、小写字母和数字，不能包含空格。设置后可用手机号+密码登录。</p>
        <div class="c-field"><span>新密码</span><input v-model="newPassword" type="password" autocomplete="new-password" maxlength="32" placeholder="请输入新密码" :disabled="passwordSaving" /></div>
        <div class="c-field"><span>确认新密码</span><input v-model="newPasswordConfirm" type="password" autocomplete="new-password" maxlength="32" placeholder="再次输入新密码" :disabled="passwordSaving" /></div>
        <p v-if="passwordError" class="error">{{ passwordError }}</p>
        <button class="c-primary" :disabled="passwordSaving" @click="submitSetPassword">{{ passwordSaving ? '保存中…' : '保存密码' }}</button>
      </template>
    </div></div>
    <div v-if="storeModal" class="c-modal-bg" @click.self="!switching && (storeModal=false)"><div class="c-modal"><div class="c-row"><h3>选择门店</h3><button class="st-btn ghost sm" :disabled="switching" @click="storeModal=false">关闭</button></div><p v-if="token" class="muted">切换后将重新签发会话，并清空旧店比赛、购物车、资产和订单页面数据。</p><button class="store-option" :class="{current:s.id===storeId}" v-for="s in stores" :key="s.id" :disabled="switching" @click="changeStore(s.id)"><span><b>{{ s.name }}</b><small>{{ s.address || '暂无地址' }} · ID {{ s.id }}</small></span><strong>{{ s.id===storeId ? '当前门店' : '选择' }}</strong></button><div v-if="!stores.length" class="c-empty">暂无门店，请联系工作人员</div></div></div>
    <div v-if="seatResult" class="c-modal-bg" @click.self="seatResult=null"><div class="c-modal">
      <div class="c-row"><h3>座位确认</h3><button class="st-btn ghost sm" @click="seatResult=null">关闭</button></div>
      <p v-if="error && seatResult.found" class="error" role="alert">{{ error }}</p>
      <template v-if="seatResult.found">
        <p class="seat-place">{{ seatResult.battleName }}</p><p class="muted">{{ seatResult.tableName }} · {{ seatResult.seatNo }} 号座</p>
        <p :class="seatResult.occupied && !seatResultIsCurrent ? 'error' : 'debug'">{{ seatResultIsCurrent && currentSeat?.status===5 ? '座位已为你保留，待付游戏卡' : seatResult.occupied && !seatResultIsCurrent ? `座位已占用：${seatResult.name}` : seatResultIsCurrent ? '这是你当前的座位' : '目标座位当前空闲' }}</p>
        <template v-if="seatResult.occupied && !seatResultIsCurrent"><p class="error">请选择其他空座，或联系店长协助。</p></template>
        <template v-else-if="currentSeat?.status===1 && !seatResultIsCurrent && seatResult.moveAllowed && currentSeat.battleId===seatResult.battleId"><p class="muted">店长安排你迁到 {{ seatResult.tableName }}。确认后原座位会自动释放，游戏卡不会再次扣除。</p><button class="c-primary" :disabled="seating" @click="openSeatBattle">{{ seating ? '迁座中…' : '确认迁座' }}</button></template>
        <template v-else-if="currentSeat?.status===1 && !seatResultIsCurrent"><p class="muted">你正在 {{ currentSeat.tableName }} {{ currentSeat.seatNo }} 号座游戏中，不能更换座位。</p><button class="c-primary ghost" @click="seatResult=null;returnToCurrentBattle()">返回当前比赛</button></template>
        <template v-else-if="seatResultIsCurrent"><p class="muted">{{ currentSeat?.status===5 ? '这是你的待付座位，重复选择不会再次占座。' : '这是你已确认的座位。' }}</p><button class="c-primary ghost" @click="openSeatBattle">查看我的座位</button></template>
        <template v-else-if="seatResult.lateOffer">
          <p v-if="seatResult.myPlayer" class="muted">本场已有参赛记录，不能再次补位。</p>
          <p v-else-if="currentSeat?.status===5" class="muted">请先处理原来的待付座位。</p>
          <template v-else>
            <p class="muted">按当前 Rebuy 标准领取 {{ seatResult.lateOffer.chips }} 筹码。补位算首次报名，不占用 Rebuy 次数。</p>
            <button class="c-primary" :disabled="seating" @click="confirmLateSeat">{{ seating ? '补位中…' : '确认补位 · 扣 ' + seatResult.lateOffer.cards + ' 张游戏卡' }}</button>
          </template>
        </template>
        <template v-else-if="currentSeat?.status===5"><p class="muted">换到这里后，原待付座位会自动释放，新座位重新开始五分钟待付倒计时。</p><button class="c-primary ghost" :disabled="seating" @click="openSeatBattle">{{ seating ? '换座中…' : '换到此座位' }}</button></template>
        <template v-else-if="seatResult.myPlayer?.status===0"><p class="muted">请核对桌号、座号后确认。提交时会重新检查座位。</p><button class="c-primary" :disabled="seating" @click="confirmSeat">{{ seating ? '确认中…' : '确认落座' }}</button></template>
        <template v-else><p class="muted">先保留这个座位，进入比赛后显示待付游戏卡；此步不会扣卡。</p><button class="c-primary ghost" :disabled="seating" @click="openSeatBattle">{{ seating ? '占座中…' : '查看比赛并报名' }}</button></template>
      </template><p v-else class="error">{{ seatResult.moveHint || '未找到当前门店开放落座的有效桌位，请联系工作人员。' }}</p>
    </div></div>
    <div v-if="drinkCardShortageOpen" class="c-modal-bg prompt-overlay" role="alertdialog" aria-modal="true" aria-labelledby="drink-card-shortage-title"><div class="c-modal prompt-modal">
      <h3 id="drink-card-shortage-title">酒卡余额不足</h3>
      <p>本单需要 {{ cardUnits(cartTotalUnits) }}，目前可用 {{ cardUnits(myAssets.drinkCardUnits) }}。请联系工作人员购买酒卡，到账后刷新资产再下单。</p>
      <button class="c-primary" @click="drinkCardShortageOpen=false">知道了</button>
    </div></div>
    <div v-if="seatRemovalNotice" class="c-modal-bg prompt-overlay" role="alertdialog" aria-modal="true" aria-labelledby="seat-removal-title"><div class="c-modal prompt-modal">
      <h3 id="seat-removal-title">座位已释放</h3>
      <p v-if="seatRemovalNotice==='DEALER_CANCELLED'">因待付游戏卡期间长时间未完成操作，荷官已取消你的占座。请咨询荷官；如需继续参加比赛，可重新选择空座。</p>
      <p v-else>待付游戏卡的五分钟保留时间已结束，座位已自动释放。如需继续参加比赛，请重新选择空座。</p>
      <button class="c-primary" @click="seatRemovalNotice=null">知道了</button>
    </div></div>
</template>

<style scoped>
.c-login{min-height:100vh;background:#050505;position:relative;z-index:1;padding-bottom:30px}.c-public{max-width:430px;margin:0 auto;padding:0 14px calc(86px + env(safe-area-inset-bottom,0px));overflow:hidden}.c-public .c-hero{margin-left:-14px;margin-right:-14px}.c-public .c-section{margin-top:16px}.public-welcome{margin-top:16px;position:relative;z-index:2}.public-welcome h2{font-size:20px;margin:5px 0}.public-welcome .c-primary{margin-top:14px}.login-modal-card{margin:0;max-width:430px;width:100%;max-height:90dvh;overflow:auto;position:relative;z-index:2}.c-public .c-bottom{max-width:430px}.c-login-hero{height:280px;overflow:hidden;position:relative}.c-login-hero img{width:100%;height:100%;object-fit:cover}.c-login-hero:after{content:"";position:absolute;inset:0;background:linear-gradient(180deg,transparent 50%,#050505 100%)}.c-login-card{margin:-70px 18px 0;position:relative;z-index:2;background:linear-gradient(160deg,#1c0d0f,#0b0b0b);border:1px solid #4a2024;border-radius:16px;padding:20px}.c-login-card h1{font-size:30px;margin:6px 0 3px}.c-login-card>p{font-size:11px;color:#b8aaa0;margin:0 0 12px}.c-field{margin-bottom:10px}.c-field>span{display:block;font-size:10px;color:#9a9288;margin-bottom:4px}.c-field input,.c-field select{width:100%;height:42px;border-radius:9px;border:1px solid #3a2a2b;background:#171514;color:#f4ede1;padding:0 11px;font-size:13px;outline:none}.c-field.code>div{display:flex;gap:7px}.c-field.code input{flex:1;min-width:0}.c-field.code button{border:1px solid #5a4a30;background:#1d1810;color:#d5ad74;border-radius:8px;padding:0 11px;font-size:11px;white-space:nowrap}.c-field.code button:disabled{opacity:.55}.c-primary{width:100%;min-height:44px;border:0;border-radius:9px;background:#ce4048;color:#fff;font-size:14px;font-weight:700;margin-top:8px}.c-primary.ghost{background:transparent;border:1px solid #5a4a30;color:#d5ad74}.debug{color:#d5ad74!important;font-size:11px}.error{color:#e0565f;font-size:11px}.privacy{font-size:9px;line-height:1.6;color:#6f6860;margin-top:9px}.privacy-link{border:0;background:transparent;color:#d5ad74;font-size:10px;padding:0 0 0 8px}.privacy-bg{position:fixed;inset:0;z-index:80;background:rgba(0,0,0,.88);display:grid;place-items:center;padding:24px}.privacy-modal{width:100%;max-width:360px;background:#151414;border:1px solid #4a2024;border-radius:14px;padding:20px}.privacy-modal h2{font-size:19px;text-align:center}.privacy-modal p{font-size:13px;line-height:1.8;color:#d8d0c4}.privacy-modal>div{display:grid;grid-template-columns:1fr 1fr;gap:10px;margin-top:16px}
.c-app{max-width:430px;margin:0 auto;min-height:100vh;padding:0 14px 86px;position:relative;background:#080808;overflow:hidden}.c-toast{position:fixed;left:50%;bottom:88px;transform:translateX(-50%);z-index:60;background:#1d1810;border:1px solid #d5ad74;color:#f1cf78;border-radius:999px;padding:8px 14px;font-size:11px;max-width:90%;text-align:center}
.password-success{display:flex;flex-direction:column;align-items:center;text-align:center;padding:12px 4px 4px;gap:8px}.password-success-icon{width:52px;height:52px;border-radius:50%;border:1px solid #3f7a56;background:#112118;color:#7fd6a0;display:grid;place-items:center;font-size:26px;font-weight:700;box-shadow:0 0 0 6px rgba(63,122,86,.12)}.password-success h3{margin:6px 0 0;font-size:19px;color:#f4ede1}.password-success p{margin:0;color:#b8aaa0;font-size:12px;line-height:1.7}.password-success .c-primary{margin-top:12px}.c-error{position:fixed;left:50%;bottom:calc(88px + env(safe-area-inset-bottom,0px));top:auto;transform:translateX(-50%);z-index:60;background:#2a1012;border:1px solid #6d262c;color:#f0a5a9;border-radius:8px;padding:7px 12px;font-size:11px;max-width:90%}.c-wm{position:fixed;inset:0;pointer-events:none;z-index:0;display:flex;align-items:center;justify-content:center;transform:rotate(-28deg);font-size:20px;color:rgba(206,64,72,.035);white-space:nowrap}.c-app>*:not(.c-wm):not(.c-bottom):not(.c-modal-bg):not(.profile-subpage){position:relative;z-index:1}
.c-hero{margin:0 -14px;height:280px;position:relative;overflow:hidden}.c-hero img{width:100%;height:100%;object-fit:cover}.c-hero:after{content:"";position:absolute;inset:0;background:linear-gradient(180deg,transparent 50%,#080808 100%)}.store-pill{position:absolute;left:14px;bottom:16px;z-index:2;background:rgba(10,10,10,.7);border:1px solid #ce4048;color:#f1cf78;border-radius:999px;padding:5px 10px;font-size:10px}
.c-card{background:#151414;border:1px solid #f5ebdb14;border-radius:12px;padding:14px;margin-bottom:10px}.member{display:flex;justify-content:space-between;gap:10px;margin-top:12px}.c-card.member{background:linear-gradient(90deg,rgba(5,5,5,.82) 0%,rgba(5,5,5,.56) 58%,rgba(5,5,5,.28) 100%),url('/sr-member.jpg') center/cover no-repeat;text-shadow:0 1px 4px rgba(0,0,0,.75);box-shadow:0 14px 34px rgba(0,0,0,.35)}.asset-not-opened{border-color:#5a4a30;background:#181410}.asset-not-opened b{font-size:13px;color:#e8c47a}.asset-not-opened p{font-size:10px;color:#9a9288;margin:5px 0 0;line-height:1.6}.member h2{font-size:18px;margin:3px 0;display:flex;align-items:center;gap:6px}.member h2 span{font-size:9px;color:#d5ad74;border:1px solid #5a4a30;border-radius:999px;padding:2px 6px}.member p{font-size:10px;color:#9a9288;margin:0}.member-balance{text-align:right}.member-balance small{display:block;font-size:9px;color:#9a9288}.member-balance b{display:block;font-size:20px;color:#f1cf78}.member-balance span{font-size:8px;color:#6f6860}.asset-summary{display:flex;justify-content:space-around;gap:12px;font-size:11px;color:#9a9288}.asset-summary b{color:#e8c47a;margin-left:4px}
.c-quick{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-bottom:10px}.quick-card{min-height:96px;position:relative;text-align:left;background:linear-gradient(140deg,#1c0e10,#0d0b0b);border:1px solid #4a2024;border-radius:12px;padding:12px;overflow:hidden}.quick-card b{font-size:14px;color:#f4ede1}.quick-card p{font-size:9px;color:#9a9288;margin:4px 0 0}.suit{position:absolute;right:-4px;bottom:-18px;font-size:62px;color:#ce4048;opacity:.4}.suit.gold{color:#d5ad74}.c-section{display:flex;justify-content:space-between;align-items:center;margin:14px 0 7px}.c-section h3{font-size:14px;margin:0;color:#ce4048}.c-section span{font-size:10px;color:#9a9288}
.muted{font-size:10px;color:#9a9288;line-height:1.7;margin:4px 0 0}.tag{font-size:8px;border:1px solid #3d3d3d;color:#9a9288;border-radius:999px;padding:2px 6px;white-space:nowrap}.tag.gold{color:#d5ad74;border-color:#5a4a30;background:#181410}.empty-battle-trigger{border:0;background:transparent;width:100%;min-height:48px;cursor:pointer;font:inherit}.no-battle-refresh-msg{font-size:11px;color:#d5ad74;margin:10px 0 0}.no-battle-actions{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:14px}.no-battle-actions .c-primary{margin-top:0}.c-empty{text-align:center;color:#6f6860;font-size:11px;padding:20px 0}.battle{display:flex;justify-content:space-between;align-items:center}.battle b{font-size:12px}
.c-title{text-align:center;font-size:17px;font-weight:700;padding:14px 0 12px;color:#f4ede1}.c-seg{display:grid;grid-template-columns:1fr 1fr;gap:6px;margin-bottom:8px}.c-seg.three{grid-template-columns:repeat(3,1fr)}.c-seg button{height:42px;border-radius:8px;border:1px solid #5a4a30;background:#171412;color:#9a9288;font-size:12px}.c-seg button.on{background:#2a1b14;color:#e8c47a;border-color:#d5ad74;font-weight:700}
.rank-head{margin:8px 0 10px}.rank-head h2{font-size:18px;margin:0}.rank-head p{font-size:9px;color:#9a9288;margin:4px 0 0}.rank-list{padding:4px 12px}.rank-row{display:flex;align-items:center;gap:8px;padding:10px 0;border-bottom:1px solid #ffffff0a}.rank-row:last-child{border-bottom:0}.rank-no{width:20px;text-align:center;font-size:13px;font-weight:800;color:#d5ad74}.rank-no.top{font-size:16px}.rank-avatar{width:34px;height:34px;border-radius:50%;background:linear-gradient(135deg,#3a1518,#171412);border:1px solid #5a4a30;display:grid;place-items:center;font-size:13px;color:#e8c47a}.rank-who{flex:1;min-width:0}.rank-who b{display:block;font-size:12px}.rank-who span{display:block;font-size:9px;color:#6f6860;margin-top:2px}.rank-score{text-align:right;font-size:12px;color:#e8c47a;font-weight:700}.rank-score small{display:block;font-size:8px;color:#6f6860;font-weight:400}
.season{background:linear-gradient(150deg,#250708,#100a0a);border-color:#3a1a1c}.season h2{font-size:26px;margin:6px 0 3px}.season p{font-size:10px;color:#9a9288;margin:0}.progress{height:5px;background:#0b0b0b;border-radius:3px;margin:10px 0 5px;overflow:hidden}.progress i{display:block;height:100%;background:linear-gradient(90deg,#ce4048,#d5ad74)}.season small{font-size:9px;color:#9a9288}
.c-tabs{display:flex;gap:2px;border-bottom:1px solid #2b2b2f;margin:12px 0}.c-tabs span{padding:8px 8px;font-size:10px;color:#9a9288;border-bottom:2px solid transparent}.c-tabs span.on{color:#f4ede1;border-bottom-color:#ce4048}.c-row{display:flex;align-items:center;justify-content:space-between;gap:8px;padding:8px 0;border-bottom:1px solid #ffffff0a;font-size:11px;color:#d8d0c4}.c-row:last-child{border-bottom:0}.c-row h3{font-size:13px;margin:0}.c-row b{color:#f1cf78}.c-row b.plus{color:#7fc79a}.add{width:24px;height:24px;border-radius:50%;border:0;background:#ce4048;color:#fff;font-weight:800}.mini{background:#b52a32;border:0;color:#fff;border-radius:4px;padding:3px 6px;font-size:9px}
.store-line{font-size:11px;color:#9a9288;margin-bottom:10px}.store-line b{color:#d5ad74}.profile-top{display:flex;align-items:center;gap:9px}.avatar{width:44px;height:44px;border-radius:50%;background:linear-gradient(135deg,#ce4048,#2a1114);display:grid;place-items:center;font-size:16px;font-weight:700;color:#fff}.profile-top h3{font-size:14px;margin:0}.profile-top .tag{margin-left:auto}.c-stats{display:grid;grid-template-columns:repeat(3,1fr);gap:7px;margin-top:11px}.c-stats div{background:#0e0d0d;border:1px solid #2b2b2f;border-radius:7px;padding:8px}.c-stats small{display:block;font-size:8px;color:#9a9288}.c-stats b{display:block;font-size:13px;margin-top:2px;color:#f1cf78}
.c-app>.c-bottom,.c-public>.c-bottom{position:fixed;left:50%;bottom:0;transform:translateX(-50%);width:100%;max-width:430px}.c-bottom{position:fixed;left:50%;bottom:0;transform:translateX(-50%);width:100%;max-width:430px;height:72px;background:#101012;border-top:1px solid #ffffff12;display:grid;grid-template-columns:repeat(5,1fr);align-items:center;padding-bottom:4px;z-index:10}.c-bottom button{border:0;background:transparent;color:#8a857c;display:flex;flex-direction:column;align-items:center;gap:2px;font-size:9px}.c-bottom button i{width:20px;height:20px;border:1px solid currentColor;border-radius:6px;display:grid;place-items:center;font-size:10px;font-style:normal}.c-bottom button.on{color:#ce4048}.c-bottom button.on i{border-color:#ce4048;background:rgba(206,64,72,.14)}
.c-modal-bg{position:fixed;inset:0;background:rgba(0,0,0,.78);backdrop-filter:blur(4px);display:flex;align-items:flex-end;justify-content:center;z-index:30}.c-modal{width:100%;max-width:430px;background:#141416;border-radius:16px 16px 0 0;border-top:1px solid #5a4a30;padding:16px;max-height:80vh;overflow:auto}.c-select{width:100%;min-height:44px;background:#171514;border:1px solid #5a4a30;border-radius:8px;color:#f4ede1;padding:0 10px;margin:8px 0}.battle-page{padding:24px 0 30px;min-height:100vh}.battle-page-head{justify-content:space-between;margin-bottom:20px}.battle-page h2{font-size:20px;margin:0 0 10px}.table-tabs{display:flex;gap:6px;overflow-x:auto;margin-top:12px}.table-tabs button{white-space:nowrap;padding:7px 12px;border:1px solid #4a2024;border-radius:7px;background:#0b0b0b;color:#b8aaa0}.table-tabs button.on{border-color:#d5ad74;color:#d5ad74}.c-table{margin-top:8px;padding:8px;background:#0b0b0b;border:1px solid #2b2b2f;border-radius:7px}.seats{display:grid;grid-template-columns:repeat(9,1fr);gap:3px;margin-top:6px}.seats span{background:#141416;border:1px solid #2b2b2f;border-radius:3px;text-align:center;font-size:7px;padding:4px 1px;overflow:hidden;text-overflow:ellipsis}.seats span.on{background:#2a1b14;border-color:#d5ad74;color:#d5ad74}.store-option{display:flex;width:100%;align-items:center;justify-content:space-between;text-align:left;gap:10px;padding:13px;margin:8px 0;background:#0b0b0b;border:1px solid #4a2024;border-radius:10px;color:#f4ede1}.store-option.current{border-color:#d5ad74}.store-option small{display:block;color:#9a9288;margin-top:5px;font-size:10px}.store-option strong{color:#d5ad74;font-size:11px;white-space:nowrap}.seat-place{font-size:18px;color:#f1cf78;font-weight:700}
.drink-menu{margin-top:10px}.drink-item{padding:10px 0;border-bottom:1px solid #ffffff0a}.drink-item:last-child{border-bottom:0}.drink-name{display:flex;justify-content:space-between;gap:8px}.drink-name b{font-size:13px}.drink-name small{color:#9a9288;font-size:10px}.drink-sku{display:flex;align-items:center;justify-content:space-between;gap:10px;padding:8px 0 0}.drink-sku>span{font-size:11px;color:#d8d0c4}.drink-sku small{display:block;color:#d5ad74;font-size:10px;margin-top:3px}.drink-sku .add:disabled{opacity:.35}.cart-spec{display:block;color:#d5ad74;margin-top:3px}.qty{display:flex;align-items:center;gap:7px}.qty button{width:26px;height:26px;border:1px solid #5a4a30;background:#171412;color:#f1cf78;border-radius:6px}.qty b{min-width:16px;text-align:center}.order-input{width:100%;box-sizing:border-box;background:#0e0d0d;border:1px solid #3a2a2b;border-radius:8px;color:#f4ede1;padding:10px;margin-top:8px;font-size:12px;resize:vertical}.order-row{padding:4px 0}.order-row+.order-row{border-top:1px solid #ffffff14;margin-top:6px;padding-top:8px}.my-live-state{margin-top:10px;border-color:#5a4a30}.battle-log span{max-width:75%}.battle-log small{display:block;margin-top:3px;line-height:1.5}.battle-log b{color:#e8c47a;white-space:nowrap}

/* P08：窄屏、安全区、键盘视口与离线状态。 */
.c-login,.c-app,.battle-page{min-height:100dvh}.c-app{padding-bottom:calc(86px + env(safe-area-inset-bottom,0px))}.c-offline{position:relative;z-index:3;margin:10px 14px;padding:10px 12px;border:1px solid #8a6a2f;border-radius:8px;background:#2a241b;color:#f1cf78;font-size:11px;line-height:1.6}.c-login>.c-offline{margin-top:-34px}
.c-primary,.c-seg button,.c-field.code button,.table-tabs button,.c-bottom button,.add,.qty button,.mini,.st-btn.sm{min-height:48px}.st-btn.sm{min-width:48px}.c-field input,.c-field select{box-sizing:border-box;height:48px}.c-select{min-height:48px}.c-field select{width:100%;height:48px;border-radius:9px;border:1px solid #3a2a2b;background:#171514;color:#f4ede1;padding:0 11px;font-size:13px}.c-field select:disabled{opacity:.55}.add{width:48px;height:48px;flex:0 0 48px}.qty button{width:48px;height:48px}.mini{min-width:48px;padding:8px}.privacy-link{min-width:48px;min-height:48px;display:inline-flex;align-items:center;justify-content:center}.store-pill{min-height:48px}.battle-link{width:100%;box-sizing:border-box;min-height:48px;color:#f4ede1;text-align:left}
.c-bottom{height:calc(72px + env(safe-area-inset-bottom,0px));padding-bottom:calc(4px + env(safe-area-inset-bottom,0px))}.c-toast{bottom:calc(88px + env(safe-area-inset-bottom,0px))}.c-app>.c-modal-bg{position:fixed}.c-modal{box-sizing:border-box;max-height:80dvh;padding-bottom:calc(16px + env(safe-area-inset-bottom,0px));scroll-padding-block:16px calc(96px + env(safe-area-inset-bottom,0px));overscroll-behavior:contain}.seats span{min-height:48px;display:flex;align-items:center;justify-content:center;padding:4px;font-size:10px;white-space:nowrap}.order-input{box-sizing:border-box;min-height:48px;scroll-margin-bottom:96px}
@media(max-width:380px){.c-app{padding-left:12px;padding-right:12px}.c-hero{margin-left:-12px;margin-right:-12px}.drink-sku{gap:6px}.qty{gap:4px}.c-row{flex-wrap:wrap}}
@media(max-height:600px){.c-modal{max-height:calc(100dvh - 12px);border-radius:12px 12px 0 0}}

/* Customer battle table page */
.battle-page{max-width:430px;margin:0 auto;min-height:100dvh;background:#070707;padding:10px 14px calc(96px + env(safe-area-inset-bottom,0px));overflow:hidden}
.battle-shell{position:relative}
.battle-toolbar{display:flex;align-items:stretch;gap:8px;margin:2px 0 10px;background:linear-gradient(120deg,#1d1512,#0b0b0b);border:1px solid #4b3328;border-radius:12px;padding:12px}
.battle-toolbar-meta{flex:1;min-width:0}.battle-toolbar-title{display:flex;align-items:center;gap:7px;flex-wrap:wrap}.battle-toolbar-title b{font-size:17px;color:#f3e6d5}.battle-toolbar-title strong{font-size:15px;color:#e6d2b1;font-weight:600}.battle-state{font-size:10px;color:#d5ad74;border:1px solid #6d5233;border-radius:4px;padding:2px 6px}.battle-toolbar-stats{display:flex;gap:12px;margin-top:8px;color:#a99b8c;font-size:11px}.battle-toolbar-stats span{white-space:nowrap}.battle-icon-btn{width:48px;min-width:48px;border:1px solid #4d3b2d;border-radius:8px;background:#0d0c0b;color:#d5ad74;font-size:22px;display:grid;place-items:center}.battle-icon-btn svg{width:23px;height:23px;fill:none;stroke:currentColor;stroke-width:1.8;stroke-linecap:round;stroke-linejoin:round}.battle-icon-btn:disabled{opacity:.45}
.battle-room-tabs{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:7px;margin-bottom:10px}.battle-room-tab{min-width:0;display:flex;flex-direction:column;align-items:flex-start;gap:5px;padding:9px 10px;border:1px solid #4a3028;border-radius:9px;background:#100d0d;color:#d8cbbd;text-align:left}.battle-room-tab b{font-size:13px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.battle-room-tab.on{border-color:#d5ad74;box-shadow:0 0 0 1px #d5ad7466 inset;background:#1b1410;color:#f4ede1}.battle-room-tab.on b{color:#f1cf78}.battle-room-tab .room-active{color:#e6c37b;font-size:10px;line-height:1.3}.battle-room-tab .room-active small{display:block;color:#a79a8b;font-size:9px}.battle-room-tab .room-idle{color:#7f766d;font-size:10px}
.battle-seat-stage.ten .battle-seat{width:56px;min-height:78px;padding:7px 2px 4px}.battle-seat-stage.ten .battle-seat-avatar{width:27px;height:27px}.battle-seat-stage.ten .battle-seat-name{font-size:9px;min-height:21px}.battle-seat-stage.ten .battle-seat-no{width:18px;height:18px;font-size:9px}.battle-seat-stage{position:relative;height:min(610px,150vw);min-height:500px;border-radius:18px;background:radial-gradient(ellipse at 50% 48%,#4b2020 0%,#241313 32%,#100909 64%,#070707 100%);border:1px solid #3b211c;box-shadow:inset 0 0 45px #000;overflow:hidden}
.battle-table-bg{position:absolute;left:50%;top:53%;width:66%;height:31%;transform:translate(-50%,-50%);border-radius:50%;background:radial-gradient(ellipse at center,#321414 0%,#1b1111 55%,#0b0808 100%);border:8px solid #8d5d37;box-shadow:0 0 0 4px #2c1712,0 0 0 9px #704a31,0 16px 34px #000,inset 0 0 30px #000;display:grid;place-items:center}
.battle-table-logo{font-family:Georgia,serif;font-weight:900;font-size:64px;line-height:1;color:#b22a2c;text-shadow:0 0 18px #e03a3e88;transform:skewY(-4deg);letter-spacing:-6px;opacity:.9}.battle-dealer{position:absolute;left:50%;top:34%;transform:translate(-50%,-50%);border:1px solid #8f6a40;background:#0c0b0a;color:#e9c882;border-radius:6px;padding:9px 12px;font-size:10px;letter-spacing:1px;z-index:3;box-shadow:0 4px 16px #000}
.battle-seat{position:absolute;transform:translate(-50%,-50%);width:64px;min-height:82px;border:1px solid #4d3322;border-radius:9px;background:linear-gradient(180deg,#1b1411,#0b0908);color:#b9aa98;padding:8px 3px 5px;display:flex;flex-direction:column;align-items:center;gap:3px;z-index:2;box-shadow:0 4px 12px #0008}.battle-seat.busy{border-color:#9d7442;background:linear-gradient(180deg,#2b1c13,#100c09);color:#f2d79f}.battle-seat.me{border-color:#e7c276;box-shadow:0 0 0 1px #e7c276,0 0 18px #d4a64c55}.battle-seat-no{position:absolute;left:-4px;top:-3px;width:20px;height:20px;border-radius:50%;background:#d5ad74;color:#1b130b;font-size:10px;font-weight:800;display:grid;place-items:center;border:2px solid #0b0908}.battle-seat-avatar{width:30px;height:30px;display:grid;place-items:center;border-radius:50%;background:#2b2018;color:#d5ad74;overflow:hidden;font-size:16px;margin-top:2px}.battle-seat-avatar img{width:100%;height:100%;object-fit:cover}.battle-seat-chair{font-size:18px;line-height:1}.battle-seat-name{font-size:10px;line-height:1.18;max-width:100%;min-height:23px;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;word-break:break-all;text-align:center}.battle-seat.busy .battle-seat-name{color:#f1dfba}
.battle-idle-hint{position:absolute;left:50%;top:62%;transform:translate(-50%,-50%);text-align:center;color:#d9c7aa;font-size:15px;line-height:1.7;z-index:4}.battle-idle-hint small{font-size:10px;color:#938473}.battle-seat-stage.idle .battle-seat{opacity:.72}
.battle-detail-card{margin-top:12px;background:#12100f;border:1px solid #3f2d25;border-radius:12px;padding:14px}.battle-detail-head{display:flex;justify-content:space-between;gap:10px;align-items:flex-start}.battle-detail-head b{font-size:15px;color:#f4ede1}.battle-detail-head p{font-size:10px;color:#9d9184;margin:5px 0 0}.battle-muted{font-size:11px;color:#a99b8d;line-height:1.7;margin:7px 0}.battle-live-state,.battle-package,.battle-logs{border-top:1px solid #33251f;margin-top:10px;padding-top:10px}.battle-live-state .c-row,.battle-logs .c-row{display:flex;justify-content:space-between;gap:8px;align-items:center}.battle-links{display:flex;gap:8px;margin-top:9px}.battle-link-btn{flex:1;min-height:44px;border:1px solid #5a4a30;border-radius:8px;background:#171310;color:#d5ad74;font-size:11px}.battle-link-btn:disabled{opacity:.5}.battle-actions{position:fixed;left:50%;bottom:0;transform:translateX(-50%);width:100%;max-width:430px;display:flex;gap:8px;padding:10px 14px calc(12px + env(safe-area-inset-bottom,0px));background:#080808;border-top:1px solid #2b211b;z-index:20;box-sizing:border-box}.battle-actions button{min-height:50px;border-radius:8px;font-size:14px;font-weight:700}.battle-action-secondary{flex:1;border:1px solid #5a4a30;background:#12100e;color:#d8c6aa}.battle-action-primary{flex:1.45;border:1px solid #e0bc78;background:linear-gradient(180deg,#e8ca87,#b58b43);color:#21170d}.battle-action-primary:disabled{opacity:.55}.battle-actions .battle-action-secondary:only-child{flex:1}.scan-choice .c-row{border-bottom:0}.scan-choice-primary{width:100%;display:flex;align-items:center;gap:12px;text-align:left;border:1px solid #d5ad74;border-radius:10px;background:#211810;color:#f1cf78;padding:14px;margin:12px 0}.scan-choice-primary .scan-choice-icon{width:44px;height:44px;display:grid;place-items:center;border:1px solid #d5ad74;border-radius:10px;font-size:24px}.scan-choice-primary b{display:block;font-size:14px}.scan-choice-primary small{display:block;color:#b8a27b;font-size:10px;margin-top:4px}.scan-choice-secondary{width:100%;min-height:48px;border:1px solid #4a3a32;border-radius:9px;background:#151210;color:#d8c6aa;font-size:12px}.scan-choice p.muted{text-align:center}
@media(max-width:380px){.battle-page{padding-left:10px;padding-right:10px}.battle-toolbar{padding:10px}.battle-toolbar-title b{font-size:15px}.battle-toolbar-title strong{font-size:13px}.battle-icon-btn{width:44px;min-width:44px}.battle-seat{width:58px;min-height:72px}.battle-room-tab{padding:8px 7px}.battle-table-logo{font-size:52px}}

.battle-seat.pending{border-color:#ef9b3d;background:linear-gradient(180deg,#392213,#140e09);color:#ffd29b}.battle-seat-pending-dot{width:9px;height:9px;border-radius:50%;background:#ff9d33;box-shadow:0 0 0 2px #2a170b,0 0 8px #ff9d33;flex:none}.seat-pending-tag{background:#44250e;color:#ffbd75;border:1px solid #c8782b}
.battle-status-modal{box-sizing:border-box;max-height:calc(100dvh - 48px);padding-bottom:calc(20px + env(safe-area-inset-bottom,0px))}.battle-status-modal .battle-detail-card{margin-top:10px}
.battle-menu-button{width:100%;min-height:48px;margin:8px 0;border:1px solid #8c6a3b;border-radius:8px;background:#241a11;color:#f0c77e;font-size:13px;font-weight:700;display:flex;align-items:center;justify-content:space-between;padding:0 14px}.battle-menu-button span{font-size:24px;font-weight:400}.package-menu-bg{z-index:42}.package-menu-modal{box-sizing:border-box;max-height:calc(100dvh - 48px);padding-bottom:calc(20px + env(safe-area-inset-bottom,0px))}.package-menu-item{width:100%;min-height:68px;display:flex;align-items:center;justify-content:space-between;gap:10px;text-align:left;margin-top:10px;padding:12px;border:1px solid #5a4a30;border-radius:9px;background:#1b1510;color:#f0e0c8}.package-menu-item.chosen{border-color:#d5ad74;background:#2b1d11}.package-menu-item b,.package-menu-item small{display:block}.package-menu-item b{font-size:13px}.package-menu-item small{margin-top:5px;color:#b7a58d;font-size:10px}.package-menu-item strong{white-space:nowrap;color:#f1cf78;font-size:13px}
.battle-seat.playing{border-color:#4caf73;background:linear-gradient(180deg,#142b20,#0b1510);box-shadow:0 0 0 1px #3b8e5d,0 0 16px #36b86b55}.battle-seat-playing-dot{width:9px;height:9px;border-radius:50%;background:#62d988;box-shadow:0 0 0 2px #102218,0 0 8px #62d988;flex:none}.battle-seat-playing-text{color:#79dea0;font-size:8px;line-height:1}
.current-battle-float{position:fixed!important;right:max(12px,calc((100vw - 430px)/2 + 12px));bottom:calc(84px + env(safe-area-inset-bottom,0px));z-index:20!important;display:flex;flex-direction:column;gap:2px;align-items:flex-start;max-width:min(210px,55vw);padding:10px 13px;border:1px solid #d5ad74;border-radius:12px;background:#241b11;color:#f1cf78;box-shadow:0 8px 24px #000a;text-align:left}.current-battle-float b{font-size:12px}.current-battle-float small{font-size:10px;color:#c8b89c;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:100%}

.package-checkout-bg{z-index:44}.online-payment-bg{z-index:45}.package-checkout-summary{display:flex;align-items:flex-start;justify-content:space-between;gap:12px;margin:12px 0 4px;padding:12px;border:1px solid #5a4a30;border-radius:10px;background:#1b1510}.package-checkout-summary b{display:block;color:#f4ede1;font-size:15px}.package-checkout-summary small{display:block;color:#b7a58d;font-size:10px;margin-top:5px}.package-checkout-summary strong{color:#f1cf78;font-size:18px;white-space:nowrap}.package-checkout-modal .c-primary{margin-top:10px}
.online-payment-summary{display:flex;align-items:center;justify-content:space-between;gap:12px;margin:12px 0 4px;color:#e8d6bb}.online-payment-summary span{color:#f1cf78;font-weight:700}.online-payment-state{margin:10px 0 4px;font-size:16px;font-weight:700;color:#f1cf78}.online-payment-success{color:#8fd09c;font-weight:700}.online-payment-modal .c-primary{margin-top:10px}
.phone-check{margin:12px 0}.phone-check .muted{font-size:12px;line-height:1.6;margin:6px 0}.phone-check .privacy-link{min-height:40px}.phone-check .c-field input{min-width:0}
</style>
<style scoped>
.prompt-overlay{z-index:100;align-items:center;padding:20px;box-sizing:border-box}
.prompt-modal{border:1px solid #5a4a30;border-radius:14px;max-width:390px;box-shadow:0 16px 40px #000b}
.prompt-modal h3{font-size:17px;color:#f4ede1;margin:0 0 10px}
.prompt-modal p{font-size:13px;line-height:1.7;color:#cfc7bb;margin:0 0 16px}
</style>
<style scoped>
.register-card{width:100%;max-width:390px;background:linear-gradient(160deg,#1c0d0f,#0b0b0b);border:1px solid #4a2024;border-radius:16px;padding:20px;max-height:90dvh;overflow:auto}.register-head{display:flex;justify-content:space-between;align-items:flex-start;gap:10px}.register-head h2{font-size:22px;margin:4px 0 0;color:#f4ede1}.register-close{width:36px;height:36px;border:1px solid #4a3a3a;background:transparent;color:#b8aaa0;border-radius:50%;font-size:20px}.register-desc{font-size:11px;color:#9a9288;line-height:1.7;margin:8px 0 14px}.register-avatar-row{display:flex;align-items:center;gap:14px;margin-bottom:16px}.register-avatar{width:72px;height:72px;border-radius:50%;border:1px solid #5a4a30;background:#171514;display:grid;place-items:center;color:#d5ad74;font-size:24px;overflow:hidden;flex:0 0 72px}.register-avatar img{width:100%;height:100%;object-fit:cover}.register-upload{display:inline-flex;align-items:center;justify-content:center;min-height:44px;padding:0 14px;border:1px solid #5a4a30;border-radius:9px;color:#d5ad74;font-size:12px;cursor:pointer}.register-upload input{display:none}.register-avatar-row p{margin:6px 0 0;font-size:10px}.register-agree{display:flex;align-items:center;gap:8px;font-size:11px;color:#b8aaa0;margin:10px 0}.register-agree input{width:18px;height:18px;accent-color:#ce4048}.register-back{display:block;width:100%;border:0;background:transparent;color:#9a9288;font-size:11px;padding:12px 0 2px}.crop-bg{position:fixed;inset:0;z-index:100;background:rgba(0,0,0,.9);display:grid;place-items:center;padding:20px}.crop-card{width:100%;max-width:360px;background:#141416;border:1px solid #4a2024;border-radius:14px;padding:16px}.crop-head{display:flex;justify-content:space-between;align-items:flex-start}.crop-head h3{font-size:17px;margin:4px 0 10px;color:#f4ede1}.crop-close{width:34px;height:34px;border:1px solid #4a3a3a;background:transparent;color:#b8aaa0;border-radius:50%;font-size:18px}.crop-stage{width:280px;height:280px;max-width:100%;position:relative;margin:8px auto;overflow:hidden;background:#050505;border:1px solid #5a4a30;touch-action:none;cursor:grab;border-radius:8px}.crop-stage img{position:absolute;transform:translate(-50%,-50%);user-select:none;pointer-events:none;max-width:none}.crop-mask{position:absolute;inset:0;pointer-events:none;border:2px solid rgba(201,170,110,.85);border-radius:8px;box-shadow:0 0 0 999px rgba(0,0,0,.35) inset}.crop-controls{display:flex;align-items:center;gap:8px;margin-top:8px;font-size:10px;color:#9a9288}.crop-controls input{flex:1;accent-color:#ce4048}.crop-hint{font-size:10px;color:#9a9288;line-height:1.6;text-align:center;margin:7px 0}.crop-actions{display:flex;gap:8px}.crop-actions button{flex:1;min-height:44px;border:1px solid #4a3a3a;border-radius:8px;background:#171514;color:#d8d0c4;font-size:12px}.crop-actions .primary{background:#ce4048;border-color:#ce4048;color:#fff;font-weight:700}.agreement-page{position:fixed;inset:0;z-index:95;background:#080808;display:flex;flex-direction:column;max-width:430px;margin:0 auto;padding-bottom:env(safe-area-inset-bottom,0px)}.agreement-head{display:flex;align-items:center;justify-content:space-between;padding:12px 14px;border-bottom:1px solid #ffffff12;color:#f4ede1;background:#080808;position:sticky;top:0;z-index:2}.agreement-head button{border:0;background:transparent;color:#d5ad74;font-size:12px;padding:8px 0;min-width:52px;text-align:left}.agreement-head b{font-size:14px}.agreement-head span{width:52px}.agreement-body{overflow:auto;padding:14px 18px 24px;flex:1;color:#b8aaa0;font-size:12px;line-height:1.85}.agreement-body h1{font-size:22px;color:#f4ede1;margin:4px 0 16px}.agreement-body h2{font-size:13px;color:#d5ad74;margin:18px 0 6px}.agreement-body p{margin:0 0 8px}.agreement-footer{padding:10px 14px calc(12px + env(safe-area-inset-bottom,0px));border-top:1px solid #ffffff12;background:#080808}.agreement-footer .c-primary{margin-top:0}.agreement-link{border:0;background:transparent;color:#d5ad74;font-size:11px;padding:0;text-decoration:underline}.profile-card .avatar img{width:100%;height:100%;object-fit:cover;border-radius:50%}.c-login-card.login-modal-card{margin:0;max-width:430px;width:100%;max-height:90dvh;overflow:auto}
@media(max-width:380px){.c-public{padding-left:12px;padding-right:12px}.c-public .c-hero{margin-left:-12px;margin-right:-12px}}

</style>

<style scoped>
.service-page{padding-bottom:84px}
.c-toast.service-toast,.c-error.service-toast{bottom:calc(164px + env(safe-area-inset-bottom,0px))}
.service-head{padding:16px 0 12px;text-align:center}
.service-head h2{font-size:19px;margin:0;color:#f4ede1;letter-spacing:.04em}
.service-head p{font-size:10px;color:#9a9288;margin:5px 0 0}
.service-balance{display:flex;align-items:center;gap:4px;padding:11px 12px;margin-bottom:10px;border:1px solid #3b2423;border-radius:14px;background:linear-gradient(105deg,#2a1417,#17100f)}
.service-balance-item{flex:1;min-width:0;display:flex;align-items:baseline;justify-content:center;gap:6px;white-space:nowrap}
.service-balance-item small{font-size:10px;color:#a3978c}
.service-balance-item b{font-size:15px;color:#df4b54;font-weight:800}
.service-balance-item em{font-style:normal;font-size:9px;color:#8e8177}
.service-refresh{width:38px;height:38px;flex:0 0 38px;border:0;border-radius:50%;background:transparent;color:#d24d56;font-size:23px;display:grid;place-items:center;padding:0}
.service-refresh:disabled{opacity:.6}
.service-refresh .spin{display:inline-block;animation:service-spin .8s linear infinite}
@keyframes service-spin{to{transform:rotate(360deg)}}
.service-location{display:flex;align-items:center;justify-content:space-between;gap:8px;margin-bottom:10px;padding:9px 12px;border:1px solid #332522;border-radius:10px;background:#100e0e;font-size:10px;color:#9a9288}
.service-location>div{display:flex;align-items:center;gap:8px;min-width:0}
.service-location>div b{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.service-return{flex:none;min-height:40px;padding:0 12px;border:1px solid #6b4c2e;border-radius:999px;background:#1a130e;color:#e8c47a;font-size:10px}
.service-location b{color:#d5ad74;font-size:11px}
.service-layout{display:grid;grid-template-columns:76px minmax(0,1fr);gap:10px;align-items:start}
.service-cats{display:flex;flex-direction:column;gap:8px;position:sticky;top:8px}
.service-cat{min-height:68px;width:100%;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:5px;padding:7px 2px;border:1px solid #2c2220;border-radius:12px;background:linear-gradient(160deg,#141111,#0d0c0c);color:#a99b8c;font-size:10px;line-height:1.2}
.service-cat svg{width:24px;height:24px;color:#8f7a58}
.service-cat span{white-space:nowrap}
.service-cat.on{border-color:#d5ad74;background:linear-gradient(145deg,#4a2119 0%,#2a1411 60%,#1a1010 100%);color:#f2d08b;box-shadow:0 0 0 1px #d5ad7455,0 8px 20px #0006}
.service-cat.on svg{color:#e7bd6e}
.service-cat-empty{font-size:10px;color:#9a9288;text-align:center;padding:12px 0}
.service-items{min-width:0}
.service-card{display:flex;align-items:stretch;gap:10px;width:100%;box-sizing:border-box;padding:10px;margin-bottom:10px;border:1px solid #352622;border-radius:14px;background:linear-gradient(145deg,#181313,#100d0d);color:#f4ede1;text-align:left;box-shadow:0 6px 18px #00000033}
button.service-card{appearance:none;cursor:pointer;font:inherit}
.service-card-art{width:74px;height:74px;flex:0 0 74px;border:1px solid #4a3526;border-radius:11px;overflow:hidden;background:radial-gradient(circle at 50% 32%,#39241a,#100c0a 75%);display:grid;place-items:center;color:#c9a25a}
.service-card-art img{width:100%;height:100%;object-fit:cover;display:block}
.service-card-art svg{width:56px;height:56px}
.service-card-body{display:flex;flex-direction:column;min-width:0;flex:1}
.service-card-head{display:flex;align-items:flex-start;justify-content:space-between;gap:6px}
.service-card-head h4{margin:0;font-size:14px;line-height:1.3;color:#f4ede1;font-weight:700}
.service-pos-tag{font-size:8px;color:#d5ad74;border:1px solid #5a4230;border-radius:999px;padding:1px 5px;flex:none;margin-top:1px}
.service-card-desc{font-size:10px;line-height:1.5;color:#9c9085;margin:5px 0 8px;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}
.service-card-foot{display:flex;align-items:center;justify-content:space-between;gap:8px;margin-top:auto}
.service-price{font-size:18px;line-height:1.2;color:#f1cf78;font-weight:800}
.service-plus{width:40px;height:40px;flex:0 0 40px;display:grid;place-items:center;border:1px solid #d5ad74;border-radius:50%;background:#1c140e;color:#f1cf78;font-size:21px;line-height:1;padding:0}
.service-plus:disabled{opacity:.35}
.service-sku{display:flex;align-items:center;gap:6px;margin-top:2px;padding-top:5px;border-top:1px dashed #30231f}
.service-sku-name{flex:1;min-width:0;font-size:10px;color:#cfc2b2;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.service-sku-price{font-size:10px;color:#d5ad74;white-space:nowrap}
.service-sku .service-plus{width:36px;height:36px;flex-basis:36px;font-size:19px}
.service-empty{text-align:center;padding:38px 11px;border:1px dashed #3a2a25;border-radius:12px;color:#8f8277;font-size:11px;background:#0d0c0c}
.service-package-hint{margin:2px 0 10px;padding:9px 10px;border:1px solid #3a2a24;border-radius:9px;background:#120f0d;color:#a99a8b;font-size:9px;line-height:1.6}
.service-cart-bar{position:fixed;left:50%;bottom:calc(72px + env(safe-area-inset-bottom,0px));transform:translateX(-50%);width:calc(100% - 28px);max-width:402px;box-sizing:border-box;display:flex;align-items:center;justify-content:space-between;gap:8px;padding:9px 12px;border:1px solid #765533;border-radius:15px;background:linear-gradient(95deg,#1c1311,#151010);box-shadow:0 12px 30px #000a;z-index:11}
.service-cart-summary{display:flex;align-items:center;gap:9px;border:0;background:transparent;color:inherit;padding:0;min-width:0;text-align:left}
.service-cart-summary:disabled{opacity:.7}
.service-cart-icon{position:relative;width:40px;height:40px;flex:0 0 40px;border:1px solid #9d773e;border-radius:50%;display:grid;place-items:center;color:#e0b664}
.service-cart-icon svg{width:22px;height:22px}
.service-cart-icon em{position:absolute;right:-4px;top:-4px;min-width:17px;height:17px;border-radius:999px;background:#ce4048;color:#fff;font-size:9px;font-style:normal;display:grid;place-items:center;padding:0 4px;box-sizing:border-box}
.service-cart-total{min-width:0}
.service-cart-total small{display:block;font-size:9px;color:#9a9288;margin-bottom:2px}
.service-cart-total b{display:block;font-size:14px;color:#f1cf78;white-space:nowrap}
.service-cart-confirm{min-width:112px;min-height:46px;border:0;border-radius:999px;background:linear-gradient(90deg,#d54d55,#b9353f);color:#fff;font-size:13px;font-weight:800;padding:0 18px}
.service-cart-confirm:disabled{background:#3a3a3c;color:#8b8b8d}
.service-cart-modal{box-sizing:border-box}
.service-cart-line{display:flex;align-items:center;gap:8px;padding:9px 0;border-top:1px solid #ffffff0a}
.service-cart-line-main{flex:1;min-width:0}
.service-cart-line-main b{display:block;font-size:12px;color:#f4ede1}
.service-cart-line-main small{display:block;font-size:9px;color:#d5ad74;margin-top:4px}
.service-package-modal{box-sizing:border-box}
.service-package-display{display:flex;align-items:center;gap:12px;margin:10px 0 12px}
.service-package-display .service-card-art{width:84px;height:84px;flex-basis:84px}
.service-package-display h2{font-size:19px;margin:0 0 4px}
.service-package-display p{font-size:11px;color:#b8aaa0;margin:0 0 7px}
.service-package-bags{display:flex;justify-content:space-between;gap:8px;margin:12px 0;padding:10px;border:1px solid #342521;border-radius:9px;background:#100e0d;color:#9a9288;font-size:10px}
.service-package-bags b{display:block;color:#f1cf78;margin-top:4px;font-size:12px}
@media(max-width:380px){.service-layout{grid-template-columns:68px minmax(0,1fr);gap:8px}.service-cat{min-height:62px;font-size:9px}.service-cat svg{width:21px;height:21px}.service-card-art{width:64px;height:64px;flex-basis:64px}.service-card-art svg{width:48px;height:48px}.service-card{padding:8px;gap:8px}.service-card-head h4{font-size:13px}.service-price{font-size:16px}.service-cart-confirm{min-width:96px}.service-cart-bar{padding:8px 10px}.service-cart-total b{font-size:13px}.service-cart-icon{width:36px;height:36px;flex-basis:36px}}
</style>
<style scoped>
.profile-entry-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px;margin:12px 0 14px}
.profile-entry{position:relative;min-width:0;min-height:82px;box-sizing:border-box;display:flex;flex-direction:column;align-items:flex-start;justify-content:center;gap:4px;padding:12px 12px 12px 46px;border:1px solid #3d2926;border-radius:12px;background:linear-gradient(145deg,#191313,#100e0e);color:#e8ddcf;text-align:left}
.profile-entry.on{border-color:#d5ad74;background:linear-gradient(145deg,#2c1c15,#15100e);box-shadow:0 0 0 1px #d5ad7433 inset}
.profile-entry-suit{position:absolute;left:14px;top:50%;transform:translateY(-50%);font-size:26px;line-height:1;color:#d5ad74}
.profile-entry-suit.red{color:#ce4048}.profile-entry b{font-size:13px;color:#f4ede1}.profile-entry small{max-width:100%;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;font-size:9px;color:#9a9288}
.profile-subpage{position:fixed;top:0;bottom:0;left:50%;transform:translateX(-50%);z-index:20;width:100%;max-width:430px;box-sizing:border-box;margin:0;padding:0 14px calc(28px + env(safe-area-inset-bottom,0px));overflow-y:auto;overscroll-behavior:contain;background:#080808}
.profile-panel-head{display:grid;grid-template-columns:72px minmax(0,1fr) 72px;align-items:center;min-height:52px;margin-bottom:6px;border-bottom:1px solid #ffffff0a}
.profile-subpage-head{position:sticky;top:0;z-index:2;min-height:calc(60px + env(safe-area-inset-top,0px));padding-top:env(safe-area-inset-top,0px);box-sizing:border-box;margin-bottom:10px;background:#080808}
.profile-panel-head h3{margin:0;text-align:center;font-size:15px;color:#f4ede1}.profile-panel-head>span{text-align:right;font-size:10px;color:#9a9288}.profile-panel-head .privacy-link{justify-self:end}
.profile-panel-back{min-width:64px;min-height:48px;display:inline-flex;align-items:center;padding:0;border:0;background:transparent;color:#d5ad74;text-align:left;font-size:13px}
.profile-gifts{padding:4px 14px}.profile-gift{border-bottom:1px solid #ffffff0c}.profile-gift:last-of-type{border-bottom:0}
.profile-gift summary{min-height:62px;display:flex;align-items:center;justify-content:space-between;gap:10px;cursor:pointer;list-style:none}.profile-gift summary::-webkit-details-marker{display:none}
.profile-gift summary>span{display:flex;flex-direction:column;gap:5px;min-width:0}.profile-gift summary b{font-size:12px;color:#f4ede1}.profile-gift summary small{font-size:10px;color:#d5ad74;overflow-wrap:anywhere}.profile-gift summary em{font-style:normal;flex:none}
.profile-gift-detail{padding:0 0 14px;color:#bdb1a3;font-size:11px;line-height:1.75}.profile-gift-detail p{margin:5px 0;overflow-wrap:anywhere}.profile-gift-detail ul{margin:5px 0;padding-left:20px}.profile-gift-detail strong{color:#f1cf78}
.profile-settings-person{display:flex;align-items:center;gap:12px;margin-bottom:10px}.profile-settings-person>div:last-child{min-width:0}.profile-settings-person b{display:block;font-size:15px;color:#f4ede1;overflow-wrap:anywhere}.profile-settings-person small{display:block;margin-top:4px;font-size:10px;color:#9a9288}
.profile-logout{margin-top:12px}.profile-logout .c-primary{margin-top:0}
.profile-edit-avatar{display:flex;align-items:center;gap:14px;margin:14px 0 18px}.profile-edit-avatar>div:last-child{min-width:0}.profile-edit-avatar .register-upload{max-width:100%;text-align:center}.profile-edit-avatar .register-upload:has(input:disabled){opacity:.55;cursor:not-allowed}
@media(max-width:380px){.profile-entry-grid{gap:8px}.profile-entry{padding-left:40px}.profile-entry-suit{left:11px}.profile-edit-avatar{gap:10px}.profile-edit-avatar .register-avatar{width:64px;height:64px;flex-basis:64px}.profile-edit-avatar .register-upload{padding:0 10px;font-size:11px}}
.privacy-bg.captcha-layer{z-index:110;background:rgba(0,0,0,.7);backdrop-filter:blur(3px);overflow:auto;padding:16px}
.captcha-card{box-sizing:border-box;width:min(100%,340px);padding:22px 18px;background:#1a1313;border:1px solid #603036;border-radius:16px;text-align:center;color:#f9f1e6}
.captcha-card h2{font-size:19px;margin:0}
.captcha-card p{font-size:13px;color:#c7b9ad;margin:8px 0 0}
.captcha-card .captcha-error{color:#ff969b}
.picture-code{display:flex;align-items:center;justify-content:center;gap:14px;width:100%;border:0;background:none;font-size:13px;color:#e1bc7c;margin:18px 0 14px}
.picture-code img{width:144px;max-width:68%;border-radius:8px}
.captcha-card input{box-sizing:border-box;width:100%;height:48px;border-radius:9px;border:1px solid #694d37;background:#0e0c0c;color:#fff;text-align:center;font-size:21px;letter-spacing:.35em;outline-color:#d5ad74}
.captcha-card input::placeholder{font-size:15px;letter-spacing:normal}
.captcha-actions{display:grid;grid-template-columns:2fr 3fr;gap:10px;margin-top:18px}
.captcha-actions button{margin:0;font-size:15px}
</style>
