<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { customerLogin, customerLogout, customerMe, customerSms, http, type ApiResult } from '@somtop/api-client'

const token = ref(sessionStorage.getItem('somtop.accessToken') || '')
const phone = ref('13800000000')
const code = ref('123456')
const initialParams = new URLSearchParams(location.search)
const storeId = ref(Number(initialParams.get('storeId') || 11))
const debugCode = ref('')
const loading = ref(false)
const error = ref('')
const notice = ref('')
const tab = ref<'home' | 'ranking' | 'rank' | 'order' | 'profile'>('home')

const me = ref<any>(null)
const home = ref<any>({})
const rankingType = ref<'rank' | 'card'>('rank')
const rankingPeriod = ref<'all' | 'week' | 'month'>('all')
const rankings = ref<any[]>([])
const rankData = ref<any>({})
const orders = ref<any[]>([])
const catalog = ref<any>({ categories: [], items: [] })
const cart = ref<any[]>([])
const assets = ref<any>(null)
const debts = ref<any[]>([])
const gifts = ref<any[]>([])
const battleDetail = ref<any>(null)
const battleOpen = ref(false)

const currentStore = computed(() => home.value.store || {})
const myAssets = computed(() => assets.value || home.value.assets || {})
const cartTotal = computed(() => cart.value.reduce((s, x) => s + x.price * x.quantity, 0))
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
function fail(e: unknown) { error.value = e instanceof Error ? e.message : '操作失败' }
function money(c: number | undefined | null) { return '¥' + ((c || 0) / 100).toFixed(2) }
function statusText(s: number) { return ({ 0: '待收款', 1: '配送中', 2: '已完成', 3: '已关闭', 4: '已退款' } as any)[s] || '—' }
function giftStatus(s: number) { return ({ 0: '可用', 1: '已核销', 2: '已过期', 3: '已作废' } as any)[s] || '—' }
function battleStatus(s: number) { return ({ 0: '未开始', 1: '开放落座', 2: '进行中', 3: '已结算', 4: '已作废' } as any)[s] || '—' }

async function get<T>(path: string): Promise<T> {
  const res = await http.get<ApiResult<T>>(path)
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}
async function post<T>(path: string, body: any = {}): Promise<T> {
  const res = await http.post<ApiResult<T>>(path, body)
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}

async function sendCode() {
  error.value = ''
  try { const r: any = await customerSms(storeId.value, phone.value); debugCode.value = r.debugCode || ''; ok(r.debugCode ? '验证码已发送：' + r.debugCode : '验证码已发送'); if (r.debugCode) code.value = r.debugCode } catch (e) { fail(e) }
}
async function doLogin() {
  error.value = ''
  try { await customerLogin(storeId.value, phone.value, code.value); token.value = sessionStorage.getItem('somtop.accessToken') || ''; await boot() } catch (e) { fail(e) }
}
async function doLogout() { await customerLogout(); token.value = ''; me.value = null; battleDetail.value = null }

function unauthorized(e: unknown) { const anyE:any=e; return anyE?.response?.status===401 || String(anyE?.message||'').includes('401') }
async function boot() {
  loading.value = true; error.value = ''
  try {
    me.value = await customerMe()
    await Promise.all([loadHome(), loadRankings(), loadRank(), loadOrders(), loadCatalog(), loadAssets()])
    const roomId = Number(initialParams.get('roomId') || 0)
    const seatNo = Number(initialParams.get('seatNo') || 0)
    if (roomId && seatNo) await querySeat(roomId, seatNo)
  } catch (e) {
    if (unauthorized(e)) { token.value=''; sessionStorage.removeItem('somtop.accessToken'); me.value=null; return }
    fail(e)
  } finally { loading.value = false }
}
async function loadHome() { home.value = await get<any>('/v1/customer/home') }
async function loadRankings() { rankings.value = await get<any[]>(`/v1/customer/rankings?type=${rankingType.value}&period=${rankingPeriod.value}`) }
async function loadRank() { rankData.value = await get<any>('/v1/customer/rank') }
async function loadOrders() { const r = await get<any>('/v1/customer/orders?page=1&pageSize=30'); orders.value = r.rows || [] }
async function loadCatalog() { catalog.value = await get<any>('/v1/catalog/public') }
async function loadAssets() {
  const r = await get<any>('/v1/customer/profile')
  assets.value = r.assets || {}
  const d = await get<any[]>('/v1/customer/debts')
  debts.value = d || []
  gifts.value = await get<any[]>('/v1/customer/gifts')
}
async function changeRanking(t: 'rank' | 'card') { rankingType.value = t; await loadRankings() }
async function changePeriod(p: 'all' | 'week' | 'month') { rankingPeriod.value = p; await loadRankings() }
function openFirstBattle() { if (home.value.battles?.length) openBattle(home.value.battles[0]); else error.value = '暂无进行中的比赛' }
async function openBattle(b: any) { try { battleDetail.value = await get<any>(`/v1/customer/battles/${b.id}`); battleOpen.value = true } catch (e) { fail(e) } }
async function querySeat(roomId: number, seatNo: number) {
  try { const r: any = await get<any>(`/v1/customer/seat?roomId=${roomId}&seatNo=${seatNo}`); if (!r.found) error.value = '未找到进行中的比赛'; else ok(r.occupied ? `座位已占用：${r.name}` : `座位 ${seatNo} 空闲，可呼叫荷官`) } catch (e) { fail(e) }
}
async function scanSeat() {
  const roomId = Number(window.prompt('桌号 roomId', '1')); if (!roomId) return
  const seatNo = Number(window.prompt('座位号', '1')); if (!seatNo) return
  await querySeat(roomId, seatNo)
}
async function scanCamera() {
  const BD = (window as any).BarcodeDetector
  if (!BD || !navigator.mediaDevices?.getUserMedia) { await scanSeat(); return }
  let stream: MediaStream | null = null
  const box = document.createElement('div')
  box.style.cssText = 'position:fixed;inset:0;background:#000;z-index:99;display:grid;place-items:center'
  const video = document.createElement('video'); video.autoplay = true; video.muted = true; video.playsInline = true
  video.style.cssText = 'width:100%;max-height:80vh;object-fit:cover'
  const tip = document.createElement('div'); tip.textContent = '对准桌位二维码…'; tip.style.cssText = 'position:absolute;bottom:70px;color:#c9aa6e;font-size:13px'
  box.append(video, tip); document.body.append(box)
  try {
    stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } })
    video.srcObject = stream; await video.play()
    const detector = new BD({ formats: ['qr_code'] })
    for (let i = 0; i < 40; i++) {
      await new Promise(r => setTimeout(r, 300))
      const codes = await detector.detect(video)
      if (codes.length) {
        const raw = String(codes[0].rawValue || '')
        let room = 0, seat = 0
        try { const j = JSON.parse(raw); room = Number(j.roomId); seat = Number(j.seatNo) } catch { const m = raw.match(/(?:roomId|room)[=:](\d+).*?(?:seatNo|seat)[=:](\d+)/i); if (m) { room = Number(m[1]); seat = Number(m[2]) } }
        if (room && seat) { await querySeat(room, seat); return }
        error.value = '二维码格式不正确'
      }
    }
    error.value = '未识别到二维码，请重试或手动输入'
  } catch (e) { fail(e) } finally {
    stream?.getTracks().forEach(t => t.stop())
    box.remove()
  }
}
function addCart(item: any, sku: any) {
  const key = `${item.id}:${sku?.id || 0}`
  const exists = cart.value.find(x => x.key === key)
  if (exists) exists.quantity++
  else cart.value.push({ key, itemId: item.id, skuId: sku?.id || null, name: item.name, price: sku?.cashPriceCent || 0, quantity: 1 })
  ok('已加入点单')
}
function removeCart(i: number) { cart.value.splice(i, 1) }
async function submitOrder() {
  if (!cart.value.length) { error.value = '购物车为空'; return }
  try {
    const body = { items: cart.value.map(x => ({ itemId: x.itemId, skuId: x.skuId, quantity: x.quantity })), deliveryType: 'PICKUP', deliveryPosition: '顾客端', remark: '顾客自助点单' }
    const res = await http.post<ApiResult<any>>('/v1/customer/orders', body, { headers: { 'Idempotency-Key': `cust-order:${Date.now()}` } })
    if (res.code !== 0) throw new Error(res.message)
    cart.value = []; await loadOrders(); tab.value = 'order'; ok('订单已提交，待到店付款')
  } catch (e) { fail(e) }
}
async function updateProfile() {
  const nickname = window.prompt('昵称', me.value?.nickname || '顾客'); if (!nickname) return
  try { await http.patch<ApiResult<any>>('/v1/customer/profile', { nickname }); await loadAssets(); ok('资料已更新') } catch (e) { fail(e) }
}

onMounted(async () => { if (token.value) await boot() })
</script>

<template>
  <div v-if="!token" class="c-login">
    <div class="c-login-hero"><img src="/somtop-hero.png" alt="SOMTOP 上头酒馆" /></div>
    <div class="c-login-card">
      <div class="st-kicker" style="color:#c98287">WELCOME TO SOMTOP</div>
      <h1>登录 / 注册</h1>
      <p>加入 SOMTOP 俱乐部，开启专属体验</p>
      <div class="c-field"><span>门店</span><input v-model.number="storeId" type="number" placeholder="门店 ID" /></div>
      <div class="c-field"><span>手机号</span><input v-model="phone" placeholder="请输入手机号" /></div>
      <div class="c-field code"><span>验证码</span><div><input v-model="code" placeholder="请输入验证码" /><button @click="sendCode">获取验证码</button></div></div>
      <p v-if="debugCode" class="debug">本地验证码：{{ debugCode }}</p><p v-if="error" class="error">{{ error }}</p>
      <button class="c-primary" @click="doLogin">手机号登录</button>
      <div class="privacy">用户隐私保护提示：手机号用于短信验证码登录；头像和昵称仅在主动填写后用于会员身份、排行榜与座位信息展示。</div>
    </div>
  </div>

  <div v-else class="c-app">
    <div class="c-wm">SOMTOP · {{ me?.nickname || '顾客' }}</div>
    <div v-if="notice" class="c-toast">{{ notice }}</div>
    <div v-if="error" class="c-error">{{ error }}</div>
    <template v-if="tab==='home'">
      <div class="c-hero"><img src="/somtop-hero.png" alt="SOMTOP" /><button class="store-pill" @click="tab='profile'">{{ currentStore.name || '听花酒馆（桥南店）' }} ⇄</button></div>
      <div class="c-card member">
        <div class="member-info"><div class="st-kicker" style="color:#c98287">MEMBER CLUB</div><h2>{{ me?.nickname || '会员' }} <span>{{ rankData.tier?.name || '未定级' }}</span></h2><p>赠金 {{ money(myAssets.bonusCent) }} · {{ rankData.score || 0 }} 段位分</p></div>
        <div class="member-balance"><small>会员资产</small><b>{{ money(myAssets.principalCent) }}</b><span>SID {{ me?.sid || myAssets.sid || '—' }}</span></div>
      </div>
      <div class="c-quick">
        <button class="quick-card" @click="openFirstBattle"><div><b>店内比赛</b><p>查看进行中比赛</p></div><span class="suit">♠</span></button>
        <button class="quick-card" @click="tab='order'"><div><b>店内服务</b><p>查看店内服务</p></div><span class="suit gold">♣</span></button>
      </div>
      <div class="c-section"><h3>店内活动</h3><span @click="loadHome">查看全部 →</span></div>
      <div class="c-card" v-for="n in home.notices || []" :key="n.id"><div class="notice-title"><b>{{ n.title }}</b><span class="tag">{{ n.type }}</span></div><p class="muted">{{ n.body }}</p></div>
      <div v-if="!home.notices?.length" class="c-empty">店内暂无活动，敬请期待</div>
      <div class="c-section"><h3>今日比赛</h3><span>{{ home.battles?.length || 0 }} 场</span></div>
      <div class="c-card battle" v-for="b in home.battles || []" :key="b.id" @click="openBattle(b)"><div><b>{{ b.name }}</b><p class="muted">{{ b.roomName }} · {{ b.playerCount }} 人</p></div><span class="tag gold">{{ battleStatus(b.status) }}</span></div>
      <div v-if="!home.battles?.length" class="c-empty">暂无进行中的比赛</div>
    </template>

    <template v-if="tab==='ranking'">
      <div class="c-title">荣誉榜</div>
      <div class="c-seg"><button :class="{on:rankingType==='rank'}" @click="changeRanking('rank')">段位榜</button><button :class="{on:rankingType==='card'}" @click="changeRanking('card')">酒卡榜</button></div>
      <div class="c-seg three"><button :class="{on:rankingPeriod==='week'}" @click="changePeriod('week')">周榜</button><button :class="{on:rankingPeriod==='month'}" @click="changePeriod('month')">月榜</button><button :class="{on:rankingPeriod==='all'}" @click="changePeriod('all')">总榜</button></div>
      <div class="rank-head"><h2>{{ currentStore.name || '听花酒馆' }} · {{ rankingType==='rank'?'段位榜':'酒卡榜' }}</h2><p>{{ rankingPeriod==='week'?'本周':rankingPeriod==='month'?'本月':'赛季' }} · {{ rankingType==='rank'?'段位分净增排名':'酒卡获得排名' }}</p></div>
      <div class="c-card rank-list"><div class="rank-row" v-for="(r,i) in rankings" :key="r.sid"><div class="rank-no" :class="{top:i<3}">{{ i+1 }}</div><div class="rank-avatar">{{ (r.name||'?').slice(0,1) }}</div><div class="rank-who"><b>{{ r.name }}</b><span>{{ r.tierName || '未定级' }} · {{ r.sid }}</span></div><div class="rank-score">{{ rankingType==='card' ? ((r.score||0)/1000).toFixed(1)+' 张' : (r.score||0) }}<small>{{ rankingType==='card'?'酒卡':'段位分' }}</small></div></div></div>
      <div v-if="!rankings.length" class="c-empty">暂无榜单</div>
    </template>

    <template v-if="tab==='rank'">
      <div class="c-title">段位中心</div>
      <div class="c-card season"><div class="st-kicker" style="color:#d5ad74">CURRENT TIER</div><h2>{{ rankData.tier?.name || '未定级' }}</h2><p>{{ rankData.season?.name || 'S1 赛季' }} · {{ rankData.score || 0 }} 段位分</p><div class="progress"><i :style="{width:progress+'%'}"></i></div><small v-if="nextTier">距 {{ nextTier.name }} 还差 {{ nextTier.minScore - (rankData.score||0) }} 分</small></div>
      <div class="c-tabs"><span class="on">每日福利</span><span>分值记录</span><span>段位预览</span><span>段位说明</span></div>
      <div class="c-card"><div class="c-row"><span>连续参赛 2 天</span><b>+5 分</b></div><div class="c-row"><span>每日首胜</span><b>+10 分</b></div><div class="c-row"><span>段位权益</span><b>{{ (rankData.rewards||[]).map((r:any)=>r.itemName+'×'+r.quantity).join(' / ') || '暂无' }}</b></div></div>
      <div class="c-section"><h3>分值记录</h3><span>RECENT</span></div><div class="c-card"><div class="c-row" v-for="(l,i) in rankData.logs || []" :key="i"><span>{{ l.source }}</span><b :class="{plus:l.score>0}">{{ l.score>0?'+':'' }}{{ l.score }}</b></div><div v-if="!rankData.logs?.length" class="c-empty">暂无记录</div></div>
    </template>

    <template v-if="tab==='order'">
      <div class="c-title">店内服务</div>
      <div class="c-card"><div class="c-row"><h3>推荐套餐</h3><span class="tag gold">含酒水券</span></div><div class="c-row" v-for="i in catalog.items || []" :key="i.id"><span>{{ i.name }}</span><b>{{ money(i.skus?.[0]?.cashPriceCent) }}</b><button class="add" @click="addCart(i,i.skus?.[0])">＋</button></div><div v-if="!catalog.items?.length" class="c-empty">暂无商品</div></div>
      <div class="c-card" v-if="cart.length"><div class="c-row"><h3>购物车</h3><span class="tag gold">{{ cart.length }} 项</span></div><div class="c-row" v-for="(x,i) in cart" :key="x.key"><span>{{ x.name }} × {{ x.quantity }}</span><b>{{ money(x.price*x.quantity) }}</b><button class="mini" @click="removeCart(i)">删</button></div><button class="c-primary" style="margin-top:10px" @click="submitOrder">提交订单</button><div class="privacy">提交后不发起在线支付；由荷官在 POS 收款并确认。</div></div>
      <div class="c-section"><h3>我的订单</h3><span>{{ orders.length }} 单</span></div><div class="c-card"><div class="c-row" v-for="o in orders" :key="o.id"><span>#{{ o.id }} · {{ o.itemCount }} 件</span><b>{{ money(o.totalCent) }}</b><span class="tag">{{ statusText(o.status) }}</span></div><div v-if="!orders.length" class="c-empty">暂无订单</div></div>
    </template>

    <template v-if="tab==='profile'">
      <div class="c-title">个人中心</div>
      <div class="store-line">📍 当前门店 <b>{{ currentStore.name || '听花酒馆（桥南店）' }}</b></div>
      <div class="c-card profile-card"><div class="profile-top"><div class="avatar">{{ (me?.nickname || '顾').slice(0,1) }}</div><div><h3>{{ me?.nickname || '顾客' }}</h3><p class="muted">{{ me?.phone }} · SID {{ myAssets.sid || '—' }}</p></div><span class="tag gold">会员</span></div><div class="c-stats"><div><small>本金</small><b>{{ money(myAssets.principalCent) }}</b></div><div><small>赠金</small><b>{{ money(myAssets.bonusCent) }}</b></div><div><small>段位</small><b>{{ rankData.tier?.name || '未定级' }}</b></div></div></div>
      <div class="c-section"><h3>我的礼包</h3><span>{{ gifts.length }} 个</span></div><div class="c-card"><div class="c-row" v-for="g in gifts" :key="g.id"><span>{{ g.giftName }}<small class="st-tiny">{{ g.code }}</small></span><b>{{ giftStatus(g.status) }}</b></div><div v-if="!gifts.length" class="c-empty">暂无礼包</div></div>
      <div class="c-section"><h3>欠费</h3><span>{{ debts.length }} 笔</span></div><div class="c-card"><div class="c-row" v-for="d in debts" :key="d.id"><span>{{ d.bizType }} · {{ d.remark || '欠费' }}</span><b>{{ money(d.amountCent-d.paidCent) }}</b></div><div v-if="!debts.length" class="c-empty">无欠费</div></div>
      <div class="c-card"><button class="c-primary" @click="updateProfile">编辑资料</button><button class="c-primary ghost" style="margin-top:8px" @click="doLogout">退出登录</button></div>
    </template>

    <nav class="c-bottom"><button :class="{on:tab==='home'}" @click="tab='home';loadHome()"><i>⌂</i>首页</button><button :class="{on:tab==='ranking'}" @click="tab='ranking';changePeriod(rankingPeriod)"><i>♛</i>荣誉榜</button><button :class="{on:tab==='rank'}" @click="tab='rank';loadRank()"><i>◈</i>段位</button><button :class="{on:tab==='order'}" @click="tab='order';loadOrders()"><i>▤</i>服务</button><button :class="{on:tab==='profile'}" @click="tab='profile';loadAssets()"><i>◉</i>我的</button></nav>

    <div v-if="battleOpen" class="c-modal-bg" @click.self="battleOpen=false"><div class="c-modal"><div class="c-row"><h3>{{ battleDetail?.battle?.name }}</h3><button class="st-btn ghost sm" @click="battleOpen=false">关闭</button></div><p class="muted">{{ battleDetail?.battle?.roomName }} · {{ battleStatus(battleDetail?.battle?.status) }}</p><div class="c-table" v-for="t in battleDetail?.tables || []" :key="t.id"><b>{{ t.tableName }}</b><div class="seats"><span v-for="n in t.seatCount" :key="n" :class="{on:(battleDetail.players||[]).find((p:any)=>p.tableId===t.id&&p.seatNo===n)}">{{ (battleDetail.players||[]).find((p:any)=>p.tableId===t.id&&p.seatNo===n)?.name || n }}</span></div></div><button class="c-primary" style="margin-top:10px" @click="scanCamera">扫码落座</button></div></div>
  </div>
</template>

<style scoped>
.c-login{min-height:100vh;background:#050505;position:relative;z-index:1;padding-bottom:30px}.c-login-hero{height:280px;overflow:hidden;position:relative}.c-login-hero img{width:100%;height:100%;object-fit:cover}.c-login-hero:after{content:"";position:absolute;inset:0;background:linear-gradient(180deg,transparent 50%,#050505 100%)}.c-login-card{margin:-70px 18px 0;position:relative;z-index:2;background:linear-gradient(160deg,#1c0d0f,#0b0b0b);border:1px solid #4a2024;border-radius:16px;padding:20px}.c-login-card h1{font-size:30px;margin:6px 0 3px}.c-login-card>p{font-size:11px;color:#b8aaa0;margin:0 0 12px}.c-field{margin-bottom:10px}.c-field>span{display:block;font-size:10px;color:#9a9288;margin-bottom:4px}.c-field input{width:100%;height:42px;border-radius:9px;border:1px solid #3a2a2b;background:#171514;color:#f4ede1;padding:0 11px;font-size:13px;outline:none}.c-field.code>div{display:flex;gap:7px}.c-field.code input{flex:1}.c-field.code button{border:1px solid #5a4a30;background:#1d1810;color:#d5ad74;border-radius:8px;padding:0 11px;font-size:11px;white-space:nowrap}.c-primary{width:100%;min-height:44px;border:0;border-radius:9px;background:#ce4048;color:#fff;font-size:14px;font-weight:700;margin-top:8px}.c-primary.ghost{background:transparent;border:1px solid #5a4a30;color:#d5ad74}.debug{color:#d5ad74!important;font-size:11px}.error{color:#e0565f;font-size:11px}.privacy{font-size:9px;line-height:1.6;color:#6f6860;margin-top:9px}
.c-app{max-width:430px;margin:0 auto;min-height:100vh;padding:0 14px 86px;position:relative;background:#080808;overflow:hidden}.c-toast{position:fixed;left:50%;bottom:88px;transform:translateX(-50%);z-index:60;background:#1d1810;border:1px solid #d5ad74;color:#f1cf78;border-radius:999px;padding:8px 14px;font-size:11px;max-width:90%;text-align:center}.c-error{position:fixed;left:50%;top:14px;transform:translateX(-50%);z-index:60;background:#2a1012;border:1px solid #6d262c;color:#f0a5a9;border-radius:8px;padding:7px 12px;font-size:11px;max-width:90%}.c-wm{position:fixed;inset:0;pointer-events:none;z-index:0;display:flex;align-items:center;justify-content:center;transform:rotate(-28deg);font-size:20px;color:rgba(206,64,72,.035);white-space:nowrap}.c-app>*:not(.c-wm){position:relative;z-index:1}
.c-hero{margin:0 -14px;height:280px;position:relative;overflow:hidden}.c-hero img{width:100%;height:100%;object-fit:cover}.c-hero:after{content:"";position:absolute;inset:0;background:linear-gradient(180deg,transparent 50%,#080808 100%)}.store-pill{position:absolute;left:14px;bottom:16px;z-index:2;background:rgba(10,10,10,.7);border:1px solid #ce4048;color:#f1cf78;border-radius:999px;padding:5px 10px;font-size:10px}
.c-card{background:#151414;border:1px solid #f5ebdb14;border-radius:12px;padding:14px;margin-bottom:10px}.member{display:flex;justify-content:space-between;gap:10px;margin-top:-16px}.member h2{font-size:18px;margin:3px 0;display:flex;align-items:center;gap:6px}.member h2 span{font-size:9px;color:#d5ad74;border:1px solid #5a4a30;border-radius:999px;padding:2px 6px}.member p{font-size:10px;color:#9a9288;margin:0}.member-balance{text-align:right}.member-balance small{display:block;font-size:9px;color:#9a9288}.member-balance b{display:block;font-size:20px;color:#f1cf78}.member-balance span{font-size:8px;color:#6f6860}
.c-quick{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-bottom:10px}.quick-card{min-height:96px;position:relative;text-align:left;background:linear-gradient(140deg,#1c0e10,#0d0b0b);border:1px solid #4a2024;border-radius:12px;padding:12px;overflow:hidden}.quick-card b{font-size:14px;color:#f4ede1}.quick-card p{font-size:9px;color:#9a9288;margin:4px 0 0}.suit{position:absolute;right:-4px;bottom:-18px;font-size:62px;color:#ce4048;opacity:.4}.suit.gold{color:#d5ad74}.c-section{display:flex;justify-content:space-between;align-items:center;margin:14px 0 7px}.c-section h3{font-size:14px;margin:0;color:#ce4048}.c-section span{font-size:10px;color:#9a9288}
.notice-title{display:flex;justify-content:space-between;gap:8px}.notice-title b{font-size:12px}.muted{font-size:10px;color:#9a9288;line-height:1.7;margin:4px 0 0}.tag{font-size:8px;border:1px solid #3d3d3d;color:#9a9288;border-radius:999px;padding:2px 6px;white-space:nowrap}.tag.gold{color:#d5ad74;border-color:#5a4a30;background:#181410}.c-empty{text-align:center;color:#6f6860;font-size:11px;padding:20px 0}.battle{display:flex;justify-content:space-between;align-items:center}.battle b{font-size:12px}
.c-title{text-align:center;font-size:17px;font-weight:700;padding:14px 0 12px;color:#f4ede1}.c-seg{display:grid;grid-template-columns:1fr 1fr;gap:6px;margin-bottom:8px}.c-seg.three{grid-template-columns:repeat(3,1fr)}.c-seg button{height:42px;border-radius:8px;border:1px solid #5a4a30;background:#171412;color:#9a9288;font-size:12px}.c-seg button.on{background:#2a1b14;color:#e8c47a;border-color:#d5ad74;font-weight:700}
.rank-head{margin:8px 0 10px}.rank-head h2{font-size:18px;margin:0}.rank-head p{font-size:9px;color:#9a9288;margin:4px 0 0}.rank-list{padding:4px 12px}.rank-row{display:flex;align-items:center;gap:8px;padding:10px 0;border-bottom:1px solid #ffffff0a}.rank-row:last-child{border-bottom:0}.rank-no{width:20px;text-align:center;font-size:13px;font-weight:800;color:#d5ad74}.rank-no.top{font-size:16px}.rank-avatar{width:34px;height:34px;border-radius:50%;background:linear-gradient(135deg,#3a1518,#171412);border:1px solid #5a4a30;display:grid;place-items:center;font-size:13px;color:#e8c47a}.rank-who{flex:1;min-width:0}.rank-who b{display:block;font-size:12px}.rank-who span{display:block;font-size:9px;color:#6f6860;margin-top:2px}.rank-score{text-align:right;font-size:12px;color:#e8c47a;font-weight:700}.rank-score small{display:block;font-size:8px;color:#6f6860;font-weight:400}
.season{background:linear-gradient(150deg,#250708,#100a0a);border-color:#3a1a1c}.season h2{font-size:26px;margin:6px 0 3px}.season p{font-size:10px;color:#9a9288;margin:0}.progress{height:5px;background:#0b0b0b;border-radius:3px;margin:10px 0 5px;overflow:hidden}.progress i{display:block;height:100%;background:linear-gradient(90deg,#ce4048,#d5ad74)}.season small{font-size:9px;color:#9a9288}
.c-tabs{display:flex;gap:2px;border-bottom:1px solid #2b2b2f;margin:12px 0}.c-tabs span{padding:8px 8px;font-size:10px;color:#9a9288;border-bottom:2px solid transparent}.c-tabs span.on{color:#f4ede1;border-bottom-color:#ce4048}.c-row{display:flex;align-items:center;justify-content:space-between;gap:8px;padding:8px 0;border-bottom:1px solid #ffffff0a;font-size:11px;color:#d8d0c4}.c-row:last-child{border-bottom:0}.c-row h3{font-size:13px;margin:0}.c-row b{color:#f1cf78}.c-row b.plus{color:#7fc79a}.add{width:24px;height:24px;border-radius:50%;border:0;background:#ce4048;color:#fff;font-weight:800}.mini{background:#b52a32;border:0;color:#fff;border-radius:4px;padding:3px 6px;font-size:9px}
.store-line{font-size:11px;color:#9a9288;margin-bottom:10px}.store-line b{color:#d5ad74}.profile-top{display:flex;align-items:center;gap:9px}.avatar{width:44px;height:44px;border-radius:50%;background:linear-gradient(135deg,#ce4048,#2a1114);display:grid;place-items:center;font-size:16px;font-weight:700;color:#fff}.profile-top h3{font-size:14px;margin:0}.profile-top .tag{margin-left:auto}.c-stats{display:grid;grid-template-columns:repeat(3,1fr);gap:7px;margin-top:11px}.c-stats div{background:#0e0d0d;border:1px solid #2b2b2f;border-radius:7px;padding:8px}.c-stats small{display:block;font-size:8px;color:#9a9288}.c-stats b{display:block;font-size:13px;margin-top:2px;color:#f1cf78}
.c-bottom{position:fixed;left:50%;bottom:0;transform:translateX(-50%);width:100%;max-width:430px;height:72px;background:#101012;border-top:1px solid #ffffff12;display:grid;grid-template-columns:repeat(5,1fr);align-items:center;padding-bottom:4px;z-index:10}.c-bottom button{border:0;background:transparent;color:#8a857c;display:flex;flex-direction:column;align-items:center;gap:2px;font-size:9px}.c-bottom button i{width:20px;height:20px;border:1px solid currentColor;border-radius:6px;display:grid;place-items:center;font-size:10px;font-style:normal}.c-bottom button.on{color:#ce4048}.c-bottom button.on i{border-color:#ce4048;background:rgba(206,64,72,.14)}
.c-modal-bg{position:fixed;inset:0;background:rgba(0,0,0,.78);backdrop-filter:blur(4px);display:flex;align-items:flex-end;justify-content:center;z-index:30}.c-modal{width:100%;max-width:430px;background:#141416;border-radius:16px 16px 0 0;border-top:1px solid #5a4a30;padding:16px;max-height:80vh;overflow:auto}.c-table{margin-top:8px;padding:8px;background:#0b0b0b;border:1px solid #2b2b2f;border-radius:7px}.seats{display:grid;grid-template-columns:repeat(9,1fr);gap:3px;margin-top:6px}.seats span{background:#141416;border:1px solid #2b2b2f;border-radius:3px;text-align:center;font-size:7px;padding:4px 1px;overflow:hidden;text-overflow:ellipsis}.seats span.on{background:#2a1b14;border-color:#d5ad74;color:#d5ad74}
</style>