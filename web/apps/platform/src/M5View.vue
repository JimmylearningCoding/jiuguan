<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import DateTimePicker from '@somtop/ui/src/DateTimePicker.vue'

const props = defineProps<{ mode: string }>()
const tab = ref(props.mode || 'dashboard')
watch(() => props.mode, (v) => { if (v) tab.value = v })

const dashboard = ref<any>({})
const tenants = ref<any[]>([])
const stores = ref<any[]>([])
const plans = ref<any[]>([])
const bills = ref<any[]>([])
const features = ref<any[]>([])
const templates = ref<any[]>([])
const audits = ref<any[]>([])
const onboardings = ref<any[]>([])
const message = ref('')
const error = ref('')

const onboarding = ref({
  tenantCode: 'm5demo', tenantName: 'M5 演示租户', planId: 1,
  storeName: 'M5 演示门店', storeAddress: '', ownerUsername: 'm5owner',
  ownerPassword: 'm5pass123', ownerName: 'M5 老板', ownerPhone: '', expireAt: null as string | null,
  featureKeys: ['RANK', 'GIFT'] as string[], templateIds: [1, 2]
})
const featureForm = ref({ tenantId: 0, storeId: 0, featureKey: 'RANK', enabled: true })
const validation = ref<any>(null)
const commitResult = ref<any>(null)

async function loadAll() {
  error.value = ''
  try {
    const [d, t, s, p, b, f, tp, a, o] = await Promise.all([
      http.get<ApiResult<any>>('/platform/v1/dashboard'),
      http.get<ApiResult<any[]>>('/platform/v1/tenants'),
      http.get<ApiResult<any[]>>('/platform/v1/stores'),
      http.get<ApiResult<any[]>>('/platform/v1/plans'),
      http.get<ApiResult<any[]>>('/platform/v1/bills'),
      http.get<ApiResult<any[]>>('/platform/v1/features'),
      http.get<ApiResult<any[]>>('/platform/v1/templates'),
      http.get<ApiResult<any>>('/platform/v1/audit?page=1&pageSize=50'),
      http.get<ApiResult<any[]>>('/platform/v1/onboarding')
    ])
    dashboard.value = d.data || {}
    tenants.value = t.data || []
    stores.value = s.data || []
    plans.value = p.data || []
    bills.value = b.data || []
    features.value = f.data || []
    templates.value = tp.data || []
    audits.value = a.data?.rows || []
    onboardings.value = o.data || []
    if (tenants.value[0]) featureForm.value.tenantId = tenants.value[0].id
    if (stores.value[0]) featureForm.value.storeId = stores.value[0].id
  } catch (e) { error.value = e instanceof Error ? e.message : '加载失败' }
}

async function toggleTenant(t: any) {
  const res = await http.patch<ApiResult<any>>(`/platform/v1/tenants/${t.id}/status`, { status: t.status === 1 ? 0 : 1 })
  if (res.code !== 0) { error.value = res.message; return }
  message.value = '租户状态已更新'; await loadAll()
}
async function toggleStore(s: any) {
  const res = await http.patch<ApiResult<any>>(`/platform/v1/stores/${s.id}/status`, { status: s.status === 1 ? 0 : 1 })
  if (res.code !== 0) { error.value = res.message; return }
  message.value = '门店状态已更新'; await loadAll()
}
async function validateOnboarding() {
  error.value = ''; validation.value = null; commitResult.value = null
  const body = { ...onboarding.value, expireAt: onboarding.value.expireAt || null }
  const res = await http.post<ApiResult<any>>('/platform/v1/onboarding/validate', body)
  if (res.code !== 0) { error.value = res.message; return }
  validation.value = res.data
  if (!res.data.valid) error.value = (res.data.errors || []).join('；')
}
async function commitOnboarding() {
  error.value = ''; commitResult.value = null
  const body = { ...onboarding.value, expireAt: onboarding.value.expireAt || null }
  const res = await http.post<ApiResult<any>>('/platform/v1/onboarding/commit', body,
    { headers: { 'Idempotency-Key': `ui-onboard:${Date.now()}` } })
  if (res.code !== 0) { error.value = res.message; return }
  commitResult.value = res.data; message.value = '门店已开通'; await loadAll()
}
async function grantFeature() {
  const res = await http.post<ApiResult<any>>('/platform/v1/features', featureForm.value)
  if (res.code !== 0) { error.value = res.message; return }
  message.value = '功能授权已更新'; await loadAll()
}
async function editTenantBranding(t: any) {
  const value = window.prompt('品牌展示文案（登录页/前端标题）', t.brandName || t.name)
  if (value === null) return
  const brandName = value.trim()
  if (!brandName) { error.value = '品牌文案不能为空'; return }
  error.value = ''
  const res = await http.patch<ApiResult<any>>(`/platform/v1/tenants/${t.id}/branding`, { brandName })
  if (res.code !== 0) { error.value = res.message; return }
  message.value = '品牌文案已更新'; await loadAll()
}
async function payBill(b: any) {
  const res = await http.post<ApiResult<any>>(`/platform/v1/bills/${b.id}/pay`, { method: 'TRANSFER' })
  if (res.code !== 0) { error.value = res.message; return }
  message.value = '账单已登记收款'; await loadAll()
}
function featureChecked(key: string) {
  return onboarding.value.featureKeys.includes(key)
}
function toggleFeature(key: string) {
  const list = onboarding.value.featureKeys
  const i = list.indexOf(key)
  if (i >= 0) list.splice(i, 1); else list.push(key)
}
onMounted(loadAll)
</script>

<template>
  <div class="m5">
    <div class="tabs">
      <button v-for="x in [['dashboard','运营看板'],['tenants','租户'],['stores','门店'],['onboarding','开店向导'],['plans','套餐/账单'],['features','功能授权'],['templates','模板'],['audit','平台审计']]" :key="x[0]" :class="{on: tab===x[0]}" @click="tab=x[0]">{{ x[1] }}</button>
    </div>
    <p v-if="message" class="ok">{{ message }}</p><p v-if="error" class="err">{{ error }}</p>

    <template v-if="tab==='dashboard'">
      <div class="cards"><div class="card"><span>租户数</span><b>{{ dashboard.tenantCount || 0 }}</b></div><div class="card"><span>门店数</span><b>{{ dashboard.storeCount || 0 }}</b></div><div class="card"><span>营业门店</span><b>{{ dashboard.activeStoreCount || 0 }}</b></div><div class="card"><span>30 天内到期</span><b>{{ dashboard.expiringCount || 0 }}</b></div></div>
      <div class="modules">
        <button class="module" @click="tab='tenants'"><span>01</span><b>租户管理</b><p>创建/停用租户、套餐、到期日、联系人。</p></button>
        <button class="module" @click="tab='stores'"><span>02</span><b>门店管理</b><p>全平台门店、营业状态、开店进度。</p></button>
        <button class="module" @click="tab='onboarding'"><span>03</span><b>开店向导</b><p>租户→老板账号→门店→模板→授权→确认。</p></button>
        <button class="module" @click="tab='plans'"><span>04</span><b>套餐与计费</b><p>套餐、订阅、平台账单、线下收款登记。</p></button>
        <button class="module" @click="tab='features'"><span>05</span><b>功能授权</b><p>段位/赠金/团购占位/在线支付。</p></button>
        <button class="module" @click="tab='templates'"><span>06</span><b>模板中心</b><p>商品/套餐/比赛/段位/角色/场地模板。</p></button>
        <button class="module" @click="tab='audit'"><span>07</span><b>平台审计</b><p>租户/门店/授权/计费/模板操作日志。</p></button>
        <button class="module" @click="tab='dashboard'"><span>08</span><b>运营看板</b><p>租户数、门店数、活跃门店、到期提醒。</p></button>
      </div>
      <div class="panel"><h3>最近开店</h3><div class="row" v-for="o in onboardings.slice(0,5)" :key="o.id"><span>{{ o.tenantId }} · {{ o.storeId }}</span><span>{{ o.status }}</span></div></div>
    </template>

    <template v-if="tab==='tenants'">
      <div class="panel"><h3>租户</h3><div class="tr th"><span>ID</span><span>租户码</span><span>名称</span><span>套餐</span><span>门店</span><span>状态</span><span>操作</span></div>
        <div class="tr" v-for="t in tenants" :key="t.id"><span>{{ t.id }}</span><span class="mono">{{ t.code }}</span><span>{{ t.name }}<small v-if="t.brandName && t.brandName!==t.name" style="display:block;color:#999">品牌：{{ t.brandName }}</small></span><span>{{ t.planName || '—' }}</span><span>{{ t.storeCount }}</span><span>{{ t.status===1?'正常':'停用' }}</span><span style="display:flex;gap:4px"><button class="mini" @click="editTenantBranding(t)" title="修改品牌展示文案">品牌</button><button class="mini" @click="toggleTenant(t)">{{ t.status===1?'停用':'启用' }}</button></span></div>
      </div>
    </template>

    <template v-if="tab==='stores'">
      <div class="panel"><h3>门店</h3><div class="tr th"><span>ID</span><span>租户</span><span>门店</span><span>状态</span><span>开店</span><span>操作</span></div>
        <div class="tr" v-for="s in stores" :key="s.id"><span>{{ s.id }}</span><span>{{ s.tenantName }}</span><span>{{ s.name }}</span><span>{{ s.status===1?'营业':s.status===2?'筹备':'停业' }}</span><span>{{ s.onboardingStatus }}</span><button class="mini" @click="toggleStore(s)">{{ s.status===1?'停业':'营业' }}</button></div>
      </div>
    </template>

    <template v-if="tab==='onboarding'">
      <div class="panel"><h3>开店向导</h3><div class="form">
        <input v-model="onboarding.tenantCode" placeholder="租户码（小写）" /><input v-model="onboarding.tenantName" placeholder="租户名称" />
        <select v-model.number="onboarding.planId"><option v-for="p in plans" :key="p.id" :value="p.id">{{ p.name }} · {{ (p.priceCent/100).toFixed(0) }} 元</option></select>
        <input v-model="onboarding.storeName" placeholder="门店名称" /><input v-model="onboarding.storeAddress" placeholder="门店地址" />
        <input v-model="onboarding.ownerUsername" placeholder="老板账号" /><input v-model="onboarding.ownerPassword" type="password" placeholder="老板密码（≥8位）" />
        <input v-model="onboarding.ownerName" placeholder="老板姓名" /><input v-model="onboarding.ownerPhone" placeholder="老板手机号" />
        <label class="date-field">租户到期日（可选）<DateTimePicker v-model="onboarding.expireAt" mode="date" placeholder="不填按默认周期" /></label>
      </div><div class="checks"><label v-for="k in ['RANK','GIFT','GROUP_BUY','ONLINE_PAY']" :key="k"><input type="checkbox" :checked="featureChecked(k)" @change="toggleFeature(k)" />{{ k }}</label></div>
      <div class="actions"><button @click="validateOnboarding">校验</button><button class="primary" @click="commitOnboarding">提交开店</button></div>
      <p v-if="validation" :class="validation.valid?'ok':'err'">{{ validation.valid?'校验通过':'校验失败：'+(validation.errors||[]).join('；') }}</p>
      <pre v-if="commitResult">{{ JSON.stringify(commitResult,null,2) }}</pre></div>
    </template>

    <template v-if="tab==='plans'">
      <div class="panel"><h3>套餐</h3><div class="tr th"><span>ID</span><span>套餐</span><span>门店上限</span><span>员工上限</span><span>价格</span><span>状态</span></div>
        <div class="tr" v-for="p in plans" :key="p.id"><span>{{ p.id }}</span><span>{{ p.name }}</span><span>{{ p.storeLimit }}</span><span>{{ p.staffLimit }}</span><span>¥{{ (p.priceCent/100).toFixed(2) }}</span><span>{{ p.status===1?'启用':'停用' }}</span></div>
      </div>
      <div class="panel"><h3>账单</h3><div class="tr th"><span>ID</span><span>租户</span><span>账期</span><span>金额</span><span>状态</span><span>操作</span></div>
        <div class="tr" v-for="b in bills" :key="b.id"><span>{{ b.id }}</span><span>{{ b.tenantName }}</span><span>{{ b.period }}</span><span>¥{{ (b.amountCent/100).toFixed(2) }}</span><span>{{ b.status===0?'待收':b.status===1?'已收':'作废' }}</span><button v-if="b.status===0" class="mini" @click="payBill(b)">登记收款</button></div>
      </div>
    </template>

    <template v-if="tab==='features'">
      <div class="panel"><h3>功能授权</h3><div class="form"><input v-model.number="featureForm.tenantId" type="number" placeholder="tenantId" /><input v-model.number="featureForm.storeId" type="number" placeholder="storeId" /><select v-model="featureForm.featureKey"><option>RANK</option><option>GIFT</option><option>GROUP_BUY</option><option>ONLINE_PAY</option></select><label><input v-model="featureForm.enabled" type="checkbox" /> 开通</label><button class="primary" @click="grantFeature">保存</button></div>
        <div class="tr th"><span>租户</span><span>门店</span><span>功能</span><span>状态</span></div><div class="tr" v-for="f in features" :key="f.id"><span>{{ f.tenantName }}</span><span>{{ f.storeName }}</span><span>{{ f.featureKey }}</span><span>{{ f.enabled===1?'开通':'关闭' }}</span></div></div>
    </template>

    <template v-if="tab==='templates'">
      <div class="panel"><h3>模板中心</h3><div class="tr th"><span>ID</span><span>类型</span><span>名称</span><span>版本</span><span>状态</span></div><div class="tr" v-for="t in templates" :key="t.id"><span>{{ t.id }}</span><span>{{ t.type }}</span><span>{{ t.name }}</span><span>{{ t.version }}</span><span>{{ t.status===1?'启用':'停用' }}</span></div></div>
    </template>

    <template v-if="tab==='audit'">
      <div class="panel"><h3>平台审计</h3><div class="tr th"><span>ID</span><span>操作人</span><span>动作</span><span>对象</span><span>时间</span></div><div class="tr" v-for="a in audits" :key="a.id"><span>{{ a.id }}</span><span>{{ a.operatorId }}</span><span>{{ a.action }}</span><span>{{ a.targetType }} · {{ a.targetId }}</span><span>{{ a.createdAt }}</span></div></div>
    </template>
  </div>
</template>

<style scoped>
.m5{padding:0 2px}.modules{display:grid;grid-template-columns:repeat(4,1fr);gap:8px;margin-top:10px}.module{text-align:left;background:#0d0d0d;border:1px solid var(--st-border);border-radius:8px;padding:12px;color:var(--st-text)}.module:hover{border-color:var(--st-accent)}.module span{font-family:var(--st-mono);font-size:9px;color:var(--st-accent)}.module b{display:block;font-size:12px;margin:4px 0 2px}.module p{font-size:9px;line-height:1.5;color:var(--st-muted);margin:0}.tabs{display:flex;flex-wrap:wrap;gap:6px;margin-bottom:14px}.tabs button{background:#141416;color:#9c9489;border:1px solid #2b2b2f;border-radius:999px;padding:7px 13px;font-size:12px;cursor:pointer}.tabs .on{background:var(--st-accent);color:#fff;border-color:var(--st-accent)}.ok{color:#7fc79a;font-size:12px}.err{color:#e0565f;font-size:12px}.cards{display:grid;grid-template-columns:repeat(4,1fr);gap:10px}.card{background:#141416;border:1px solid #2b2b2f;border-radius:8px;padding:14px}.card span{display:block;color:#9c9489;font-size:11px}.card b{display:block;font-size:24px;margin-top:6px}.panel{background:#141416;border:1px solid #2b2b2f;border-radius:8px;padding:14px;margin-top:12px}.panel h3{font-size:14px;margin:0 0 10px}.tr{display:grid;grid-template-columns:60px 1.1fr 1.1fr 1fr .8fr .8fr .8fr;gap:8px;align-items:center;padding:8px 4px;border-bottom:1px solid #222;font-size:11px;color:#cfc7bb}.tr.th{color:#9c9489;border-bottom-color:#333}.mono{font-family:ui-monospace,monospace;color:#d5ad74}.mini{background:#b52a32;color:#fff;border:0;border-radius:4px;padding:4px 7px;font-size:10px;cursor:pointer}.form{display:flex;flex-wrap:wrap;gap:7px}.date-field{display:flex;flex-direction:column;gap:3px;font-size:10px;color:#9a9288}.date-field input{width:100%}.form input,.form select{background:#0b0b0c;border:1px solid #343438;color:#f4ede1;border-radius:5px;padding:7px 9px;font-size:11px}.checks{display:flex;gap:12px;margin-top:10px;font-size:11px;color:#cfc7bb}.actions{display:flex;gap:8px;margin-top:10px}.actions button,.primary{background:var(--st-accent);color:#fff;border:0;border-radius:5px;padding:8px 12px;font-size:12px;font-weight:700;cursor:pointer}.actions button:not(.primary){background:#141416;color:#cfc7bb;border:1px solid #343438}pre{background:#0b0b0c;border:1px solid #242428;border-radius:6px;padding:10px;color:#cfc7bb;font-size:11px;overflow:auto}.row{display:flex;justify-content:space-between;font-size:11px;color:#cfc7bb;padding:6px 0;border-bottom:1px solid #222}@media(max-width:1000px){.cards{grid-template-columns:repeat(2,1fr)}.tr{grid-template-columns:50px 1fr 1fr 1fr}.tr>*:nth-child(n+5){display:none}}
</style>
