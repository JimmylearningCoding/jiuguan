<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
const props = defineProps<{ mode: string; sid?: string }>()
const emit = defineEmits<{ 'open-assets': [sid: string] }>()
const players = ref<any[]>([]); const total = ref(0); const keyword = ref(''); const pendingCustomers = ref<any[]>([])
const assets = ref<any>(null); const logs = ref<any[]>([]); const logType = ref<'wallet'|'item'>('wallet')
const msg = ref(''); const err = ref(''); const loading = ref(false)
const modal = ref(false); const form = ref({ name: '', phone: '' })
const searchSid = ref(''); const tab = ref('overview')
const wallet = ref({ direction:'CREDIT', amount:0, principal:0, bonus:0, reason:'后台调整' })
const item = ref({ itemId:1001, direction:'CREDIT', quantity:1, reason:'后台调整' })
const tabs = ['资产概览','完整余额流水','酒卡批次','酒卡流水','酒水券','酒水券流水','历史本金记录','礼包调整','礼包变动流水']
const isAssets = computed(() => props.mode === 'assets')
const drinkCards = computed(() => (assets.value?.itemBatches || []).filter((b:any)=>b.itemType==='DRINK_CARD').reduce((s:number,b:any)=>s+(b.remaining||0),0)/1000)
const tickets = computed(() => (assets.value?.itemBatches || []).filter((b:any)=>b.itemType==='TICKET').reduce((s:number,b:any)=>s+(b.remaining||0),0))
const debt = computed(() => (assets.value?.debts || []).filter((d:any)=>d.status===0).reduce((s:number,d:any)=>s+d.amountCent-d.paidCent,0))
const playerName = computed(() => assets.value?.player?.name || '—')
const playerSid = computed(() => assets.value?.player?.sid || '')

async function loadList() {
  err.value=''; loading.value=true
  try {
    const q=encodeURIComponent(keyword.value)
    const [r,p]=await Promise.all([
      http.get<ApiResult<any>>(`/v1/players?page=1&pageSize=50&keyword=${q}`),
      http.get<ApiResult<any>>(`/v1/players/pending-customers?keyword=${q}`)
    ])
    if(r.code!==0) throw new Error(r.message)
    if(p.code!==0) throw new Error(p.message)
    players.value=r.data.rows; total.value=r.data.total; pendingCustomers.value=p.data || []
  } catch(e){ err.value=e instanceof Error?e.message:'加载失败' } finally { loading.value=false }
}
function openPending(c:any) {
  form.value={name:c.nickname || '', phone:c.phone || ''}
  modal.value=true
}
async function loadAssets(sid: string) {
  if (!sid) return
  err.value=''; loading.value=true; searchSid.value=sid
  try { const r=await http.get<ApiResult<any>>(`/v1/players/${sid}/assets`); if(r.code!==0) throw new Error(r.message); assets.value=r.data; await loadLogs('wallet') } catch(e){ err.value=e instanceof Error?e.message:'加载失败'; assets.value=null } finally { loading.value=false }
}
async function loadLogs(type: 'wallet'|'item') {
  logType.value=type
  if (!assets.value?.player?.sid) return
  try { const r=await http.get<ApiResult<any>>(`/v1/players/${assets.value.player.sid}/assets/logs?type=${type}&page=1&pageSize=50`); if(r.code===0) logs.value=r.data.rows || [] } catch { logs.value=[] }
}
async function create() {
  try { const r=await http.post<ApiResult<any>>('/v1/players',form.value); if(r.code!==0) throw new Error(r.message); modal.value=false; form.value={name:'',phone:''}; msg.value='玩家已创建'; await loadList() } catch(e){ err.value=e instanceof Error?e.message:'创建失败' }
}
async function openCard() {
  try {
    if (!form.value.phone.trim()) throw new Error('请输入顾客登录手机号')
    const r=await http.post<ApiResult<any>>('/v1/players/open-card',{phone:form.value.phone.trim(),name:form.value.name.trim()})
    if(r.code!==0) throw new Error(r.message)
    modal.value=false; form.value={name:'',phone:''}; msg.value=`开卡成功：${r.data.sid}，已绑定顾客`; await loadList()
  } catch(e){ err.value=e instanceof Error?e.message:'开卡失败' }
}
async function editPlayer(p:any) {
  const name=window.prompt('玩家名称',p.name); if(name===null) return
  const phone=window.prompt('手机号',p.phone||'')||''
  try { const r=await http.patch<ApiResult<any>>(`/v1/players/${p.sid}`,{name,phone}); if(r.code!==0) throw new Error(r.message); msg.value='玩家已更新'; await loadList() } catch(e){ err.value=e instanceof Error?e.message:'更新失败' }
}
function idem(p:string){return `${p}:${Date.now()}:${Math.random().toString(36).slice(2,8)}`}
async function adjustWallet() {
  try {
    const amount=Math.round(Number(wallet.value.amount)*100); if(!assets.value||amount<=0) throw new Error('请输入金额')
    const body:any={direction:wallet.value.direction,amountCent:amount,reason:wallet.value.reason}
    if(wallet.value.direction==='CREDIT'){ body.principalCent=Math.round(Number(wallet.value.principal)*100); body.bonusCent=Math.round(Number(wallet.value.bonus)*100); if(body.principalCent+body.bonusCent===0) body.principalCent=amount; if(body.principalCent+body.bonusCent!==amount) throw new Error('本金 + 赠金必须等于金额') }
    const r=await http.post<ApiResult<any>>(`/v1/players/${assets.value.player.sid}/wallet-adjustments`,body,{headers:{'Idempotency-Key':idem('admin-wallet')}}); if(r.code!==0) throw new Error(r.message); assets.value=r.data; msg.value='余额已调整'; await loadLogs('wallet')
  } catch(e){ err.value=e instanceof Error?e.message:'调整失败' }
}
async function adjustItem() {
  try { if(!assets.value) throw new Error('请加载玩家'); const r=await http.post<ApiResult<any>>(`/v1/players/${assets.value.player.sid}/item-adjustments`,{...item.value,itemId:Number(item.value.itemId),quantity:Number(item.value.quantity)},{headers:{'Idempotency-Key':idem('admin-item')}}); if(r.code!==0) throw new Error(r.message); assets.value=r.data; msg.value='券卡已调整'; await loadLogs('item') } catch(e){ err.value=e instanceof Error?e.message:'调整失败' }
}
async function clearDebt(d:any) {
  const raw=window.prompt('清欠金额（元）',String((d.amountCent-d.paidCent)/100)); if(!raw) return
  try { const r=await http.post<ApiResult<any>>(`/v1/players/${assets.value.player.sid}/debts/${d.id}/clear`,{amountCent:Math.round(Number(raw)*100),remark:'后台清欠'}); if(r.code!==0) throw new Error(r.message); await loadAssets(assets.value.player.sid); msg.value='已清欠' } catch(e){ err.value=e instanceof Error?e.message:'清欠失败' }
}
function money(c:number|undefined){return '¥'+((c||0)/100).toFixed(2)}
function initial(s:string){return (s||'?').slice(0,1)}
function time(s:string){return (s||'').replace('T',' ').slice(0,19)}
watch(()=>props.sid,(v)=>{ if(isAssets.value && v) loadAssets(v) })
watch(()=>props.mode,(m)=>{ if(m==='assets' && props.sid) loadAssets(props.sid); if(m==='players') loadList() })
onMounted(()=>{ if(isAssets.value && props.sid) loadAssets(props.sid); else loadList() })
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>

    <!-- 玩家列表：只列表，不内嵌资产 -->
    <div v-if="!isAssets" class="st-panel">
      <div class="st-filterbar">
        <input v-model="keyword" class="st-input" placeholder="玩家 ID / 名称 / 手机号" style="width:220px" @keyup.enter="loadList" />
        <button class="st-btn primary" @click="loadList">查询</button><button class="st-btn ghost" @click="keyword='';loadList()">重置</button>
        <span class="st-spacer"></span><span class="st-tiny">Total {{ total }}</span><button class="st-btn primary" @click="modal=true">+ 新增玩家</button>
      </div>
      <div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>名称</th><th>头像</th><th>手机号</th><th>本金</th><th>赠金</th><th>状态</th><th>操作</th></tr></thead><tbody>
        <tr v-for="p in players" :key="p.sid"><td class="st-mono">{{ p.sid }}</td><td><b>{{ p.name }}</b></td><td><span class="avatar"><img :src="p.avatarUrl || '/default-avatar.svg'" alt="" /></span></td><td>{{ p.phone || '—' }}</td><td>{{ money(p.principalCent) }}</td><td>{{ money(p.bonusCent) }}</td><td><span class="st-tag" :class="p.status===1?'green':'gray'">{{ p.status===1?'正常':'停用' }}</span></td><td><button class="st-btn link" @click="editPlayer(p)">编辑</button> <button class="st-btn link" @click="emit('open-assets', p.sid)">玩家资产</button></td></tr>
      </tbody></table><div v-if="!players.length" class="st-empty" style="margin:12px">暂无玩家</div></div>
      <div class="st-pagination"><span>Total {{ total }}</span><span>20/page</span><span class="pager">‹</span><span class="pager on">1</span><span class="pager">›</span></div>
      <div v-if="pendingCustomers.length" class="pending-panel">
        <div class="pending-head"><div><b>未开卡顾客</b><span>已注册但当前门店还没有玩家资产，开卡后会出现在上方玩家列表</span></div><span class="st-tiny">共 {{ pendingCustomers.length }} 人</span></div>
        <div class="st-table-wrap"><table class="st-table"><thead><tr><th>顾客</th><th>手机号</th><th>注册时间</th><th>操作</th></tr></thead><tbody>
          <tr v-for="c in pendingCustomers" :key="c.id"><td><span class="pending-name"><span class="avatar"><img :src="c.avatarUrl || '/default-avatar.svg'" alt="" /></span><b>{{ c.nickname || '顾客' }}</b></span></td><td>{{ c.phone }}</td><td>{{ String(c.createdAt || '').slice(0, 16).replace('T', ' ') }}</td><td><button class="st-btn primary sm" @click="openPending(c)">开卡 / 绑定</button></td></tr>
        </tbody></table></div>
      </div>
    </div>

    <!-- 玩家资产：独立页面 -->
    <template v-else>
      <div class="st-panel">
        <div class="st-filterbar">
          <input v-model="searchSid" class="st-input" placeholder="输入玩家 SID 后加载资产" style="width:240px" @keyup.enter="loadAssets(searchSid)" />
          <button class="st-btn primary" @click="loadAssets(searchSid)">加载</button>
          <button class="st-btn ghost" @click="assets && loadAssets(assets.player.sid)">刷新</button>
          <span class="st-spacer"></span><span v-if="assets" class="st-tiny">{{ playerName }} · SID {{ playerSid }}</span>
        </div>
        <div v-if="!assets" class="st-empty" style="padding:60px 20px"><b>按玩家加载完整资产</b><br/>输入 SID（如 1005204）后点击「加载」，查看余额、酒卡、券、礼包、欠费与流水。</div>
        <template v-else>
          <div class="asset-metrics">
            <div class="st-metric"><div class="k">可用店内余额</div><div class="v">{{ money(assets.wallet.principalCent) }}</div><div class="s">本金 {{ money(assets.wallet.principalCent) }} · 赠金 {{ money(assets.wallet.bonusCent) }}</div></div>
            <div class="st-metric"><div class="k">酒卡</div><div class="v">{{ drinkCards }} <small>张</small></div><div class="s">{{ assets.itemBatches?.filter((b:any)=>b.itemType==='DRINK_CARD').length || 0 }} 个批次</div></div>
            <div class="st-metric"><div class="k">券</div><div class="v">{{ tickets }} <small>张</small></div><div class="s">TICKET 批次</div></div>
            <div class="st-metric"><div class="k">欠费</div><div class="v">{{ debt ? money(debt) : '无欠费' }}</div><div class="s">{{ (assets.debts||[]).length }} 笔记录</div></div>
            <div class="st-metric"><div class="k">本月特殊分</div><div class="v">0</div><div class="s">特殊分</div></div>
          </div>
          <div class="st-tabs asset-tabs"><button v-for="t in tabs" :key="t" :class="{on:(t==='资产概览'&&tab==='overview')||(t==='完整余额流水'&&tab==='wallet')||(t==='酒卡批次'&&tab==='batches')||(t==='酒卡流水'&&tab==='item')||(t==='酒水券'&&tab==='tickets')||(t==='酒水券流水'&&tab==='item')||(t==='历史本金记录'&&tab==='wallet')||(t==='礼包调整'&&tab==='gifts')||(t==='礼包变动流水'&&tab==='item')}" @click="tab=t==='资产概览'?'overview':t==='完整余额流水'||t==='历史本金记录'?'wallet':t==='酒卡批次'?'batches':t==='酒卡流水'||t==='酒水券流水'||t==='礼包变动流水'?'item':t==='酒水券'?'tickets':t==='礼包调整'?'gifts':'overview'">{{ t }}</button></div>

          <div v-if="tab==='overview'" class="asset-overview">
            <div class="st-grid-2"><div class="st-panel inner"><div class="st-panel-head"><h2>店内余额调整</h2><button class="st-btn primary sm" @click="adjustWallet">充值 / 扣减</button></div><div class="st-tiny">当前 {{ money(assets.wallet.principalCent) }}</div><div class="st-filterbar" style="margin-top:8px"><select v-model="wallet.direction" class="st-select"><option>CREDIT</option><option>DEBIT</option></select><input v-model.number="wallet.amount" class="st-input" type="number" placeholder="金额（元）"/><input v-model.number="wallet.principal" class="st-input" type="number" placeholder="本金"/><input v-model.number="wallet.bonus" class="st-input" type="number" placeholder="赠金"/></div></div>
              <div class="st-panel inner"><div class="st-panel-head"><h2>酒卡调整</h2><button class="st-btn primary sm" @click="adjustItem">调整酒卡</button></div><div class="st-tiny">当前 {{ drinkCards }} 张</div><div class="st-filterbar" style="margin-top:8px"><input v-model.number="item.itemId" class="st-input" type="number" style="width:90px"/><select v-model="item.direction" class="st-select"><option>CREDIT</option><option>DEBIT</option></select><input v-model.number="item.quantity" class="st-input" type="number" style="width:90px"/></div></div></div>
            <div class="st-panel inner" style="margin-top:10px"><div class="st-panel-head"><h2>当前欠费</h2><span class="st-tag" :class="debt?'red':'green'">{{ debt?'待补':'无欠费' }}</span></div><div v-for="d in assets.debts||[]" :key="d.id" class="st-h5-row"><span>{{ d.bizType }} · {{ d.remark || '欠费' }} <small class="st-tiny">#{{ d.id }}</small></span><b>{{ money(d.amountCent-d.paidCent) }}</b><button v-if="d.status===0" class="st-btn link" @click="clearDebt(d)">清欠</button></div><div v-if="!assets.debts?.length" class="st-empty">无欠费</div></div>
          </div>

          <div v-if="tab==='wallet'"><div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>类型</th><th>金额</th><th>变动后本金</th><th>变动后赠金</th><th>时间</th></tr></thead><tbody><tr v-for="l in logs" :key="l.id"><td>{{ l.id }}</td><td>{{ l.bizType }}</td><td>{{ money(l.amountCent) }}</td><td>{{ money(l.principalAfter) }}</td><td>{{ money(l.bonusAfter) }}</td><td>{{ time(l.createdAt) }}</td></tr></tbody></table><div v-if="!logs.length" class="st-empty">暂无余额流水</div></div></div>

          <div v-if="tab==='batches'"><div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>类型</th><th>道具</th><th>剩余</th><th>批次</th><th>到期</th></tr></thead><tbody><tr v-for="b in assets.itemBatches" :key="b.id"><td>{{ b.id }}</td><td>{{ b.itemType }}</td><td>{{ b.itemName }}</td><td>{{ b.itemType==='DRINK_CARD' ? (b.remaining/1000)+' 张' : b.remaining+' '+b.unit }}</td><td>{{ b.batchNo }}</td><td>{{ time(b.expireAt) }}</td></tr></tbody></table><div v-if="!assets.itemBatches?.length" class="st-empty">无券卡批次</div></div></div>

          <div v-if="tab==='item'"><div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>道具</th><th>变动</th><th>业务</th><th>时间</th></tr></thead><tbody><tr v-for="l in logs" :key="l.id"><td>{{ l.id }}</td><td>{{ l.itemId }}</td><td>{{ l.changeQty }}</td><td>{{ l.bizType }}</td><td>{{ time(l.createdAt) }}</td></tr></tbody></table><div v-if="!logs.length" class="st-empty">暂无券卡流水</div></div></div>

          <div v-if="tab==='tickets'"><div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>道具</th><th>数量</th><th>到期</th></tr></thead><tbody><tr v-for="b in (assets.itemBatches||[]).filter((x:any)=>x.itemType==='TICKET')" :key="b.id"><td>{{ b.id }}</td><td>{{ b.itemName }}</td><td>{{ b.remaining }}</td><td>{{ time(b.expireAt) }}</td></tr></tbody></table><div v-if="!tickets" class="st-empty">无券</div></div></div>

          <div v-if="tab==='gifts'"><div class="st-panel inner"><h2>礼包调整</h2><p class="st-tiny">礼包发放/核销请到「礼包管理」；这里展示该玩家的礼包凭证。</p><button class="st-btn primary sm" @click="loadLogs('item')">刷新变动流水</button></div><div class="st-empty">礼包数据请从礼包管理查询</div></div>
        </template>
      </div>
    </template>

    <div v-if="modal" class="st-modal-bg" @click.self="modal=false"><div class="st-modal"><div class="st-panel-head"><h2>新增玩家 / 开卡绑定顾客</h2><button class="st-btn ghost sm" @click="modal=false">关闭</button></div><div class="st-filterbar"><input v-model="form.name" class="st-input" placeholder="玩家名称"/><input v-model="form.phone" class="st-input" placeholder="顾客登录手机号"/></div><p class="st-tiny" style="margin-bottom:10px">「开卡/绑定顾客」会查找已用该手机号登录的顾客，创建或绑定玩家资产；普通新增玩家不绑定顾客。</p><div class="st-inline"><button class="st-btn ghost" @click="create">仅新增玩家</button><button class="st-btn primary" @click="openCard">开卡 / 绑定顾客</button></div></div></div>
  </div>
</template>

<style scoped>
.avatar{width:28px;height:28px;border-radius:50%;background:linear-gradient(135deg,#b52a32,#3a1518);display:grid;place-items:center;font-size:11px;color:#fff;overflow:hidden}.avatar img{width:100%;height:100%;object-fit:cover;border-radius:50%}.pending-panel{margin-top:16px;padding:14px;border:1px solid #5a4a30;background:#12100d;border-radius:10px}.pending-head{display:flex;justify-content:space-between;align-items:flex-start;gap:12px;margin-bottom:10px}.pending-head b{display:block;font-size:13px;color:#e8c47a}.pending-head span{display:block;font-size:10px;color:#9a9288;margin-top:4px}.pending-name{display:inline-flex;align-items:center;gap:8px}.pending-name .avatar{width:24px;height:24px}.pending-name b{font-weight:600}.pager{min-width:24px;height:24px;display:grid;place-items:center;border:1px solid var(--st-border);border-radius:4px}.pager.on{background:var(--st-accent);border-color:var(--st-accent);color:#fff}.asset-metrics{display:grid;grid-template-columns:repeat(5,1fr);gap:8px;margin:10px 0}.asset-tabs{overflow:auto;white-space:nowrap}.asset-tabs button{white-space:nowrap}.inner{padding:12px;background:#0b0b0b}.st-modal-bg{position:fixed;inset:0;background:#000000c9;backdrop-filter:blur(6px);z-index:50;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(480px,100%);background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:16px}@media(max-width:1100px){.asset-metrics{grid-template-columns:repeat(2,1fr)}}
</style>
