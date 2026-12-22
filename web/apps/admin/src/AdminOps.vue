<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import DateTimePicker from '@somtop/ui/src/DateTimePicker.vue'
const props = defineProps<{ mode: string }>()
const gifts = ref<any[]>([])
const products = ref<any[]>([])
const finance = ref<any>({})
const closes = ref<any[]>([])
const rank = ref<any>({})
const battles = ref<any[]>([])
const items = ref<any[]>([])
const users = ref<any[]>([])
const roles = ref<any[]>([])
const notices = ref<any[]>([])
const worklogs = ref<any[]>([])
const rooms = ref<any[]>([])
const templates = ref<any[]>([])
const ledger = ref<any[]>([])
const business = ref<any>({})
const rows = ref<any[]>([])
const noticeModal = ref(false)
const nf = ref({ title:'', type:'NORMAL', body:'', sort:10, enabled:true })
const err = ref(''); const msg = ref('')
const closeConfirmOpen = ref(false)
const closeSubmitting = ref(false)
const financeExporting = ref(false)
const closeError = ref('')
const financeClosedForSelectedDate = computed(() => finance.value?.date === date.value && !!finance.value?.closed)

function localDateString(value: Date = new Date()) {
  const y = value.getFullYear()
  const m = String(value.getMonth() + 1).padStart(2, '0')
  const d = String(value.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}
const date = ref(localDateString())

function shiftFinanceDate(days: number) {
  const base = date.value ? new Date(`${date.value}T00:00:00`) : new Date()
  if (Number.isNaN(base.getTime())) return
  base.setDate(base.getDate() + days)
  date.value = localDateString(base)
}
function setFinanceDateToday() { date.value = localDateString() }
const issue = ref({ giftId: 1, playerSid: '1005204' })
const issued = ref<any>(null)
const modal = ref(false)
const gf = ref({ name:'', description:'', category:'GENERAL', rewardType:'TICKET', rewardItemId:1001, quantity:1, expireDays:30 })
const titles: any = { gifts:'礼包管理', finance:'财务对账', rank:'段位系统', battles:'比赛记录', catalog:'商品配置', users:'用户列表', roles:'角色列表', notices:'公告管理' }
async function get<T>(p: string): Promise<T> { const r = await http.get<ApiResult<T>>(p); if (r.code!==0) throw new Error(r.message); return r.data }
async function load() {
  err.value=''
  try {
    if (props.mode==='gifts') { gifts.value = await get('/v1/gifts'); products.value = await get('/v1/gifts/reward-products') }
    else if (props.mode==='finance') {
      const requestedDate = date.value
      const f = await get(`/v1/finance/reconciliation?date=${requestedDate}`)
      const c:any = await get('/v1/finance/closes?page=1&pageSize=20')
      if (requestedDate !== date.value) return
      finance.value = f
      closes.value = c.rows||[]
    }
    else if (props.mode==='rank') rank.value = await get('/v1/rank/overview')
    else if (props.mode==='battles') { const r:any = await get('/v1/battles?page=1&pageSize=50'); battles.value = r.rows||[] }
    else if (props.mode==='catalog') { const r:any = await get('/v1/catalog'); items.value = r.items||[] }
    else if (props.mode==='users') users.value = await get('/v1/users')
    else if (props.mode==='roles') roles.value = await get('/v1/roles')
    else if (props.mode==='notices') notices.value = await get('/v1/notices')
    else if (props.mode==='worklogs') worklogs.value = await get('/v1/admin/work-logs')
    else if (props.mode==='seats') rooms.value = await get('/v1/rooms')
    else if (props.mode==='battle-settings') templates.value = await get('/v1/battle-templates')
    else if (props.mode==='payment-ledger') { const r:any = await get('/v1/payments/ledger?page=1&pageSize=50'); ledger.value = r.rows||[] }
    else if (props.mode==='business-data') business.value = await get('/v1/admin/dashboard')
    else if (props.mode==='bar-orders') { const r:any = await get('/v1/orders?page=1&pageSize=50'); rows.value = r.rows||[] }
  } catch (e) { err.value = e instanceof Error ? e.message : '加载失败' }
}
async function createGift() {
  try { const contents = [{rewardType:gf.value.rewardType,rewardItemId:gf.value.rewardItemId,quantity:gf.value.quantity,expireDays:gf.value.expireDays}]; const r = await http.post<ApiResult<any>>('/v1/gifts',{...gf.value,status:1,contents}); if(r.code!==0) throw new Error(r.message); modal.value=false; msg.value='礼包已创建'; await load() } catch(e){ err.value=e instanceof Error?e.message:'创建失败' }
}
async function issueGift() { try { const r = await http.post<ApiResult<any>>(`/v1/gifts/${issue.value.giftId}/issue`,{playerSid:issue.value.playerSid,expireDays:30},{headers:{'Idempotency-Key':`issue:${Date.now()}`}}); if(r.code!==0) throw new Error(r.message); issued.value=r.data; msg.value='已发放'; await load() } catch(e){ err.value=e instanceof Error?e.message:'发放失败' } }
async function openCloseConfirm() {
  if (closeConfirmOpen.value || closeSubmitting.value) return
  err.value=''; closeError.value=''
  if (finance.value.date !== date.value) {
    await load()
    if (err.value) return
  }
  if (finance.value.date !== date.value) { err.value='请先查询当前日期的对账数据'; return }
  if (finance.value.closed) { err.value='该营业日已日结'; return }
  closeConfirmOpen.value = true
}
function cancelCloseConfirm() {
  if (closeSubmitting.value) return
  closeConfirmOpen.value = false
  closeError.value = ''
}
async function confirmClose() {
  if (closeSubmitting.value) return
  const targetDate = finance.value.date || date.value
  closeSubmitting.value = true
  closeError.value = ''
  try {
    const r = await http.post<ApiResult<any>>('/v1/finance/closes',{date:targetDate,remark:'后台日结'})
    if (r.code !== 0) throw new Error(r.message)
    closeConfirmOpen.value = false
    msg.value = `${targetDate} 日结完成`
    await load()
  } catch (e) {
    closeError.value = e instanceof Error ? e.message : '日结失败'
  } finally {
    closeSubmitting.value = false
  }
}
async function exportFinanceExcel() {
  if (financeExporting.value) return
  const selectedDate = date.value
  financeExporting.value = true
  err.value = ''
  try {
    const token = sessionStorage.getItem('somtop.accessToken') || ''
    const query = new URLSearchParams({date: selectedDate})
    const response = await fetch(`/api/v1/finance/export.xlsx?${query}`, {headers: {Authorization: `Bearer ${token}`}})
    if (!response.ok) throw new Error('导出失败，请重试')
    const file = await response.blob()
    const url = URL.createObjectURL(file)
    const link = document.createElement('a')
    link.href = url
    link.download = `财务对账-${selectedDate}.xlsx`
    link.click()
    URL.revokeObjectURL(url)
  } catch (e) {
    err.value = e instanceof Error ? e.message : '导出失败'
  } finally {
    financeExporting.value = false
  }
}
async function createNotice(){ try { const r=await http.post<ApiResult<any>>('/v1/notices',nf.value); if(r.code!==0) throw new Error(r.message); noticeModal.value=false; msg.value='公告已创建'; await load() } catch(e){ err.value=e instanceof Error?e.message:'创建失败' } }
async function deleteNotice(id:number){ if(!window.confirm('确认删除该公告？')) return; try { const r=await http.delete<ApiResult<any>>('/v1/notices/'+id); if(r.code!==0) throw new Error(r.message); msg.value='公告已删除'; await load() } catch(e){ err.value=e instanceof Error?e.message:'删除失败' } }
function money(c:number|undefined){return '¥'+((c||0)/100).toFixed(2)}
function bstatus(s:number){return ({0:'未开始',1:'开放落座',2:'进行中',3:'已结算',4:'已作废'} as any)[s]||'—'}
function pstatus(s:number){return ({0:'待确认',1:'已确认',2:'已作废',3:'已退款'} as any)[s]||'—'}
watch(()=>props.mode, load)
watch(date, () => {
  if (props.mode !== 'finance') return
  closeConfirmOpen.value = false
  closeError.value = ''
  load()
})
onMounted(load)
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <template v-if="mode==='notices'"><div class="st-panel"><div class="st-panel-head"><h2>公告管理</h2><button class="st-btn primary sm" @click="noticeModal=true">+ 新增公告</button></div><div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>标题</th><th>类型</th><th>排序</th><th>状态</th><th>过期</th><th>操作</th></tr></thead><tbody><tr v-for="n in notices" :key="n.id"><td>{{ n.id }}</td><td><b>{{ n.title }}</b><div class="st-tiny">{{ n.body }}</div></td><td>{{ n.type }}</td><td>{{ n.sort }}</td><td><span class="st-tag" :class="n.enabled===1?'green':'gray'">{{ n.enabled===1?'生效':'停用' }}</span></td><td>{{ n.expireAt || '—' }}</td><td><button class="st-btn link" @click="deleteNotice(n.id)">删除</button></td></tr></tbody></table></div></div></template>

    <template v-if="mode==='worklogs'"><div class="st-panel"><div class="st-panel-head"><h2>工时明细</h2><span class="st-tiny">{{ worklogs.length }} 条</span></div><table class="st-table"><thead><tr><th>ID</th><th>比赛</th><th>荷官</th><th>分钟</th><th>状态</th><th>时间</th></tr></thead><tbody><tr v-for="w in worklogs" :key="w.id"><td>{{ w.id }}</td><td>{{ w.battleName }}</td><td>{{ w.dealerName || w.dealerId }}</td><td>{{ w.minutes }}</td><td><span class="st-tag" :class="w.status===1?'green':'gold'">{{ w.status===1?'已确认':'待确认' }}</span></td><td>{{ w.createdAt }}</td></tr></tbody></table></div></template>

    <template v-if="mode==='seats'"><div class="st-panel"><div class="st-panel-head"><h2>座位 / 牌桌</h2><span class="st-tiny">牌桌与座位码</span></div><table class="st-table"><thead><tr><th>ID</th><th>牌桌</th><th>座位数</th><th>状态</th></tr></thead><tbody><tr v-for="r in rooms" :key="r.id"><td>{{ r.id }}</td><td>{{ r.name }}</td><td>{{ r.seatCount || 9 }}</td><td><span class="st-tag green">可用</span></td></tr></tbody></table></div></template>

    <template v-if="mode==='battle-settings'"><div class="st-panel"><div class="st-panel-head"><h2>比赛配置模板</h2></div><table class="st-table"><thead><tr><th>ID</th><th>模板</th><th>类型</th><th>状态</th></tr></thead><tbody><tr v-for="t in templates" :key="t.id"><td>{{ t.id }}</td><td>{{ t.name }}</td><td>{{ t.battleType || t.type || '—' }}</td><td><span class="st-tag green">启用</span></td></tr></tbody></table></div></template>

    <template v-if="mode==='payment-ledger'"><div class="st-panel"><div class="st-panel-head"><h2>收款记录</h2></div><table class="st-table"><thead><tr><th>ID</th><th>方式</th><th>金额</th><th>状态</th><th>时间</th></tr></thead><tbody><tr v-for="l in ledger" :key="l.id"><td>{{ l.id }}</td><td>{{ l.method }}</td><td>{{ money(l.amountCent) }}</td><td><span class="st-tag" :class="Number(l.status)===1?'green':Number(l.status)===3?'gray':'gold'">{{ pstatus(l.status) }}</span></td><td>{{ l.paidAt || l.createdAt }}</td></tr></tbody></table></div></template>

    <template v-if="mode==='payment-settings'"><div class="st-grid-3"><div class="st-panel"><h3>线下收款</h3><p class="st-tiny">CASH / POS_CARD / POS_QR / TRANSFER / BALANCE / TICKET / DEBT / COMP</p><span class="st-tag green">已启用</span></div><div class="st-panel"><h3>在线支付</h3><p class="st-tiny">在线支付内部底座已接入；当前默认关闭，待配置拉卡拉商户渠道后开启。</p><span class="st-tag gray">未启用</span></div><div class="st-panel"><h3>充值档位</h3><p class="st-tiny">门店可配置充值本金/赠金/有效期。</p><button class="st-btn ghost sm">配置</button></div></div></template>

    <template v-if="mode==='business-data'"><div class="st-metrics"><div class="st-metric"><div class="k">今日实收</div><div class="v">{{ money(business.revenueCent) }}</div></div><div class="st-metric"><div class="k">进行中比赛</div><div class="v">{{ business.activeBattles||0 }}</div></div><div class="st-metric"><div class="k">待处理订单</div><div class="v">{{ business.pendingOrders||0 }}</div></div><div class="st-metric"><div class="k">未结欠费</div><div class="v">{{ money(business.debtCent) }}</div></div></div><div class="st-panel"><h3>经营明细</h3><p class="st-tiny">实收、消费、余额、游戏卡/酒卡、欠费；报表导出见「报表导出」。</p></div></template>

    <template v-if="mode==='exports'"><div class="st-panel"><div class="st-panel-head"><h2>报表导出</h2><span class="st-tiny">Excel / 收款记录</span></div><div class="st-filterbar"><input v-model="date" type="date" class="st-input" /><button class="st-btn primary" :disabled="financeExporting" @click="exportFinanceExcel">导出收款表</button></div><p class="st-tiny">导出文件可直接用 Excel 打开。</p></div></template>

    <template v-if="mode==='bar-orders'"><div class="st-panel"><div class="st-panel-head"><h2>吧台订单</h2><span class="st-tiny">{{ rows.length }} 单</span></div><table class="st-table"><thead><tr><th>ID</th><th>玩家</th><th>送达位置</th><th>酒卡 / 金额</th><th>状态</th><th>时间</th></tr></thead><tbody><tr v-for="o in rows" :key="o.id"><td>{{ o.id }}</td><td>{{ o.playerName }}</td><td>{{ o.deliveryPosition || '—' }}</td><td>{{ o.deliveryType==='DRINK_CARD' ? `${(Number(o.drinkCardUnits)||0)/1000} 张酒卡` : money(o.totalCent) }}</td><td>{{ o.status }}</td><td>{{ o.createdAt }}</td></tr></tbody></table></div></template>

    <template v-if="mode==='gifts'">
      <div class="st-panel"><div class="st-panel-head"><h2>礼包</h2><div class="st-inline"><button class="st-btn primary sm" @click="modal=true">+ 新建礼包</button></div></div>
        <div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>名称</th><th>分类</th><th>内容</th><th>状态</th><th>操作</th></tr></thead><tbody><tr v-for="g in gifts" :key="g.id"><td>{{ g.id }}</td><td><b>{{ g.name }}</b><div class="st-tiny">{{ g.description }}</div></td><td>{{ g.category }}</td><td>{{ (g.contents||[]).map((c:any)=>c.rewardType+'×'+c.quantity).join(' / ') }}</td><td><span class="st-tag green">启用</span></td><td><button class="st-btn link" @click="issue.giftId=g.id">发放</button></td></tr></tbody></table></div>
      </div>
      <div class="st-grid-2" style="margin-top:12px"><div class="st-panel"><div class="st-panel-head"><h2>发放礼包</h2></div><div class="st-filterbar"><select v-model.number="issue.giftId" class="st-select"><option v-for="g in gifts" :key="g.id" :value="g.id">{{ g.name }}</option></select><input v-model="issue.playerSid" class="st-input" placeholder="玩家 SID" /><button class="st-btn primary sm" @click="issueGift">发放</button></div><pre v-if="issued" class="code">{{ JSON.stringify(issued,null,2) }}</pre></div>
      <div class="st-panel"><div class="st-panel-head"><h2>实物库存</h2></div><table class="st-table"><thead><tr><th>ID</th><th>名称</th><th>库存</th><th>单位</th></tr></thead><tbody><tr v-for="p in products" :key="p.id"><td>{{ p.id }}</td><td>{{ p.name }}</td><td>{{ p.stock }}</td><td>{{ p.unit }}</td></tr></tbody></table></div></div>
    </template>

    <template v-if="mode==='finance'">
      <div class="st-panel">
        <div class="st-filterbar finance-filterbar">
          <div class="finance-date-control">
            <span class="finance-date-label">对账日期</span>
            <div class="finance-date-picker"><DateTimePicker v-model="date" mode="date" placeholder="选择对账日期" :clearable="false" /></div>
            <div class="finance-date-shortcuts">
              <button type="button" class="st-btn ghost sm" @click="shiftFinanceDate(-1)">前一天</button>
              <button type="button" class="st-btn ghost sm" @click="setFinanceDateToday">今天</button>
              <button type="button" class="st-btn ghost sm" @click="shiftFinanceDate(1)">后一天</button>
            </div>
          </div>
          <button class="st-btn primary" @click="load">查询</button>
          <button class="st-btn ghost" :disabled="financeExporting" @click="exportFinanceExcel">{{ financeExporting ? '导出中…' : '导出对账表' }}</button>
          <span class="st-spacer"></span>
          <button class="st-btn primary" :disabled="financeClosedForSelectedDate" @click="openCloseConfirm">{{ financeClosedForSelectedDate ? '已日结' : '日结' }}</button>
        </div>
        <div class="st-metrics"><div class="st-metric"><div class="k">毛收款</div><div class="v">{{ money(finance.grossCent) }}</div></div><div class="st-metric"><div class="k">退款</div><div class="v">{{ money(finance.refundCent) }}</div></div><div class="st-metric"><div class="k">净额</div><div class="v">{{ money(finance.netCent) }}</div></div><div class="st-metric"><div class="k">状态</div><div class="v">{{ finance.closed?'已日结':'未日结' }}</div></div></div>
        <table class="st-table"><thead><tr><th>收款方式</th><th>笔数</th><th>金额</th></tr></thead><tbody><tr v-for="m in finance.methods||[]" :key="m.method"><td>{{ m.method }}</td><td>{{ m.count }}</td><td>{{ money(m.amountCent) }}</td></tr></tbody></table>
      </div>
      <div class="st-panel"><div class="st-panel-head"><h2>日结历史</h2></div><table class="st-table"><thead><tr><th>日期</th><th>毛收</th><th>退款</th><th>净额</th><th>状态</th></tr></thead><tbody><tr v-for="c in closes" :key="c.id"><td>{{ c.bizDate }}</td><td>{{ money(c.grossCent) }}</td><td>{{ money(c.refundCent) }}</td><td>{{ money(c.netCent) }}</td><td><span class="st-tag green">已结</span></td></tr></tbody></table></div>
      <div v-if="closeConfirmOpen" class="st-modal-bg close-confirm-bg" role="dialog" aria-modal="true" aria-labelledby="close-confirm-title" @click.self="cancelCloseConfirm">
        <div class="st-modal close-confirm-modal">
          <div class="st-panel-head">
            <div><h2 id="close-confirm-title">确认日结</h2><span class="st-tiny">请核对营业日数据后再提交</span></div>
            <button class="st-btn ghost sm" :disabled="closeSubmitting" @click="cancelCloseConfirm">关闭</button>
          </div>
          <div class="close-confirm-date">营业日 <b>{{ finance.date || date }}</b></div>
          <div class="close-confirm-grid">
            <div><span>毛收款</span><b>{{ money(finance.grossCent) }}</b></div>
            <div><span>退款</span><b>{{ money(finance.refundCent) }}</b></div>
            <div><span>净额</span><b>{{ money(finance.netCent) }}</b></div>
            <div><span>订单数</span><b>{{ finance.orderCount ?? 0 }}</b></div>
            <div><span>收款笔数</span><b>{{ finance.paymentCount ?? 0 }}</b></div>
            <div><span>退款笔数</span><b>{{ finance.refundCount ?? 0 }}</b></div>
          </div>
          <p class="close-confirm-note">日结会生成该营业日的结算记录；生成后该日期不能重复日结。请确认线下 POS、现金、转账、酒卡等记录已经核对。</p>
          <p v-if="closeError" class="st-notice red" role="alert">{{ closeError }}</p>
          <div class="close-confirm-actions">
            <button class="st-btn ghost" :disabled="closeSubmitting" @click="cancelCloseConfirm">取消</button>
            <button class="st-btn primary" :disabled="closeSubmitting" @click="confirmClose">{{ closeSubmitting ? '日结中…' : '确认日结' }}</button>
          </div>
        </div>
      </div>
    </template>

    <template v-if="mode==='rank'">
      <div class="st-grid-2"><div class="st-panel"><div class="st-panel-head"><h2>{{ rank.season?.name || '赛季' }}</h2><span class="st-tiny">{{ rank.season?.startAt }} — {{ rank.season?.endAt }}</span></div><table class="st-table"><thead><tr><th>段位</th><th>最低分</th><th>Rebuy 筹码</th></tr></thead><tbody><tr v-for="t in rank.tiers||[]" :key="t.id"><td>{{ t.name }}</td><td>{{ t.minScore }}</td><td>{{ t.rebuyChips }}</td></tr></tbody></table></div>
      <div class="st-panel"><div class="st-panel-head"><h2>段位榜</h2></div><table class="st-table"><thead><tr><th>#</th><th>玩家</th><th>SID</th><th>分数</th></tr></thead><tbody><tr v-for="(r,i) in rank.rankings||[]" :key="r.sid"><td>{{ i+1 }}</td><td>{{ r.name }}</td><td class="st-mono">{{ r.sid }}</td><td>{{ r.score }}</td></tr></tbody></table></div></div>
    </template>

    <template v-if="mode==='battles'">
      <div class="st-panel"><div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>比赛</th><th>牌桌</th><th>人数</th><th>状态</th><th>开放时间</th><th>开局时间</th></tr></thead><tbody><tr v-for="b in battles" :key="b.id"><td class="st-mono">{{ b.id }}</td><td><b>{{ b.name }}</b></td><td>{{ b.roomName }}</td><td>{{ b.playerCount }}</td><td><span class="st-tag">{{ bstatus(b.status) }}</span></td><td>{{ b.openTime }}</td><td>{{ b.startTime }}</td></tr></tbody></table></div></div>
    </template>

    <template v-if="mode==='catalog'">
      <div class="st-panel"><div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>名称</th><th>类型</th><th>单位</th><th>售价</th><th>状态</th></tr></thead><tbody><tr v-for="i in items" :key="i.id"><td>{{ i.id }}</td><td>{{ i.name }}</td><td>{{ i.itemType }}</td><td>{{ i.unit }}</td><td>{{ money(i.skus?.[0]?.cashPriceCent) }}</td><td><span class="st-tag" :class="i.sellStatus===1?'green':'gray'">{{ i.sellStatus===1?'在售':'下架' }}</span></td></tr></tbody></table></div></div>
    </template>

    <template v-if="mode==='users'"><div class="st-panel"><table class="st-table"><thead><tr><th>ID</th><th>账号</th><th>昵称</th><th>角色</th><th>手机号</th><th>状态</th></tr></thead><tbody><tr v-for="u in users" :key="u.id"><td>{{ u.id }}</td><td>{{ u.username }}</td><td>{{ u.nickname }}</td><td>{{ u.roleKey || u.role }}</td><td>{{ u.phone }}</td><td>{{ u.status===1?'正常':'停用' }}</td></tr></tbody></table></div></template>
    <template v-if="mode==='roles'"><div class="st-panel"><table class="st-table"><thead><tr><th>ID</th><th>角色</th><th>标识</th><th>终端</th></tr></thead><tbody><tr v-for="r in roles" :key="r.id"><td>{{ r.id }}</td><td>{{ r.roleName }}</td><td>{{ r.roleKey }}</td><td>{{ r.terminal }}</td></tr></tbody></table></div></template>

    <div v-if="noticeModal" class="st-modal-bg" @click.self="noticeModal=false"><div class="st-modal"><div class="st-panel-head"><h2>新增公告</h2><button class="st-btn ghost sm" @click="noticeModal=false">关闭</button></div><div class="st-filterbar"><input v-model="nf.title" class="st-input" placeholder="标题" /><select v-model="nf.type" class="st-select"><option>NORMAL</option><option>ACTIVITY</option></select><input v-model="nf.body" class="st-input" placeholder="正文" /><button class="st-btn primary sm" @click="createNotice">创建</button></div></div></div>

    <div v-if="modal" class="st-modal-bg" @click.self="modal=false"><div class="st-modal"><div class="st-panel-head"><h2>新建礼包</h2><button class="st-btn ghost sm" @click="modal=false">关闭</button></div><div class="st-filterbar"><input v-model="gf.name" class="st-input" placeholder="礼包名" /><input v-model="gf.description" class="st-input" placeholder="简介" /><select v-model="gf.category" class="st-select"><option>GENERAL</option><option>MATCH</option><option>MEMBER</option></select><select v-model="gf.rewardType" class="st-select"><option>TICKET</option><option>DRINK_CARD</option><option>PACKAGE</option><option>PHYSICAL</option></select><input v-model.number="gf.rewardItemId" class="st-input" type="number" placeholder="奖励ID" /><input v-model.number="gf.quantity" class="st-input" type="number" placeholder="数量" /><button class="st-btn primary sm" @click="createGift">创建</button></div></div></div>
  </div>
</template>

<style scoped>
.finance-filterbar{align-items:center}.finance-date-control{display:flex;align-items:center;gap:8px;flex-wrap:wrap}.finance-date-label{font-size:11px;color:var(--st-muted);white-space:nowrap}.finance-date-picker{width:180px;flex:0 0 180px}.finance-date-shortcuts{display:flex;gap:4px;flex-wrap:wrap}.st-modal-bg.close-confirm-bg{z-index:120}.st-modal.close-confirm-modal{width:min(500px,100%)}.close-confirm-date{display:flex;justify-content:space-between;align-items:center;background:#0b0b0b;border:1px solid var(--st-border);border-radius:7px;padding:10px 12px;margin:12px 0;color:var(--st-muted);font-size:11px}.close-confirm-date b{color:var(--st-text);font-size:14px}.close-confirm-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:8px}.close-confirm-grid>div{display:flex;flex-direction:column;gap:4px;background:#0b0b0b;border:1px solid var(--st-border);border-radius:6px;padding:9px 10px}.close-confirm-grid span{font-size:10px;color:var(--st-muted)}.close-confirm-grid b{font-size:13px;color:var(--st-text)}.close-confirm-note{font-size:11px;line-height:1.7;color:var(--st-muted);background:#1b1510;border:1px solid #4a3a26;border-radius:6px;padding:9px 10px;margin:12px 0 0}.close-confirm-actions{display:flex;justify-content:flex-end;gap:8px;margin-top:14px}@media(max-width:700px){.finance-date-picker{width:160px;flex-basis:160px}.close-confirm-grid{grid-template-columns:1fr 1fr}}pre.code{background:#0b0b0b;border:1px solid var(--st-border);border-radius:6px;padding:10px;font-size:10px;color:var(--st-text-2);overflow:auto}.st-modal-bg{position:fixed;inset:0;background:#000000c9;backdrop-filter:blur(6px);z-index:50;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(560px,100%);background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:16px}
</style>
