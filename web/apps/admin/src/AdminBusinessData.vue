<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import DateTimePicker from '@somtop/ui/src/DateTimePicker.vue'
import { cacheKey, getPageCache, setPageCache } from './pageCache'

const start = ref(''); const end = ref(''); const playerSid = ref(''); const nickname = ref('')
const data = ref<any>({ summary:{}, currentAssets:{holdings:[]}, playerFilter:{mode:'ALL'}, trend:[], rankings:[], fundDetails:[], details:[], assetConsumption:[], rules:[] })
const tab = ref<'overview'|'trend'|'rank'|'details'|'stock'|'split'>('overview')
const loading = ref(false); const err = ref('')
const BUSINESS_CACHE='business-data'
type BusinessCache={start:string;end:string;playerSid:string;nickname:string;data:any}
function readBusinessCache(){ const c=getPageCache<BusinessCache>(cacheKey(BUSINESS_CACHE)); if(!c) return false; start.value=c.start||''; end.value=c.end||''; playerSid.value=c.playerSid||''; nickname.value=c.nickname||''; data.value=c.data; return true }
function writeBusinessCache(){ setPageCache(cacheKey(BUSINESS_CACHE),{start:start.value,end:end.value,playerSid:playerSid.value,nickname:nickname.value,data:data.value} as BusinessCache) }
const money=(c:any)=>'¥'+((Number(c)||0)/100).toFixed(2)
const num=(n:any)=>Number(n||0).toLocaleString('zh-CN')
const today=()=>{ const d=new Date(); const p=(x:number)=>String(x).padStart(2,'0'); return `${d.getFullYear()}-${p(d.getMonth()+1)}-${p(d.getDate())}` }
const monthStart=()=>{ const d=new Date(); const p=(x:number)=>String(x).padStart(2,'0'); return `${d.getFullYear()}-${p(d.getMonth()+1)}-01` }
const summary=computed(()=>data.value.summary||{}); const assets=computed(()=>data.value.currentAssets||{})
const drinkCards=(u:any)=>((Number(u)||0)/1000).toFixed(1)+' 张'
const assetTypeLabel=(t:any)=>({GAME_CARD:'游戏卡',DRINK_CARD:'酒卡',TICKET:'旧券'} as Record<string,string>)[t]||t||'—'
const assetQty=(type:any,qty:any)=>{ const n=Number(qty)||0; return type==='DRINK_CARD' ? `${(n/1000).toFixed(1)} 张` : type==='GAME_CARD' ? `${num(n)} 张` : num(n) }
const filterScopeActive=computed(()=>data.value.playerFilter?.mode==='PLAYER')
const filterScopeText=computed(()=>{ const f=data.value.playerFilter; if(!f || f.mode!=='PLAYER') return '全部玩家'; const parts:string[]=[]; if(f.sid) parts.push(`SID ${f.sid}`); if(f.nickname) parts.push(f.nickname); return parts.join(' · ') || '指定玩家' })
const time=(s:any)=>s?String(s).replace('T',' ').slice(0,16):'—'
const fundBizLabel=(t:any)=>({RECHARGE:'充值',PAYMENT:'收款',REFUND:'退款'} as Record<string,string>)[t]||t||'—'
const methodLabel=(m:any)=>({CASH:'现金',POS_CARD:'POS 刷卡',POS_QR:'POS 扫码',TRANSFER:'转账',LAKALA:'拉卡拉',MOCK:'模拟支付',BALANCE:'余额',TICKET:'旧券',DEBT:'欠费',COMP:'免单'} as Record<string,string>)[m]||m||'—'
const fundStatus=(s:any)=>({0:'待确认',1:'已确认',2:'已作废',3:'已退款'} as Record<string,string>)[String(Number(s))]||'—'
const assetLogQty=(type:any,qty:any)=>{ const n=Number(qty)||0; const sign=n>0?'+':''; return type==='DRINK_CARD' ? `${sign}${(n/1000).toFixed(1)} 张` : type==='GAME_CARD' ? `${sign}${num(n)} 张` : `${sign}${num(n)}` }
const maxTrend=computed(()=>Math.max(1,...(data.value.trend||[]).map((x:any)=>Math.max(Number(x.receiptsCent)||0,Number(x.consumptionCent)||0))))
async function load(){
  loading.value=true; err.value=''
  try { const params:any={start:start.value,end:end.value}; if(playerSid.value.trim()) params.playerSid=playerSid.value.trim(); if(nickname.value.trim()) params.nickname=nickname.value.trim()
    const r=await http.get<ApiResult<any>>('/v1/business-data/summary',{params}); if(r.code!==0) throw new Error(r.message); data.value=r.data; writeBusinessCache()
  } catch(e){ err.value=e instanceof Error?e.message:'加载失败' } finally { loading.value=false }
}
function quick(kind:string){ const d=new Date(); const p=(x:number)=>String(x).padStart(2,'0'); const f=(x:Date)=>`${x.getFullYear()}-${p(x.getMonth()+1)}-${p(x.getDate())}`; if(kind==='today'){start.value=f(d);end.value=f(d)} else if(kind==='yesterday'){d.setDate(d.getDate()-1);start.value=f(d);end.value=f(d)} else if(kind==='week'){const day=(d.getDay()+6)%7;d.setDate(d.getDate()-day);start.value=f(d);end.value=f(new Date())} else if(kind==='month'){start.value=monthStart();end.value=today()} else {d.setDate(d.getDate()-29);start.value=f(d);end.value=today()} load() }
function clearPlayerFilter(){ playerSid.value=''; nickname.value=''; load() }
onMounted(async()=>{ const cached=readBusinessCache(); if(cached) load(); else { start.value=monthStart(); end.value=today(); await load() } })
</script>

<template>
  <div>
    <p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><div><h2>经营数据汇总</h2><span class="st-tiny">分清实际收款、客户消费与资产存量，每项数据均可追溯</span></div><button class="st-btn ghost sm" @click="load">刷新</button></div>
      <div class="filters">
        <div class="f"><label>开始日期</label><DateTimePicker v-model="start" mode="date" placeholder="开始日期"/></div>
        <div class="f"><label>结束日期（含当天）</label><DateTimePicker v-model="end" mode="date" placeholder="结束日期"/></div>
        <div class="f"><label>玩家 SID（可留空）</label><input v-model="playerSid" class="st-input" placeholder="留空 = 全部玩家"/></div>
        <div class="f"><label>玩家昵称（可留空）</label><input v-model="nickname" class="st-input" placeholder="留空 = 全部玩家"/></div>
        <div class="filter-actions"><button v-if="playerSid || nickname" type="button" class="st-btn ghost sm" @click="clearPlayerFilter">清空玩家</button><button class="st-btn primary" :disabled="loading" @click="load">查询</button></div>
      </div>
      <p class="player-hint">玩家筛选留空 = 全部玩家；SID 精确匹配，昵称按包含匹配取第一个结果；两者同时填写时以 SID 为准。</p>
      <div class="quick"><span class="st-tiny">快捷日期</span><button @click="quick('today')">今日</button><button @click="quick('yesterday')">昨日</button><button @click="quick('week')">本周</button><button @click="quick('month')">本月</button><button @click="quick('30')">近30天</button><span class="scope-chip" :class="{active:filterScopeActive}">统计范围：{{ filterScopeText }}</span><span class="period">统计期间 {{ data.start || start }} — {{ data.end || end }} · 北京时间自然日</span></div>
      <div class="metric-grid"><div class="metric"><span>在线净实收</span><b>{{ money(summary.netReceiptsCent) }}</b><small>已确认在线收款 − 成功现金退款</small></div><div class="metric"><span>在线收款</span><b>{{ money(summary.receiptsCent) }}</b><small>充值 {{ money(summary.rechargeReceiptsCent) }} · 商品 {{ money(summary.directReceiptsCent) }}</small></div><div class="metric"><span>现金退款</span><b>{{ money(summary.cashRefundCent) }}</b><small>按退款成功时间计入</small></div><div class="metric"><span>已结算消费净额</span><b>{{ money(summary.consumptionCent) }}</b><small>直接付款与余额消费，均扣除退款</small></div><div class="metric"><span>余额消费 / 退回</span><b>{{ money(summary.walletConsumptionCent) }} / {{ money(summary.walletRefundCent) }}</b><small>消费本金 {{ money(summary.principalConsumptionCent) }} · 赠金 {{ money(summary.bonusConsumptionCent) }}</small></div><div class="metric"><span>游戏卡 / 酒卡净消耗</span><b>{{ num(summary.gameCardNetCount) }} 张 / {{ drinkCards(summary.drinkCardNetUnits) }}</b><small>业务核销减退还；酒卡按 1000 Units = 1 张</small></div></div>
      <div class="tabs"><button v-for="x in [['overview','经营概览'],['trend','经营趋势'],['rank','消费榜单'],['details','业务明细'],['stock','当前资产库存'],['split','收款与消费拆分']]" :key="x[0]" :class="{on:tab===x[0]}" @click="tab=x[0] as any">{{ x[1] }}</button></div>

      <template v-if="tab==='overview'"><div class="two-col"><div class="st-panel inner"><div class="st-panel-head"><h3>经营概览 · 本期流量</h3></div><div class="mini-grid"><div><span>在线充值实收</span><b>{{ money(summary.rechargeReceiptsCent) }}</b></div><div><span>在线商品收款</span><b>{{ money(summary.directReceiptsCent) }}</b></div><div><span>商品现金退款</span><b>{{ money(summary.cashRefundCent) }}</b></div><div><span>余额本金消费</span><b>{{ money(summary.principalConsumptionCent) }}</b></div><div><span>余额赠金消费</span><b>{{ money(summary.bonusConsumptionCent) }}</b></div><div><span>退回本金 / 赠金</span><b>{{ money(summary.principalRefundCent) }} / {{ money(summary.bonusRefundCent) }}</b></div><div><span>其他本金入账</span><b>{{ money(summary.manualPrincipalCreditCent) }}</b></div></div></div>
        <div class="st-panel inner"><div class="st-panel-head"><h3>当前客户资产</h3><span class="st-tiny">当前快照 · 不随日期回溯</span></div><div class="mini-grid"><div><span>可用余额</span><b>{{ money(assets.availableCent) }}</b></div><div><span>余额本金</span><b>{{ money(assets.principalCent) }}</b></div><div><span>有效赠金</span><b>{{ money(assets.bonusCent) }}</b></div><div><span>有效游戏卡 / 酒卡</span><b>{{ num(assets.gameCardCount) }} 张 / {{ drinkCards(assets.drinkCardUnits) }}</b></div><div><span>有效礼包余量</span><b>{{ num(assets.storedBottleCount) }} 份</b></div><div><span>待补欠费</span><b>{{ money(assets.debtCent) }}</b></div></div><div class="st-tiny" style="margin-top:8px">查询时间 {{ assets.snapshotTime || '—' }}</div></div></div>
        <div class="st-panel inner"><div class="st-panel-head"><h3>游戏卡与酒卡消耗</h3><span class="st-tiny">仅业务核销及退还，排除人工调整与过期；酒卡按张展示</span></div><table class="st-table"><thead><tr><th>资产</th><th>类型</th><th>消耗数量</th><th>退还数量</th><th>净消耗</th></tr></thead><tbody><tr v-for="t in data.assetConsumption" :key="t.itemId"><td>{{ t.itemName }}</td><td>{{ assetTypeLabel(t.itemType) }}</td><td>{{ assetQty(t.itemType,t.consumedQuantity) }}</td><td>{{ assetQty(t.itemType,t.refundQuantity) }}</td><td>{{ assetQty(t.itemType,t.netQuantity) }}</td></tr></tbody></table><div v-if="!data.assetConsumption?.length" class="st-empty">暂无游戏卡或酒卡消耗</div></div></template>

      <template v-else-if="tab==='split'">
        <div class="two-col">
          <div class="st-panel inner">
            <div class="st-panel-head"><h3>收款拆分</h3><span class="st-tiny">在线收款与现金退款</span></div>
            <table class="st-table split-table"><tbody>
              <tr><td>在线充值实收</td><td>{{ money(summary.rechargeReceiptsCent) }}</td></tr>
              <tr><td>商品直接收款</td><td>{{ money(summary.directReceiptsCent) }}</td></tr>
              <tr><td>现金退款</td><td>{{ money(summary.cashRefundCent) }}</td></tr>
              <tr class="split-total"><td>在线净实收</td><td>{{ money(summary.netReceiptsCent) }}</td></tr>
            </tbody></table>
            <p class="split-formula">在线净实收 = 在线充值实收 + 商品直接收款 − 现金退款</p>
          </div>
          <div class="st-panel inner">
            <div class="st-panel-head"><h3>消费拆分</h3><span class="st-tiny">钱包消费、直接付款与退款</span></div>
            <table class="st-table split-table"><tbody>
              <tr><td>钱包消费</td><td>{{ money(summary.walletConsumptionCent) }}</td></tr>
              <tr><td>商品直接付款</td><td>{{ money(summary.directReceiptsCent) }}</td></tr>
              <tr><td>现金退款</td><td>{{ money(summary.cashRefundCent) }}</td></tr>
              <tr><td>钱包退款</td><td>{{ money(summary.walletRefundCent) }}</td></tr>
              <tr class="split-total"><td>消费净额</td><td>{{ money(summary.consumptionCent) }}</td></tr>
            </tbody></table>
            <p class="split-formula">消费净额 = 钱包消费 + 商品直接付款 − 现金退款 − 钱包退款</p>
          </div>
        </div>
        <div class="st-panel inner"><div class="st-panel-head"><h3>非现金资产消耗</h3><span class="st-tiny">游戏卡按张、酒卡按 1000 Units = 1 张</span></div>
          <div class="mini-grid"><div><span>游戏卡净消耗</span><b>{{ num(summary.gameCardNetCount) }} 张</b></div><div><span>酒卡净消耗</span><b>{{ drinkCards(summary.drinkCardNetUnits) }}</b></div><div><span>当前有效游戏卡</span><b>{{ num(assets.gameCardCount) }} 张</b></div><div><span>当前有效酒卡</span><b>{{ drinkCards(assets.drinkCardUnits) }}</b></div></div>
        </div>
      </template>

      <template v-else-if="tab==='trend'"><div class="st-panel inner"><div class="st-panel-head"><h3>实收与消费趋势</h3><span class="st-tiny">按日展示 · 在线净实收 / 消费净额</span></div><div class="bar-chart"><div v-for="t in data.trend" :key="t.period" class="bar-col"><div class="bars"><i class="receipt" :style="{height:(Number(t.receiptsCent)/maxTrend*100)+'%'}" :title="money(t.receiptsCent)"></i><i class="consume" :style="{height:(Number(t.consumptionCent)/maxTrend*100)+'%'}" :title="money(t.consumptionCent)"></i></div><span>{{ String(t.period).slice(5) }}</span></div></div><div class="legend"><span><i class="receipt"></i>在线净实收</span><span><i class="consume"></i>消费净额</span></div><table class="st-table"><thead><tr><th>期间</th><th>在线收款</th><th>现金退款</th><th>在线净实收</th><th>消费净额</th><th>游戏卡消耗</th><th>酒卡消耗</th></tr></thead><tbody><tr v-for="t in data.trend" :key="t.period"><td>{{ t.period }}</td><td>{{ money(t.receiptsCent) }}</td><td>{{ money(t.cashRefundCent) }}</td><td>{{ money(t.netReceiptsCent) }}</td><td>{{ money(t.consumptionCent) }}</td><td>{{ num(t.gameCardConsumedCount) }} 张</td><td>{{ drinkCards(t.drinkCardConsumedUnits) }}</td></tr></tbody></table></div></template>

      <template v-else-if="tab==='rank'"><div class="st-panel inner"><div class="st-panel-head"><h3>已结算消费净额</h3><span class="st-tiny">按当前所选日期和玩家筛选排名</span></div><table class="st-table"><thead><tr><th>排名</th><th>玩家 ID</th><th>玩家</th><th>已结算消费净额</th></tr></thead><tbody><tr v-for="(r,i) in data.rankings" :key="r.sid"><td>{{ i+1 }}</td><td class="st-mono">{{ r.sid }}</td><td>{{ r.playerName }}</td><td>{{ money(r.consumptionCent) }}</td></tr></tbody></table><div v-if="!data.rankings?.length" class="st-empty">No Data</div></div></template>

      <template v-else-if="tab==='details'">
        <div class="st-panel inner"><div class="st-panel-head"><h3>资金流水</h3><span class="st-tiny">充值 / 收款 / 退款</span></div>
          <div class="st-table-wrap"><table class="st-table"><thead><tr><th>玩家</th><th>业务</th><th>业务 ID</th><th>方式</th><th>金额</th><th>状态</th><th>备注</th><th>时间</th></tr></thead><tbody><tr v-for="f in data.fundDetails" :key="f.id"><td>{{ f.playerName }}<div class="st-tiny">SID {{ f.sid }}</div></td><td><span class="st-tag gray">{{ fundBizLabel(f.bizType) }}</span></td><td class="st-mono">{{ f.bizId || '—' }}</td><td>{{ methodLabel(f.method) }}</td><td>{{ money(f.amountCent) }}<div v-if="Number(f.bonusCent)" class="st-tiny">赠金 {{ money(f.bonusCent) }}</div></td><td>{{ fundStatus(f.status) }}</td><td>{{ f.remark || '—' }}</td><td>{{ time(f.createdAt) }}</td></tr></tbody></table></div>
          <div v-if="!data.fundDetails?.length" class="st-empty">暂无资金流水</div>
        </div>
        <div class="st-panel inner"><div class="st-panel-head"><h3>资产流水</h3><span class="st-tiny">游戏卡 / 酒卡 / 旧券 · 最近 200 条</span></div>
          <div class="st-table-wrap"><table class="st-table"><thead><tr><th>玩家</th><th>业务</th><th>资产</th><th>类型</th><th>变动</th><th>备注</th><th>时间</th></tr></thead><tbody><tr v-for="d in data.details" :key="d.id"><td>{{ d.playerName }}<div class="st-tiny">SID {{ d.sid }}</div></td><td>{{ d.bizType }}</td><td>{{ d.itemName || '—' }}</td><td>{{ assetTypeLabel(d.itemType) }}</td><td :class="{minus:Number(d.quantity)<0}">{{ assetLogQty(d.itemType,d.quantity) }}</td><td>{{ d.remark || '—' }}</td><td>{{ time(d.createdAt) }}</td></tr></tbody></table></div>
          <div v-if="!data.details?.length" class="st-empty">暂无资产流水</div>
        </div>
      </template>

      <template v-else><div class="st-panel inner"><div class="st-panel-head"><h3>当前有效资产库存</h3><span class="st-tiny">当前有效且仍有余量的游戏卡、酒卡；日期筛选不回溯库存</span></div><table class="st-table"><thead><tr><th>资产 ID</th><th>资产名称</th><th>资产类型</th><th>当前有效数量</th></tr></thead><tbody><tr v-for="h in assets.holdings" :key="h.itemId"><td class="st-mono">{{ h.itemId }}</td><td>{{ h.itemName }}</td><td>{{ assetTypeLabel(h.itemType) }}</td><td>{{ assetQty(h.itemType,h.quantity) }}</td></tr></tbody></table><div v-if="!assets.holdings?.length" class="st-empty">暂无库存</div></div></template>

      <div class="rules"><b>统计口径</b><ul><li v-for="r in data.rules" :key="r">{{ r }}</li></ul></div>
    </div>
  </div>
</template>

<style scoped>
.filters{display:grid;grid-template-columns:1fr 1fr .8fr .8fr auto;gap:8px;align-items:end;margin-bottom:8px}.filter-actions{display:flex;gap:6px;align-items:end}.player-hint{font-size:10px;color:var(--st-muted);line-height:1.6;margin:0 0 9px}.scope-chip{font-size:10px;color:#d5ad74;border:1px solid #5a4a30;background:#1b1510;border-radius:999px;padding:3px 9px;white-space:nowrap}.scope-chip.active{color:#f1cf78;border-color:#7d6535;background:#211810}.f label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.quick{display:flex;gap:6px;align-items:center;flex-wrap:wrap;margin-bottom:12px}.quick button{border:1px solid var(--st-border);background:#0b0b0b;color:var(--st-muted);border-radius:4px;padding:4px 8px;font-size:10px;cursor:pointer}.quick button:hover{color:var(--st-text);border-color:var(--st-accent)}.period{margin-left:auto;font-size:10px;color:var(--st-muted)}.metric-grid{display:grid;grid-template-columns:repeat(6,1fr);gap:7px;margin-bottom:12px}.metric{background:#0d0d0d;border:1px solid var(--st-border);border-radius:6px;padding:9px}.metric span{display:block;font-size:9px;color:var(--st-muted)}.metric b{display:block;font-size:15px;margin:3px 0}.metric small{display:block;font-size:8px;color:var(--st-muted-2);line-height:1.4}.tabs{display:flex;gap:0;border-bottom:1px solid var(--st-border);margin-bottom:12px;overflow:auto}.tabs button{border:0;background:transparent;color:var(--st-muted);padding:8px 13px;border-bottom:2px solid transparent;font-size:11px;white-space:nowrap}.tabs button.on{color:var(--st-text);border-bottom-color:var(--st-accent);background:#120d0d}.two-col{display:grid;grid-template-columns:1fr 1fr;gap:10px}.st-panel.inner{padding:10px;margin-bottom:10px}.mini-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:7px}.mini-grid div{border:1px solid var(--st-border);border-radius:4px;padding:6px}.mini-grid span{display:block;font-size:9px;color:var(--st-muted)}.mini-grid b{display:block;font-size:13px;margin-top:2px}.mini-grid > div:last-child:nth-child(3n+1){grid-column:1/-1}.bar-chart{display:flex;gap:8px;align-items:end;height:180px;border-bottom:1px solid var(--st-border);padding:10px 4px}.bar-col{flex:1;height:100%;display:flex;flex-direction:column;justify-content:flex-end;align-items:center;gap:4px;min-width:28px}.bars{display:flex;gap:2px;align-items:end;height:140px;width:100%;justify-content:center}.bars i{width:12px;border-radius:2px 2px 0 0;display:block;min-height:1px}.bars .receipt{background:#b52a32}.bars .consume{background:#c9aa6e}.bar-col span{font-size:8px;color:var(--st-muted)}.legend{display:flex;gap:14px;font-size:9px;color:var(--st-muted);padding:6px 0}.legend i{display:inline-block;width:8px;height:8px;border-radius:2px;margin-right:4px}.legend .receipt{background:#b52a32}.legend .consume{background:#c9aa6e}.minus{color:#f08a8f}.split-table td:first-child{color:var(--st-muted)}.split-table td:last-child{text-align:right}.split-total td{font-weight:700;color:#f1cf78;border-top:1px solid var(--st-border)}.split-formula{font-size:10px;color:var(--st-muted);line-height:1.6;margin:8px 0 0}.rules{border-top:1px solid var(--st-border);margin-top:8px;padding-top:8px;font-size:10px;color:var(--st-muted);line-height:1.7}.rules ul{margin:4px 0 0;padding-left:18px}@media(max-width:1100px){.metric-grid{grid-template-columns:repeat(3,1fr)}.filters{grid-template-columns:1fr 1fr}.filter-actions{grid-column:1/-1;justify-content:flex-start}.two-col{grid-template-columns:1fr}}@media(max-width:700px){.metric-grid{grid-template-columns:1fr 1fr}.mini-grid{grid-template-columns:1fr 1fr}.period{margin-left:0;width:100%}}
</style>
