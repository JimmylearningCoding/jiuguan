<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'

const props = defineProps<{ mode: string }>()
const loading = ref(false)
const error = ref('')
const notice = ref('')
const gifts = ref<any[]>([])
const products = ref<any[]>([])
const finance = ref<any>({})
const closes = ref<any[]>([])
const rankData = ref<any>({})
const orders = ref<any[]>([])
const financeDate = ref(new Date().toISOString().slice(0, 10))
const issue = ref({ giftId: 1, playerSid: '1005204' })
const issued = ref<any>(null)
const giftForm = ref({ name: '', category: 'GENERAL', description: '', unit: '份', rewardType: 'TICKET', rewardItemId: 1001, quantity: 1, expireDays: 30 })

async function get<T>(path: string): Promise<T> {
  const res = await http.get<ApiResult<T>>(path)
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}
async function post<T>(path: string, body: any, idem?: string): Promise<T> {
  const config = idem ? { headers: { 'Idempotency-Key': idem } } : undefined
  const res = await http.post<ApiResult<T>>(path, body, config)
  if (res.code !== 0) throw new Error(res.message)
  return res.data
}
function ok(m: string) { notice.value = m; error.value = ''; setTimeout(() => notice.value = '', 2000) }
function fail(e: unknown) { error.value = e instanceof Error ? e.message : '操作失败' }
function money(c: number | undefined) { return '¥' + ((c || 0) / 100).toFixed(2) }
function status(s: number) { return ({ 0: '待处理', 1: '配送中', 2: '已完成', 3: '已关闭', 4: '已退款' } as any)[s] || '—' }

async function load() {
  loading.value = true; error.value = ''
  try {
    if (props.mode === 'gifts') {
      gifts.value = await get<any[]>('/v1/gifts')
      products.value = await get<any[]>('/v1/gifts/reward-products')
    } else if (props.mode === 'finance') {
      finance.value = await get<any>(`/v1/finance/reconciliation?date=${financeDate.value}`)
      const c = await get<any>('/v1/finance/closes?page=1&pageSize=20'); closes.value = c.rows || []
    } else if (props.mode === 'rank') {
      rankData.value = await get<any>('/v1/rank/overview')
    } else if (props.mode === 'orders') {
      const r = await get<any>('/v1/orders?page=1&pageSize=50'); orders.value = r.rows || []
    }
  } catch (e) { fail(e) } finally { loading.value = false }
}
async function createGift() {
  try {
    const contents = giftForm.value.rewardType ? [{ rewardType: giftForm.value.rewardType, rewardItemId: giftForm.value.rewardItemId, quantity: giftForm.value.quantity, expireDays: giftForm.value.expireDays }] : []
    await post('/v1/gifts', { name: giftForm.value.name, category: giftForm.value.category, description: giftForm.value.description, unit: giftForm.value.unit, status: 1, contents })
    ok('礼包已创建'); giftForm.value.name = ''; await load()
  } catch (e) { fail(e) }
}
async function issueGift() {
  try {
    issued.value = await post(`/v1/gifts/${issue.value.giftId}/issue`, { playerSid: issue.value.playerSid, expireDays: 30 }, `admin-issue:${Date.now()}`)
    ok('已发放'); await load()
  } catch (e) { fail(e) }
}
async function closeFinance() {
  try { await post('/v1/finance/closes', { date: financeDate.value, remark: '后台日结' }); ok('日结完成'); await load() } catch (e) { fail(e) }
}
async function exportCsv() {
  const token = sessionStorage.getItem('somtop.accessToken') || ''
  const res = await fetch(`/api/v1/finance/export?date=${financeDate.value}`, { headers: { Authorization: `Bearer ${token}` } })
  if (!res.ok) { error.value = '导出失败'; return }
  const blob = await res.blob(); const a = document.createElement('a'); a.href = URL.createObjectURL(blob); a.download = `finance-${financeDate.value}.csv`; a.click(); URL.revokeObjectURL(a.href)
}
async function pay(o: any) {
  const method = window.prompt('收款方式', 'CASH'); if (!method) return
  try { await post(`/v1/orders/${o.id}/pay`, { method }, `admin-pay:${o.id}:${Date.now()}`); ok('已收款'); await load() } catch (e) { fail(e) }
}
async function deliver(o: any) { try { await post(`/v1/orders/${o.id}/deliver`, {}); ok('已交付'); await load() } catch (e) { fail(e) } }
async function refund(o: any) {
  const amount = Number(window.prompt('退款金额（元）', String((o.paidCent - o.refundedCent) / 100))) * 100
  const reason = window.prompt('退款原因', '后台退款'); if (!reason) return
  try { await post(`/v1/orders/${o.id}/refund`, { amountCent: Math.round(amount), reason, method: 'CASH' }, `admin-refund:${o.id}:${Date.now()}`); ok('已退款'); await load() } catch (e) { fail(e) }
}
watch(() => props.mode, load)
onMounted(load)
</script>

<template>
  <div class="m9">
    <p v-if="notice" class="ok">{{ notice }}</p><p v-if="error" class="err">{{ error }}</p>

    <template v-if="mode==='gifts'">
      <div class="grid">
        <div class="panel"><h3>新建礼包</h3><div class="form"><input v-model="giftForm.name" placeholder="礼包名" /><input v-model="giftForm.description" placeholder="简介" /><select v-model="giftForm.category"><option>GENERAL</option><option>MATCH</option><option>MEMBER</option></select><select v-model="giftForm.rewardType"><option>TICKET</option><option>DRINK_CARD</option><option>PACKAGE</option><option>PHYSICAL</option></select><input v-model.number="giftForm.rewardItemId" type="number" placeholder="奖励 ID" /><input v-model.number="giftForm.quantity" type="number" placeholder="数量" /><button class="primary" @click="createGift">创建</button></div></div>
        <div class="panel"><h3>发放礼包</h3><div class="form"><select v-model.number="issue.giftId"><option v-for="g in gifts" :key="g.id" :value="g.id">{{ g.name }}</option></select><input v-model="issue.playerSid" placeholder="玩家 SID" /><button class="primary" @click="issueGift">发放</button></div><pre v-if="issued">{{ JSON.stringify(issued,null,2) }}</pre></div>
      </div>
      <div class="panel"><h3>礼包列表</h3><div class="tr th"><span>ID</span><span>名称</span><span>分类</span><span>内容</span><span>状态</span></div><div class="tr" v-for="g in gifts" :key="g.id"><span>{{ g.id }}</span><span>{{ g.name }}</span><span>{{ g.category }}</span><span>{{ (g.contents||[]).map((c:any)=>c.rewardType+'×'+c.quantity).join(' / ') }}</span><span>{{ g.status===1?'启用':'停用' }}</span></div></div>
      <div class="panel"><h3>实物库存</h3><div class="tr th"><span>ID</span><span>名称</span><span>单位</span><span>库存</span><span>状态</span></div><div class="tr" v-for="p in products" :key="p.id"><span>{{ p.id }}</span><span>{{ p.name }}</span><span>{{ p.unit }}</span><span>{{ p.stock }}</span><span>{{ p.status===1?'启用':'停用' }}</span></div></div>
    </template>

    <template v-if="mode==='finance'">
      <div class="panel"><div class="form"><input v-model="financeDate" type="date" /><button @click="load">查询</button><button class="primary" @click="closeFinance">日结</button><button @click="exportCsv">导出 CSV</button></div><div class="cards"><div class="card"><span>毛收款</span><b>{{ money(finance.grossCent) }}</b></div><div class="card"><span>退款</span><b>{{ money(finance.refundCent) }}</b></div><div class="card"><span>净额</span><b>{{ money(finance.netCent) }}</b></div><div class="card"><span>状态</span><b>{{ finance.closed ? '已日结' : '未日结' }}</b></div></div></div>
      <div class="panel"><h3>收款方式</h3><div class="tr th"><span>方式</span><span>笔数</span><span>金额</span></div><div class="tr" v-for="m in finance.methods||[]" :key="m.method"><span>{{ m.method }}</span><span>{{ m.count }}</span><span>{{ money(m.amountCent) }}</span></div></div>
      <div class="panel"><h3>日结历史</h3><div class="tr th"><span>日期</span><span>毛收</span><span>退款</span><span>净额</span><span>状态</span></div><div class="tr" v-for="c in closes" :key="c.id"><span>{{ c.bizDate }}</span><span>{{ money(c.grossCent) }}</span><span>{{ money(c.refundCent) }}</span><span>{{ money(c.netCent) }}</span><span>已结</span></div></div>
    </template>

    <template v-if="mode==='rank'">
      <div class="panel"><h3>{{ rankData.season?.name || '赛季' }}</h3><p class="muted">{{ rankData.season?.startAt }} — {{ rankData.season?.endAt }}</p><div class="tr th"><span>段位</span><span>最低分</span><span>Rebuy 筹码</span></div><div class="tr" v-for="t in rankData.tiers||[]" :key="t.id"><span>{{ t.name }}</span><span>{{ t.minScore }}</span><span>{{ t.rebuyChips }}</span></div></div>
      <div class="panel"><h3>段位榜</h3><div class="tr" v-for="(r,i) in rankData.rankings||[]" :key="r.sid"><span>{{ i+1 }}</span><span>{{ r.name }}</span><span>{{ r.sid }}</span><span>{{ r.score }}</span></div></div>
    </template>

    <template v-if="mode==='orders'">
      <div class="panel"><h3>订单</h3><div class="tr th"><span>ID</span><span>玩家</span><span>应收</span><span>已收</span><span>状态</span><span>操作</span></div><div class="tr" v-for="o in orders" :key="o.id"><span>{{ o.id }}</span><span>{{ o.playerName }}</span><span>{{ money(o.totalCent) }}</span><span>{{ money(o.paidCent) }}</span><span>{{ status(o.status) }}</span><span class="ops"><button v-if="o.status===0||o.status===1" @click="pay(o)">收款</button><button v-if="o.status===0||o.status===1" @click="deliver(o)">交付</button><button v-if="o.paidCent>o.refundedCent" class="danger" @click="refund(o)">退款</button></span></div></div>
    </template>
  </div>
</template>

<style scoped>
.m9{font-size:12px}.ok{color:#7fc79a;font-size:11px}.err{color:#e0565f;font-size:11px}.grid{display:grid;grid-template-columns:1fr 1fr;gap:12px}.panel{background:#141416;border:1px solid #2b2b2f;border-radius:9px;padding:14px;margin-bottom:12px}.panel h3{font-size:13px;margin:0 0 9px}.form{display:flex;flex-wrap:wrap;gap:7px}.form input,.form select{background:#0b0b0c;border:1px solid #343438;color:#f4ede1;border-radius:5px;padding:7px 9px;font-size:11px}.form button{border:1px solid #343438;background:#141416;color:#cfc7bb;border-radius:5px;padding:7px 10px;font-size:11px}.form .primary{background:#b52a32;border-color:#b52a32;color:#fff;font-weight:700}.tr{display:grid;grid-template-columns:60px 1.2fr 1fr 1.1fr 1fr 1fr;gap:7px;padding:8px 4px;border-bottom:1px solid #222;font-size:11px;color:#cfc7bb;align-items:center}.tr.th{color:#9c9489;border-color:#333}.cards{display:grid;grid-template-columns:repeat(4,1fr);gap:8px;margin-top:10px}.card{background:#0b0b0c;border:1px solid #2b2b2f;border-radius:7px;padding:10px}.card span{display:block;color:#9c9489;font-size:9px}.card b{display:block;margin-top:4px;font-size:15px}.muted{color:#9c9489;font-size:10px}.ops{display:flex;gap:4px}.ops button{background:#141416;border:1px solid #343438;color:#cfc7bb;border-radius:4px;padding:4px 6px;font-size:9px}.ops .danger{color:#e0565f;border-color:#5c2025}pre{background:#0b0b0c;border:1px solid #242428;border-radius:6px;padding:9px;color:#cfc7bb;font-size:10px;overflow:auto}@media(max-width:1000px){.grid{grid-template-columns:1fr}.tr{grid-template-columns:50px 1fr 1fr;gap:4px}.tr>*:nth-child(n+4){display:none}}
</style>
