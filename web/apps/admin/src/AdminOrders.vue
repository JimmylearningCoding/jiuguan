<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
const props = defineProps<{ initialMode?: 'all'|'open'; permissions?: string[]; live?: boolean }>()
const mode = ref<'all'|'open'|'done'>(props.initialMode || 'all')
const rows = ref<any[]>([])
const page = ref(1)
const pageSize = 50
const total = ref(0)
const err = ref(''); const msg = ref('')
const deliverTarget = ref<any>(null); const delivering = ref<number|null>(null); const deliverErr = ref('')
const exporting = ref(false)
const statusFilter = ref('')
const recordType = ref('all')
const keyword = ref('')
const expanded = ref<string | number | null>(null)
const details = ref<Record<string | number, any>>({})
const detailLoading = ref<string | number | null>(null)
const filtered = computed(() => mode.value === 'open' ? rows.value.slice((page.value-1)*pageSize,page.value*pageSize) : rows.value)
async function openOrders(status:number, search?:string){
  const results:any[]=[]
  let current=1
  while(true){
    const r=await http.get<ApiResult<any>>('/v1/orders',{params:{status,keyword:search,page:current,pageSize:100}})
    if(r.code!==0) throw new Error(r.message)
    results.push(...(r.data.rows||[]))
    if(results.length >= Number(r.data.total||0) || !(r.data.rows||[]).length) return results
    current++
  }
}
async function load() {
  try {
    details.value={}
    const search = keyword.value.trim() || undefined
    const status = statusFilter.value === '' ? undefined : Number(statusFilter.value)
    const allowed = mode.value === 'open' ? [0,1] : mode.value === 'done' ? [2] : [0,1,2,3,4]
    if(mode.value==='all'){
      const r = await http.get<ApiResult<any>>('/v1/orders',{params:{page:page.value,pageSize,status,keyword:search,recordType:recordType.value}})
      if (r.code !== 0) throw new Error(r.message)
      rows.value = r.data.rows || []
      total.value=Number(r.data.total||0)
      expanded.value=null
    } else if(mode.value==='open'){
      let values:any[] = []
      if(status === undefined){
        const [pending,delivering]=await Promise.all([openOrders(0,search),openOrders(1,search)])
        values=[...pending,...delivering]
      } else if (allowed.includes(status)) {
        values=await openOrders(status,search)
      }
      rows.value=values.sort((a:any,b:any)=>String(b.createdAt).localeCompare(String(a.createdAt)))
      total.value=rows.value.length
      page.value=Math.min(page.value,Math.max(1,Math.ceil(total.value/pageSize)))
      expanded.value=null
    } else {
      if (status !== undefined && !allowed.includes(status)) {
        rows.value=[]; total.value=0; page.value=1; expanded.value=null; return
      }
      const r = await http.get<ApiResult<any>>('/v1/orders',{params:{page:page.value,pageSize,status:status ?? (mode.value==='done'?2:undefined),keyword:search}})
      if (r.code !== 0) throw new Error(r.message)
      rows.value = r.data.rows || []
      total.value=Number(r.data.total||0)
      expanded.value=null
    }
  } catch (e) { err.value = e instanceof Error ? e.message : '加载失败' }
}
function money(c: number | undefined) { return '¥' + ((c || 0) / 100).toFixed(2) }
function status(s: number, type?: string) { if (Number(s) === 0 && type === 'PACKAGE_ONLINE') return '待支付'; return ({ 0:'待处理',1:'配送中',2:'已完成',3:'已关闭',4:'已退款' } as any)[s] || '—' }
function statusClass(s: number) { return s === 2 ? 'green' : s === 4 ? 'red' : s === 3 ? 'gray' : 'gold' }
function orderType(o:any) { return o.deliveryType==='PACKAGE_POS' ? 'POS 机支付' : o.deliveryType==='PACKAGE_ONLINE' ? '在线支付' : o.deliveryType==='DRINK_CARD' ? '酒卡支付' : '其他订单' }
function rowKey(o:any){ return o.recordId || o.id }
function relatedOrder(o:any){ return o.recordType ? {...o,id:o.orderId,status:o.orderStatus,drinkCardUnits:o.deliveryType==='DRINK_CARD'?o.quantity:o.drinkCardUnits,handlerName:o.operatorName,handlerUsername:o.operatorUsername} : o }
function recordTypeLabel(o:any){ return ({PAYMENT:'付款记录',DRINK_CARD:'酒卡消耗记录',GAME_CARD:'游戏卡消耗记录',GIFT:'兑换记录'} as Record<string,string>)[o.recordType] || orderType(o) }
function recordStatus(o:any){ return o.statusText || status(o.status,o.deliveryType) }
function recordOperator(o:any){ const name=String(o.operatorName||o.operatorUsername||'').trim(); return name || '系统/历史未记录' }
function recordValue(o:any){
  if(o.recordType==='PAYMENT') return o.direction==='ORDER' && !Number(o.amountCent) ? `应收 ${money(o.totalCent)} · 未入账` : money(o.amountCent)
  if(o.recordType==='DRINK_CARD') return `${drinkCards(Number(o.quantity||0))}（${o.quantity||0} Units）`
  if(o.recordType==='GAME_CARD') return `${o.quantity||0} 张`
  if(o.recordType==='GIFT') return `${o.quantity||1} ${o.unit||'份'}`
  return o.deliveryType==='DRINK_CARD' ? drinkCards(o.drinkCardUnits)+'酒卡' : o.paidCent ? money(o.paidCent) : '未支付'
}
function handlerName(o:any) { if(o.recordType) return recordOperator(o); if (o.deliveryType==='PACKAGE_ONLINE') return Number(o.status) === 2 ? '在线支付（系统）' : '待支付'; const name = String(o.handlerName || o.handlerUsername || '').trim(); if (name) return name; return o.handlerId ? '员工#' + o.handlerId : (Number(o.status) === 2 ? '—' : '待确认') }
function handlerLabel(o:any) { if (o.deliveryType==='PACKAGE_ONLINE') return handlerName(o); const rawName = String(o.handlerName || o.handlerUsername || '').trim(); const name = rawName || (o.handlerId ? '员工#' + o.handlerId : (Number(o.status) === 2 ? '—' : '待确认')); const username = String(o.handlerUsername || '').trim(); return username && username !== name ? `${name}（${username}）` : name }
function paymentMethod(method:string) { return ({POS_CARD:'POS 刷卡',POS_QR:'POS 扫码',CASH:'现金',TRANSFER:'转账',BALANCE:'余额',TICKET:'券卡',DEBT:'欠费',COMP:'免单',LAKALA:'拉卡拉',MOCK:'模拟支付'} as Record<string,string>)[method] || method }
function drinkCards(units:number) { return ((units || 0)/1000).toFixed(1)+' 张' }
function itemName(item:any) { try { return JSON.parse(item.snapshotJson || '{}').name || `商品 #${item.itemId}` } catch { return `商品 #${item.itemId}` } }
async function toggleDetail(o:any) {
  const key=rowKey(o), order=relatedOrder(o)
  if(!order.id) return
  if(expanded.value===key){ expanded.value=null; return }
  expanded.value=key
  if(details.value[key]) return
  detailLoading.value=key
  try {
    const r=await http.get<ApiResult<any>>(`/v1/orders/${order.id}`)
    if(r.code!==0) throw new Error(r.message)
    details.value[key]=r.data
  } catch(e) { err.value=e instanceof Error?e.message:'订单明细加载失败' }
  finally { detailLoading.value=null }
}
function time(s: string) { return (s || '').replace('T', ' ').slice(0, 16) }
const canDeliverPermission = computed(()=> (props.permissions || []).includes('order:deliver'))
const canExportPermission = computed(()=> (props.permissions || []).includes('order:view'))
function canDeliverOrder(o:any) {
  o=relatedOrder(o)
  if (!canDeliverPermission.value || !o.id || Number(o.status) === 2) return false
  if (o.deliveryType === 'PACKAGE_POS' || o.deliveryType === 'PACKAGE_ONLINE') return false
  if (o.deliveryType === 'DRINK_CARD') return Number(o.status) === 1
  return (Number(o.status) === 0 || Number(o.status) === 1)
    && Number(o.paidCent || 0) >= Number(o.totalCent || 0)
}
async function exportOrders() {
  if (exporting.value) return
  exporting.value = true; msg.value = ''; err.value = ''
  try {
    const token = sessionStorage.getItem('somtop.accessToken') || ''
    const query = new URLSearchParams(); query.set('mode', mode.value)
    if (statusFilter.value !== '') query.set('status', statusFilter.value)
    if (keyword.value.trim()) query.set('keyword', keyword.value.trim())
    const res = await fetch(`/api/v1/orders/export?${query.toString()}`, { headers: { Authorization: `Bearer ${token}` } })
    if (!res.ok) {
      let message = '导出失败'
      try { const body = await res.json(); message = body.message || message } catch { /* ignore non-json */ }
      throw new Error(message)
    }
    const blob = await res.blob(); if (!blob.size) throw new Error('导出文件为空')
    const d = new Date(); const p = (n:number) => String(n).padStart(2, '0')
    const stamp = `${d.getFullYear()}${p(d.getMonth()+1)}${p(d.getDate())}_${p(d.getHours())}${p(d.getMinutes())}`
    const a = document.createElement('a'); const url = URL.createObjectURL(blob)
    a.href = url; a.download = `吧台订单明细_${stamp}.xlsx`; a.click(); URL.revokeObjectURL(url)
    msg.value = '订单明细已导出'
  } catch (e) { err.value = e instanceof Error ? e.message : '导出失败' } finally { exporting.value = false }
}
function askDeliver(o:any) {
  if (!canDeliverOrder(o)) return
  deliverErr.value=''; deliverTarget.value=relatedOrder(o)
}
async function confirmDeliver() {
  if (!deliverTarget.value || delivering.value) return
  const target = deliverTarget.value
  delivering.value = target.id; deliverErr.value=''
  try {
    const r = await http.post<ApiResult<any>>(`/v1/orders/${target.id}/deliver`, {})
    if (r.code !== 0) throw new Error(r.message)
    msg.value = `订单 #${target.id} 已确认送达`
    deliverTarget.value = null
    await load()
  } catch (e) { deliverErr.value = e instanceof Error ? e.message : '确认送达失败' }
  finally { delivering.value = null }
}
function searchOrders(){ page.value=1; load() }
function resetFilters(){ statusFilter.value=''; recordType.value='all'; keyword.value=''; page.value=1; load() }
function switchMode(next:'all'|'open'|'done'){ mode.value=next; statusFilter.value=''; recordType.value='all'; page.value=1; load() }
function changePage(next:number){ if(next<1 || next>Math.max(1,Math.ceil(total.value/pageSize))) return; page.value=next; if(mode.value!=='open') load() }
function onNewOrder() {
  if (!props.live) return
  page.value = 1
  load()
}
onMounted(() => { window.addEventListener('somtop:new-orders', onNewOrder); load() })
onUnmounted(() => window.removeEventListener('somtop:new-orders', onNewOrder))
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-tabs"><button :class="{on:mode==='all'}" @click="switchMode('all')">全部订单</button><button :class="{on:mode==='open'}" @click="switchMode('open')">待处理</button><button :class="{on:mode==='done'}" @click="switchMode('done')">已完成</button></div>
      <div class="st-filterbar"><select v-model="statusFilter" class="st-select"><option value="">全部状态</option><option value="0">待处理</option><option value="1">配送中</option><option value="2">已完成</option><option value="3">已关闭</option><option value="4">已退款</option></select><select v-if="mode==='all'" v-model="recordType" class="st-select" @change="searchOrders"><option value="all">全部类型</option><option value="PAYMENT">付款记录</option><option value="DRINK_CARD">酒卡消耗记录</option><option value="GAME_CARD">游戏卡消耗记录</option><option value="GIFT">兑换记录</option></select><input v-model="keyword" class="st-input" placeholder="业务编号 / 玩家ID / 昵称" style="width:200px" @keyup.enter="searchOrders" /><button class="st-btn primary" @click="searchOrders">查询</button><button class="st-btn ghost" @click="resetFilters">重置</button><button v-if="canExportPermission && mode!=='all'" class="st-btn ghost" :disabled="exporting" title="导出当前筛选结果的订单明细 Excel" @click="exportOrders">{{ exporting ? '导出中…' : '导出报表' }}</button><span class="st-spacer"></span><span class="st-tiny">Total {{ total }}</span></div>
      <div v-if="mode==='all'" class="st-table-wrap"><table class="st-table"><thead><tr><th></th><th>业务编号</th><th>玩家</th><th>记录内容</th><th>经手人</th><th>记录类型</th><th>状态</th><th>发生时间</th><th>金额 / 数量</th><th>操作</th></tr></thead><tbody>
        <template v-for="r in rows" :key="r.recordId"><tr><td><button v-if="r.orderId" class="st-btn link" :aria-label="`查看订单 ${r.orderId} 明细`" @click="toggleDetail(r)">{{ expanded===r.recordId?'⌄':'›' }}</button><span v-else>—</span></td><td class="st-mono">{{ r.businessNo }}</td><td><div>{{ r.playerName }}</div><small class="st-tiny">{{ r.playerSid }}</small></td><td class="order-products"><div>{{ r.productSummary || '—' }}</div><small v-if="r.actualContent">{{ r.actualContent }}</small><small v-if="r.historyNote" class="history-note">{{ r.historyNote }}</small></td><td>{{ recordOperator(r) }}</td><td><span class="st-tag" :class="r.recordType==='GIFT'?'gold':'gray'">{{ recordTypeLabel(r) }}</span><small v-if="r.direction==='REFUND'" class="direction-label">退款方向</small></td><td><span class="st-tag" :class="statusClass(r.status)">{{ recordStatus(r) }}</span></td><td>{{ time(r.createdAt) }}</td><td>{{ recordValue(r) }}</td><td><button v-if="canDeliverOrder(r)" class="st-btn primary sm" @click="askDeliver(r)">确认送达</button><span v-else>—</span></td></tr>
          <tr v-if="expanded===r.recordId"><td colspan="10"><div v-if="detailLoading===r.recordId" class="detail-line">正在读取关联订单…</div><div v-else-if="details[r.recordId]" class="order-detail"><div class="detail-line"><span>订单 #{{ r.orderId }}</span><span>应收 {{ money(details[r.recordId].order.totalCent) }}</span><span>已收 {{ money(details[r.recordId].order.paidCent) }}</span><span>状态 {{ status(details[r.recordId].order.status,details[r.recordId].order.deliveryType) }}</span></div><div v-for="item in details[r.recordId].items" :key="item.id" class="detail-line"><b>{{ itemName(item) }}</b><span>× {{ item.quantity }}</span><span v-if="item.unitPriceCent">单价 {{ money(item.unitPriceCent) }}</span></div><div v-for="payment in details[r.recordId].payments" :key="payment.id" class="detail-line"><b>{{ paymentMethod(payment.method) }}</b><span>{{ money(payment.amountCent) }}</span><span>{{ time(payment.paidAt) }}</span></div><div v-for="refundRow in details[r.recordId].refunds" :key="refundRow.id" class="detail-line">退款 {{ money(refundRow.amountCent) }} · {{ paymentMethod(refundRow.method) }} · {{ time(refundRow.refundedAt) }}</div></div><div v-else class="detail-line">明细读取失败，可再次点击展开重试。</div></td></tr>
        </template>
      </tbody></table><div v-if="!rows.length" class="st-empty" style="margin:12px">暂无记录</div></div>
      <div v-else class="st-table-wrap"><table class="st-table"><thead><tr><th></th><th>订单 ID</th><th>玩家</th><th>玩家昵称</th><th>商品</th><th>位置</th><th>经手人</th><th>类型</th><th>状态</th><th>下单时间</th><th>支付</th><th>操作</th></tr></thead><tbody>
        <template v-for="o in filtered" :key="o.id"><tr><td><button class="st-btn link" :aria-label="`查看订单 ${o.id} 明细`" @click="toggleDetail(o)">{{ expanded===o.id?'⌄':'›' }}</button></td><td class="st-mono">{{ o.id }}</td><td>{{ o.sid }}</td><td>{{ o.playerName }}</td><td class="order-products">{{ o.productSummary || '—' }}</td><td class="delivery-position">{{ o.deliveryPosition || '—' }}</td><td class="order-handler" :title="handlerLabel(o)">{{ handlerName(o) }}</td><td><span class="st-tag" :class="o.deliveryType==='PACKAGE_POS'||o.deliveryType==='PACKAGE_ONLINE'?'gold':'gray'">{{ orderType(o) }}</span></td><td><span class="st-tag" :class="statusClass(o.status)">{{ status(o.status, o.deliveryType) }}</span></td><td>{{ time(o.createdAt) }}</td><td>{{ o.deliveryType==='DRINK_CARD' ? drinkCards(o.drinkCardUnits)+'酒卡' : o.paidCent ? money(o.paidCent) : '未支付' }}<span v-if="o.refundedCent" class="st-tiny"> · 退 {{ money(o.refundedCent) }}</span></td><td><button v-if="canDeliverOrder(o)" class="st-btn primary sm" :disabled="delivering===o.id" @click="askDeliver(o)">{{ delivering===o.id ? '提交中…' : '确认送达' }}</button><span v-else-if="Number(o.status)===2" class="st-tiny">已完成</span></td></tr>
          <tr v-if="expanded===o.id"><td colspan="12"><div v-if="detailLoading===o.id" class="detail-line">正在读取订单明细…</div><div v-else-if="details[o.id]" class="order-detail"><div class="detail-line"><span>订单 #{{ o.id }}</span><span>应收 {{ o.deliveryType==='DRINK_CARD' ? drinkCards(o.drinkCardUnits)+'酒卡' : money(o.totalCent) }}</span><span>已收 {{ o.deliveryType==='DRINK_CARD' ? drinkCards(o.drinkCardUnits)+'酒卡' : money(o.paidCent) }}</span><span v-if="o.refundedCent">已退 {{ money(o.refundedCent) }}</span><span v-if="o.deliveryPosition">送达 {{ o.deliveryPosition }}</span><span>经手人 {{ handlerLabel(o) }}</span></div><div v-for="item in details[o.id].items" :key="item.id" class="detail-line"><b>{{ itemName(item) }}</b><span>× {{ item.quantity }}</span><span v-if="o.deliveryType!=='DRINK_CARD'">单价 {{ money(item.unitPriceCent) }}</span></div><div v-for="payment in details[o.id].payments" :key="payment.id" class="detail-line"><b>{{ paymentMethod(payment.method) }}</b><span>{{ money(payment.amountCent) }}</span><span>{{ time(payment.paidAt) }}</span><span>{{ payment.remark }}</span></div><div v-if="o.deliveryType==='DRINK_CARD'" class="detail-line">下单时已从玩家资产扣除酒卡，送达时不再扣卡。</div><div v-for="refundRow in details[o.id].refunds" :key="refundRow.id" class="detail-line">退款 {{ money(refundRow.amountCent) }} · {{ paymentMethod(refundRow.method) }} · {{ time(refundRow.refundedAt) }}</div></div><div v-else class="detail-line">明细读取失败，可再次点击展开重试。</div></td></tr></template>
      </tbody></table><div v-if="!filtered.length" class="st-empty" style="margin:12px">暂无订单</div></div>
      <div class="st-pagination"><span>Total {{ total }}</span><span>{{ pageSize }}/page</span><button class="st-btn ghost sm" :disabled="page<=1" @click="changePage(page-1)">上一页</button><span>{{ page }} / {{ Math.max(1,Math.ceil(total/pageSize)) }}</span><button class="st-btn ghost sm" :disabled="page*pageSize>=total" @click="changePage(page+1)">下一页</button></div>
    </div>

    <div v-if="deliverTarget" class="st-modal-bg" @click.self="!delivering && (deliverTarget=null)">
      <div class="st-modal deliver-modal">
        <div class="st-panel-head"><h2>确认订单送达</h2><button class="st-btn ghost sm" :disabled="!!delivering" @click="!delivering && (deliverTarget=null)">关闭</button></div>
        <p class="st-tiny">订单 #{{ deliverTarget.id }} · {{ deliverTarget.playerName }}（{{ deliverTarget.sid }}）</p>
        <div class="deliver-meta">
          <span>商品</span><b>{{ deliverTarget.productSummary || '—' }}</b>
          <span>类型</span><b>{{ orderType(deliverTarget) }}</b>
          <span>送达位置</span><b>{{ deliverTarget.deliveryPosition || '—' }}</b>
          <span>支付</span><b>{{ deliverTarget.deliveryType==='DRINK_CARD' ? drinkCards(deliverTarget.drinkCardUnits)+'酒卡' : money(deliverTarget.paidCent || deliverTarget.totalCent) }}</b>
        </div>
        <p class="st-tiny deliver-note">确认后订单状态将变为“已完成”，并记录当前账号为经手人。{{ deliverTarget.deliveryType==='DRINK_CARD' ? '酒卡在下单时已扣除，本次确认不会再次扣卡。' : '' }}</p>
        <p v-if="deliverErr" class="st-notice red" style="margin-bottom:10px">{{ deliverErr }}</p>
        <div class="deliver-actions"><button class="st-btn ghost" :disabled="!!delivering" @click="deliverTarget=null">取消</button><button class="st-btn primary" :disabled="!!delivering" @click="confirmDeliver">{{ delivering ? '提交中…' : '确认送达' }}</button></div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.pager{min-width:24px;height:24px;display:grid;place-items:center;border:1px solid var(--st-border);border-radius:4px}.pager.on{background:var(--st-accent);border-color:var(--st-accent);color:#fff}.order-products{min-width:110px;max-width:240px;white-space:normal;line-height:1.5;color:#e8d3ad}.order-products small{display:block;color:var(--st-muted);margin-top:3px}.order-products .history-note{color:#f0b08a}.direction-label{display:block;color:#f08a8f;margin-top:4px}.delivery-position{min-width:120px;max-width:190px;white-space:normal;line-height:1.5;color:#e8d3ad}.order-handler{min-width:90px;max-width:150px;white-space:normal;line-height:1.5;color:#d5ad74}.detail-line{display:flex;gap:18px;flex-wrap:wrap;font-size:11px;color:var(--st-muted);padding:8px 4px;background:#0b0b0b;border-radius:5px}.st-modal-bg{position:fixed;inset:0;background:#000000d9;z-index:90;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(520px,100%);background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.deliver-meta{display:grid;grid-template-columns:80px 1fr;gap:8px 12px;margin:14px 0;padding:12px;background:#0b0b0b;border:1px solid var(--st-border);border-radius:6px;font-size:11px}.deliver-meta span{color:var(--st-muted)}.deliver-meta b{font-weight:500;word-break:break-word}.deliver-note{line-height:1.7}.deliver-actions{display:flex;justify-content:flex-end;gap:8px;margin-top:14px}
</style>
