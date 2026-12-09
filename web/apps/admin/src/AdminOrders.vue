<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
const mode = ref<'all'|'open'|'done'>('all')
const rows = ref<any[]>([])
const err = ref('')
const msg = ref('')
const expanded = ref<number | null>(null)
const filtered = computed(() => rows.value.filter(o => mode.value === 'all' ? true : mode.value === 'open' ? (o.status === 0 || o.status === 1) : o.status === 2))
async function load() {
  try { const r = await http.get<ApiResult<any>>('/v1/orders?page=1&pageSize=50'); if (r.code !== 0) throw new Error(r.message); rows.value = r.data.rows || [] } catch (e) { err.value = e instanceof Error ? e.message : '加载失败' }
}
function idem(p: string) { return `${p}:${Date.now()}:${Math.random().toString(36).slice(2, 8)}` }
async function pay(o: any) {
  const method = window.prompt('收款方式：CASH / POS_CARD / POS_QR / TRANSFER / BALANCE / TICKET / DEBT / COMP', 'CASH'); if (!method) return
  try { const r = await http.post<ApiResult<any>>(`/v1/orders/${o.id}/pay`, { method }, { headers: { 'Idempotency-Key': idem('admin-pay') } }); if (r.code !== 0) throw new Error(r.message); msg.value = '收款成功'; await load() } catch (e) { err.value = e instanceof Error ? e.message : '收款失败' }
}
async function deliver(o: any) { try { const r = await http.post<ApiResult<any>>(`/v1/orders/${o.id}/deliver`, {}); if (r.code !== 0) throw new Error(r.message); msg.value = '已交付'; await load() } catch (e) { err.value = e instanceof Error ? e.message : '交付失败' } }
async function refund(o: any) {
  const amount = Number(window.prompt('退款金额（元）', String((o.paidCent - o.refundedCent) / 100))) * 100; const reason = window.prompt('退款原因', '后台退款'); if (!reason) return
  try { const r = await http.post<ApiResult<any>>(`/v1/orders/${o.id}/refund`, { amountCent: Math.round(amount), reason, method: 'CASH' }, { headers: { 'Idempotency-Key': idem('admin-refund') } }); if (r.code !== 0) throw new Error(r.message); msg.value = '已退款'; await load() } catch (e) { err.value = e instanceof Error ? e.message : '退款失败' }
}
function money(c: number | undefined) { return '¥' + ((c || 0) / 100).toFixed(2) }
function status(s: number) { return ({ 0:'待处理',1:'配送中',2:'已完成',3:'已关闭',4:'已退款' } as any)[s] || '—' }
function statusClass(s: number) { return s === 2 ? 'green' : s === 4 ? 'red' : s === 3 ? 'gray' : 'gold' }
function time(s: string) { return (s || '').replace('T', ' ').slice(0, 16) }
onMounted(load)
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-tabs"><button :class="{on:mode==='all'}" @click="mode='all'">全部订单</button><button :class="{on:mode==='open'}" @click="mode='open'">进行中</button><button :class="{on:mode==='done'}" @click="mode='done'">已完成</button></div>
      <div class="st-filterbar"><select class="st-select"><option>全部状态</option></select><input class="st-input" placeholder="玩家 ID" style="width:160px" /><button class="st-btn primary" @click="load">查询</button><button class="st-btn ghost" @click="load">重置</button><span class="st-spacer"></span><span class="st-tiny">Total {{ filtered.length }}</span></div>
      <div class="st-table-wrap"><table class="st-table"><thead><tr><th></th><th>订单 ID</th><th>玩家</th><th>玩家昵称</th><th>状态</th><th>下单时间</th><th>支付拆分</th><th>操作</th></tr></thead><tbody>
        <template v-for="o in filtered" :key="o.id"><tr><td><button class="st-btn link" @click="expanded=expanded===o.id?null:o.id">{{ expanded===o.id?'⌄':'›' }}</button></td><td class="st-mono">{{ o.id }}</td><td>{{ o.sid }}</td><td>{{ o.playerName }}</td><td><span class="st-tag" :class="statusClass(o.status)">{{ status(o.status) }}</span></td><td>{{ time(o.createdAt) }}</td><td>{{ o.paidCent ? money(o.paidCent) : '未支付' }}<span v-if="o.refundedCent" class="st-tiny"> · 退 {{ money(o.refundedCent) }}</span></td><td><button v-if="o.status===0||o.status===1" class="st-btn ghost sm" @click="pay(o)">收款</button> <button v-if="o.status===0||o.status===1" class="st-btn ghost sm" @click="deliver(o)">交付</button> <button v-if="o.paidCent>o.refundedCent" class="st-btn danger sm" @click="refund(o)">售后处理</button></td></tr>
          <tr v-if="expanded===o.id"><td colspan="8"><div class="detail-line"><span>应收 {{ money(o.totalCent) }}</span><span>已收 {{ money(o.paidCent) }}</span><span>已退 {{ money(o.refundedCent) }}</span><span>{{ o.itemCount }} 件商品</span><span>配送 {{ o.deliveryType }} · {{ o.deliveryPosition || '—' }}</span></div></td></tr></template>
      </tbody></table><div v-if="!filtered.length" class="st-empty" style="margin:12px">暂无订单</div></div>
      <div class="st-pagination"><span>Total {{ filtered.length }}</span><span>20/page</span><span class="pager">‹</span><span class="pager on">1</span><span class="pager">›</span></div>
    </div>
  </div>
</template>

<style scoped>
.pager{min-width:24px;height:24px;display:grid;place-items:center;border:1px solid var(--st-border);border-radius:4px}.pager.on{background:var(--st-accent);border-color:var(--st-accent);color:#fff}.detail-line{display:flex;gap:18px;flex-wrap:wrap;font-size:11px;color:var(--st-muted);padding:8px 4px;background:#0b0b0b;border-radius:5px}
</style>
