<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'

const props = defineProps<{ mode: string }>()
const tab = ref<'players' | 'catalog'>(props.mode === 'catalog' ? 'catalog' : 'players')
watch(() => props.mode, (v) => { tab.value = v === 'catalog' ? 'catalog' : 'players' })

const players = ref<any[]>([])
const total = ref(0)
const keyword = ref('')
const selected = ref<any>(null)
const assets = ref<any>(null)
const catalog = ref<any>(null)
const tiers = ref<any[]>([])
const message = ref('')
const error = ref('')

const newName = ref('')
const newPhone = ref('')
const wallet = ref({ direction: 'CREDIT', amount: 0, principal: 0, bonus: 0, reason: '' })
const item = ref({ itemId: 1001, direction: 'CREDIT', quantity: 1, reason: '' })
const recharge = ref({ tierId: 1, method: 'POS_CARD' })

async function loadPlayers() {
  const res = await http.get<ApiResult<any>>('/v1/players?page=1&pageSize=50&keyword=' + encodeURIComponent(keyword.value))
  if (res.code !== 0) throw new Error(res.message)
  players.value = res.data.rows
  total.value = res.data.total
}

async function loadCatalog() {
  const [c, t] = await Promise.all([
    http.get<ApiResult<any>>('/v1/catalog'),
    http.get<ApiResult<any>>('/v1/recharge-tiers')
  ])
  if (c.code !== 0) throw new Error(c.message)
  catalog.value = c.data
  if (t.code === 0) tiers.value = t.data
  if (!tiers.value.length) recharge.value.tierId = 1
}

async function selectPlayer(p: any) {
  selected.value = p
  const res = await http.get<ApiResult<any>>(`/v1/players/${p.sid}/assets`)
  if (res.code !== 0) throw new Error(res.message)
  assets.value = res.data
}

async function createPlayer() {
  error.value = ''
  if (!newName.value.trim()) { error.value = '请输入玩家名称'; return }
  try {
    const res = await http.post<ApiResult<any>>('/v1/players', { name: newName.value, phone: newPhone.value })
    if (res.code !== 0) throw new Error(res.message)
    newName.value = ''; newPhone.value = ''; message.value = '玩家已创建'
    await loadPlayers()
  } catch (e) { error.value = e instanceof Error ? e.message : '创建失败' }
}

function idem(prefix: string) { return `${prefix}:${Date.now()}:${Math.random().toString(36).slice(2, 8)}` }

async function adjustWallet() {
  error.value = ''
  const amount = Math.round(Number(wallet.value.amount) * 100)
  if (!selected.value || amount <= 0) { error.value = '请选择玩家并输入金额'; return }
  try {
    const body: any = { direction: wallet.value.direction, amountCent: amount, reason: wallet.value.reason || '后台调整' }
    if (wallet.value.direction === 'CREDIT') {
      body.principalCent = Math.round(Number(wallet.value.principal) * 100)
      body.bonusCent = Math.round(Number(wallet.value.bonus) * 100)
      if (body.principalCent + body.bonusCent === 0) body.principalCent = amount
      if (body.principalCent + body.bonusCent !== amount) { error.value = '本金 + 赠金必须等于金额'; return }
    }
    const res = await http.post<ApiResult<any>>(`/v1/players/${selected.value.sid}/wallet-adjustments`, body, { headers: { 'Idempotency-Key': idem('ui-wallet') } })
    if (res.code !== 0) throw new Error(res.message)
    assets.value = res.data; message.value = '余额已调整'
    await loadPlayers()
  } catch (e) { error.value = e instanceof Error ? e.message : '调整失败' }
}

async function adjustItem() {
  error.value = ''
  if (!selected.value || item.value.quantity <= 0) { error.value = '请选择玩家并输入数量'; return }
  try {
    const res = await http.post<ApiResult<any>>(`/v1/players/${selected.value.sid}/item-adjustments`,
      { itemId: Number(item.value.itemId), direction: item.value.direction, quantity: Number(item.value.quantity), reason: item.value.reason || '后台调整' },
      { headers: { 'Idempotency-Key': idem('ui-item') } })
    if (res.code !== 0) throw new Error(res.message)
    assets.value = res.data; message.value = '券卡已调整'
  } catch (e) { error.value = e instanceof Error ? e.message : '调整失败' }
}

async function doRecharge() {
  error.value = ''
  if (!selected.value) { error.value = '请选择玩家'; return }
  try {
    const res = await http.post<ApiResult<any>>('/v1/recharges',
      { playerSid: selected.value.sid, tierId: Number(recharge.value.tierId), method: recharge.value.method },
      { headers: { 'Idempotency-Key': idem('ui-recharge') } })
    if (res.code !== 0) throw new Error(res.message)
    assets.value = res.data; message.value = '充值已登记'
    await loadPlayers()
  } catch (e) { error.value = e instanceof Error ? e.message : '充值失败' }
}

async function clearDebt(id: number) {
  const raw = window.prompt('清欠金额（元）', String((assets.value?.debts.find((d: any) => d.id === id)?.amountCent || 0) / 100))
  if (!raw) return
  try {
    const res = await http.post<ApiResult<any>>(`/v1/players/${selected.value.sid}/debts/${id}/clear`, { amountCent: Math.round(Number(raw) * 100), remark: '后台清欠' })
    if (res.code !== 0) throw new Error(res.message)
    await selectPlayer(selected.value); message.value = '已清欠'
  } catch (e) { error.value = e instanceof Error ? e.message : '清欠失败' }
}

async function voidDebt(id: number) {
  if (!window.confirm('确认作废该欠费？')) return
  try {
    const res = await http.post<ApiResult<any>>(`/v1/players/${selected.value.sid}/debts/${id}/void`, { reason: '后台作废' })
    if (res.code !== 0) throw new Error(res.message)
    await selectPlayer(selected.value); message.value = '欠费已作废'
  } catch (e) { error.value = e instanceof Error ? e.message : '作废失败' }
}

onMounted(async () => {
  try { await Promise.all([loadPlayers(), loadCatalog()]) } catch (e) { error.value = e instanceof Error ? e.message : '加载失败' }
})
</script>

<template>
  <div class="m2">
    <div class="m2-head">
      <div><div class="kicker">M2 · ASSETS & CATALOG</div><h2>{{ tab === 'players' ? '玩家资产' : '商品与套餐' }}</h2></div>
      <div class="tabs"><button :class="{ on: tab === 'players' }" @click="tab = 'players'">玩家资产</button><button :class="{ on: tab === 'catalog' }" @click="tab = 'catalog'">商品套餐</button></div>
    </div>
    <p v-if="message" class="ok">{{ message }}</p><p v-if="error" class="err">{{ error }}</p>

    <template v-if="tab === 'players'">
      <div class="bar"><input v-model="keyword" placeholder="SID / 名称 / 手机号" @keyup.enter="loadPlayers" /><button @click="loadPlayers">搜索</button><span class="count">{{ total }} 位玩家</span></div>
      <div class="create"><input v-model="newName" placeholder="新玩家名称" /><input v-model="newPhone" placeholder="手机号（可选）" /><button @click="createPlayer">+ 新增玩家</button></div>
      <div class="grid">
        <div class="table">
          <div class="th"><span>SID</span><span>玩家</span><span>本金</span><span>赠金</span><span>状态</span></div>
          <div v-for="p in players" :key="p.sid" class="tr" :class="{ sel: selected?.sid === p.sid }" @click="selectPlayer(p)">
            <span class="mono">{{ p.sid }}</span><span>{{ p.name }}<small>{{ p.phone || '—' }}</small></span><span>¥{{ ((p.principalCent || 0) / 100).toFixed(2) }}</span><span>¥{{ ((p.bonusCent || 0) / 100).toFixed(2) }}</span><span>{{ p.status === 1 ? '正常' : '停用' }}</span>
          </div>
        </div>
        <div v-if="assets" class="detail">
          <div class="who"><b>{{ assets.player.name }}</b><span>{{ assets.player.sid }}</span></div>
          <div class="wallet"><div><small>本金</small><b>¥{{ ((assets.wallet.principalCent || 0) / 100).toFixed(2) }}</b></div><div><small>赠金</small><b>¥{{ ((assets.wallet.bonusCent || 0) / 100).toFixed(2) }}</b></div></div>
          <h3>余额调整</h3>
          <div class="form"><select v-model="wallet.direction"><option>CREDIT</option><option>DEBIT</option></select><input v-model.number="wallet.amount" type="number" placeholder="金额（元）" /><input v-model.number="wallet.principal" type="number" placeholder="本金（元）" /><input v-model.number="wallet.bonus" type="number" placeholder="赠金（元）" /><input v-model="wallet.reason" placeholder="原因" /><button @click="adjustWallet">提交</button></div>
          <h3>券卡调整</h3>
          <div class="form"><input v-model.number="item.itemId" type="number" placeholder="itemId" /><select v-model="item.direction"><option>CREDIT</option><option>DEBIT</option></select><input v-model.number="item.quantity" type="number" placeholder="数量/Units" /><input v-model="item.reason" placeholder="原因" /><button @click="adjustItem">提交</button></div>
          <h3>充值</h3>
          <div class="form"><select v-model.number="recharge.tierId"><option v-for="t in tiers" :key="t.id" :value="t.id">{{ (t.amountCent / 100).toFixed(0) }} 元 + 赠 {{ (t.bonusCent / 100).toFixed(0) }}</option></select><select v-model="recharge.method"><option>POS_CARD</option><option>CASH</option><option>TRANSFER</option></select><button @click="doRecharge">登记充值</button></div>
          <h3>券卡批次</h3>
          <div class="batch" v-for="b in assets.itemBatches" :key="b.id"><span>{{ b.itemName }}<small v-if="b.itemType === 'DRINK_CARD'"> · {{ b.remaining }} Units</small></span><b>{{ b.itemType === 'DRINK_CARD' ? (b.remaining / 1000) : b.remaining }} {{ b.unit }}</b></div>
          <h3>欠费</h3>
          <div class="batch" v-for="d in assets.debts" :key="d.id"><span>{{ d.bizType }} · {{ d.remark || '欠费' }} <small>{{ d.status === 0 ? '待补' : d.status === 1 ? '已清' : '已作废' }}</small></span><b>¥{{ ((d.amountCent - d.paidCent) / 100).toFixed(2) }}</b><button v-if="d.status === 0" class="mini" @click="clearDebt(d.id)">清欠</button><button v-if="d.status === 0" class="mini ghost" @click="voidDebt(d.id)">作废</button></div>
        </div>
        <div v-else class="detail empty">选择左侧玩家查看资产</div>
      </div>
    </template>

    <template v-else>
      <div class="catalog">
        <div class="cat" v-for="c in catalog?.categories || []" :key="c.id">{{ c.name }}</div>
      </div>
      <div class="items">
        <div class="item" v-for="i in catalog?.items || []" :key="i.id">
          <div><b>{{ i.name }}</b><small>{{ i.itemType }} · {{ i.unit || '—' }}</small></div>
          <span>¥{{ i.skus?.[0]?.cashPriceCent ? (i.skus[0].cashPriceCent / 100).toFixed(2) : '—' }}</span>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.m2{padding:0 2px}.m2-head{display:flex;justify-content:space-between;align-items:end;border-bottom:1px solid #242428;padding-bottom:14px}.kicker{color:#b52a32;letter-spacing:.2em;font-size:10px;font-weight:700}.m2 h2{margin:4px 0 0;font-size:24px}.tabs{display:flex;gap:6px}.tabs button{background:#141416;color:#9c9489;border:1px solid #2b2b2f;border-radius:999px;padding:7px 14px;font-size:12px;cursor:pointer}.tabs .on{background:#b52a32;color:#fff;border-color:#b52a32}.ok{color:#7fc79a;font-size:12px}.err{color:#e0565f;font-size:12px}.bar,.create{display:flex;gap:8px;align-items:center;margin-top:12px}.bar input,.create input,.form input,.form select{background:#0b0b0c;border:1px solid #343438;color:#f4ede1;border-radius:6px;padding:8px 10px;font-size:12px;outline:none}.bar input{width:240px}.create input{width:180px}.bar button,.create button,.form button{background:#b52a32;color:#fff;border:0;border-radius:6px;padding:8px 12px;font-size:12px;cursor:pointer}.count{color:#6f6961;font-size:11px;margin-left:auto}.grid{display:grid;grid-template-columns:1.05fr .95fr;gap:14px;margin-top:12px}.table{background:#141416;border:1px solid #2b2b2f;border-radius:8px;overflow:auto}.th,.tr{display:grid;grid-template-columns:86px 1.3fr 76px 76px 52px;gap:8px;padding:9px 12px;font-size:11px;align-items:center}.th{color:#9c9489;border-bottom:1px solid #2b2b2f}.tr{border-bottom:1px solid #1f1f22;cursor:pointer}.tr:hover,.tr.sel{background:#1b1113}.tr small{display:block;color:#6f6961;font-size:9px}.mono{font-family:ui-monospace,monospace;color:#d5ad74}.detail{background:#141416;border:1px solid #2b2b2f;border-radius:8px;padding:14px;min-height:200px}.detail.empty{display:grid;place-items:center;color:#6f6961;font-size:12px}.who{display:flex;justify-content:space-between;border-bottom:1px solid #242428;padding-bottom:8px}.who span{color:#9c9489;font-size:11px}.wallet{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:10px}.wallet div{background:#0b0b0c;border:1px solid #2b2b2f;border-radius:6px;padding:8px}.wallet small{display:block;color:#9c9489;font-size:10px}.wallet b{display:block;margin-top:3px}.detail h3{font-size:12px;margin:12px 0 6px;color:#cfc7bb}.form{display:flex;gap:6px;flex-wrap:wrap}.form input{width:110px}.form select{padding:8px}.form input[placeholder="原因"]{width:130px}.batch{display:flex;gap:8px;align-items:center;font-size:11px;color:#cfc7bb;padding:5px 0;border-bottom:1px solid #1f1f22}.batch b{margin-left:auto;color:#d5ad74}.batch small{color:#6f6961;font-size:9px}.mini{background:#b52a32;border:0;color:#fff;border-radius:4px;padding:4px 7px;font-size:10px;cursor:pointer}.mini.ghost{background:transparent;color:#9c9489;border:1px solid #343438}.catalog{display:flex;gap:8px;flex-wrap:wrap;margin-top:14px}.cat{font-size:11px;color:#d5ad74;border:1px solid #5a4a30;background:#181410;padding:6px 10px;border-radius:999px}.items{display:grid;grid-template-columns:repeat(2,1fr);gap:8px;margin-top:12px}.item{display:flex;justify-content:space-between;padding:12px;background:#141416;border:1px solid #2b2b2f;border-radius:8px;font-size:12px}.item small{display:block;color:#9c9489;font-size:10px;margin-top:3px}.item>span{color:#d5ad74}
@media(max-width:1000px){.grid{grid-template-columns:1fr}.items{grid-template-columns:1fr}}
</style>
