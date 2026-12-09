<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
const d = ref<any>({})
const msg = ref('')
const err = ref('')
const rank = ref<any>({})
const screenOpen = ref(false)
const screenTitle = ref('')
const qrObjectUrl = ref('')
const qrBlob = ref<Blob | null>(null)
const screenRows = computed(() => screenTitle.value.includes('酒卡') ? (rank.value.cardRankings || []) : (rank.value.rankings || []))
async function load() {
  err.value = ''
  try { const r = await http.get<ApiResult<any>>('/v1/admin/dashboard'); if (r.code !== 0) throw new Error(r.message); d.value = r.data }
  catch (e) { err.value = e instanceof Error ? e.message : '加载失败' }
}
async function save(patch: any) {
  try { const r = await http.put<ApiResult<any>>('/v1/admin/store-settings', patch); if (r.code !== 0) throw new Error(r.message); d.value.settings = r.data; msg.value = '设置已保存'; setTimeout(() => msg.value = '', 1600) }
  catch (e) { err.value = e instanceof Error ? e.message : '保存失败' }
}
function toggle(key: string) { save({ [key]: !d.value.settings?.[key] }) }
function setRebuy(delta: number) { const v = Math.max(0, Number(d.value.settings?.rebuyLimit || 0) + delta); save({ rebuyLimit: v }) }
async function openScreen(type: string) {
  try { const r = await http.get<ApiResult<any>>('/v1/rank/overview'); if (r.code !== 0) throw new Error(r.message); rank.value = r.data; screenTitle.value = type === 'card' ? '酒卡榜大屏' : '段位榜大屏'; screenOpen.value = true } catch (e) { err.value = e instanceof Error ? e.message : '加载失败' }
}
async function changeLogo() {
  const url = window.prompt('门店 Logo 图片 URL（可先上传到 /uploads）', d.value.store?.logoUrl || ''); if (url === null) return
  try { const r = await http.put<ApiResult<any>>('/v1/admin/store-logo', { logoUrl: url }); if (r.code !== 0) throw new Error(r.message); d.value.store.logoUrl = url; msg.value = 'Logo 已更新'; setTimeout(() => msg.value = '', 1600) } catch (e) { err.value = e instanceof Error ? e.message : '保存失败' }
}
async function loadQr() {
  try {
    const token = sessionStorage.getItem('somtop.accessToken') || ''
    const res = await fetch('/api/v1/admin/qrcodes/store', { headers: { Authorization: `Bearer ${token}` } })
    if (!res.ok) throw new Error('二维码生成失败')
    qrBlob.value = await res.blob()
    if (qrObjectUrl.value) URL.revokeObjectURL(qrObjectUrl.value)
    qrObjectUrl.value = URL.createObjectURL(qrBlob.value)
  } catch (e) { err.value = e instanceof Error ? e.message : '二维码生成失败' }
}
function downloadQr() {
  if (!qrBlob.value) { loadQr(); return }
  const a = document.createElement('a')
  a.href = URL.createObjectURL(qrBlob.value)
  a.download = 'somtop-store-qr.png'
  a.click()
  URL.revokeObjectURL(a.href)
}

function money(c: number | undefined) { return '¥' + ((c || 0) / 100).toFixed(2) }
onMounted(async () => { await load(); await loadQr() })
</script>

<template>
  <div>
    <div class="dash-actions"><button class="st-btn primary" @click="openScreen('rank')">荣誉榜大屏</button><button class="st-btn primary" @click="openScreen('card')">段位榜大屏</button><button class="st-btn ghost" @click="load">刷新数据</button></div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p>
    <p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-metrics">
      <div class="st-metric"><div class="k">今日实收</div><div class="v">{{ money(d.revenueCent) }}</div><div class="s">CASH / POS / BALANCE</div></div>
      <div class="st-metric"><div class="k">进行中比赛</div><div class="v">{{ d.activeBattles || 0 }} <small>场</small></div><div class="s">现场状态</div></div>
      <div class="st-metric"><div class="k">待处理订单</div><div class="v">{{ d.pendingOrders || 0 }} <small>单</small></div><div class="s">酒水/套餐</div></div>
      <div class="st-metric"><div class="k">未结欠费</div><div class="v">{{ money(d.debtCent) }}</div><div class="s">{{ d.totalPlayers || 0 }} 位玩家</div></div>
    </div>

    <div class="dash-grid">
      <div class="st-panel store-panel">
        <div class="st-kicker">CURRENT STORE</div>
        <h2>{{ d.store?.name || '—' }}</h2>
        <p class="st-muted">{{ d.store?.address || '—' }}</p>
        <div class="st-inline" style="margin-top:12px"><span class="st-tag green">营业中</span><span class="st-tag gold">段位模式</span><span class="st-tag gray">单店</span></div>
        <div class="store-stats"><div><span>玩家总数</span><b>{{ d.totalPlayers || 0 }}</b></div><div><span>今日新增</span><b>{{ d.newPlayers || 0 }}</b></div><div><span>未结欠费</span><b>{{ money(d.debtCent) }}</b></div></div>
        <div class="st-inline" style="margin-top:16px"><a class="st-btn ghost sm" :href="d.h5Url" target="_blank">门店 H5</a><button class="st-btn ghost sm" @click="load">刷新数据</button></div>
      </div>

      <div class="st-panel logo-panel">
        <div class="st-kicker">STORE LOGO</div>
        <div class="logo-box"><img v-if="d.store?.logoUrl" :src="d.store.logoUrl" alt="logo" style="max-height:90px" /><template v-else><div class="brand-mark">S</div><b>听花</b></template></div>
        <button class="st-btn ghost sm" @click="changeLogo">修改 Logo</button>
      </div>

      <div class="st-panel qr-panel">
        <div class="st-panel-head"><div class="st-kicker">门店二维码</div><span class="st-tiny">H5 版</span></div>
        <div class="qr-box"><img v-if="qrObjectUrl" :src="qrObjectUrl" alt="门店二维码" class="qr-img" /><div v-else class="st-tiny" style="color:#666;padding:30px">生成中…</div></div>
        <div class="st-tiny" style="text-align:center;margin-top:8px">扫码进入当前门店</div>
        <div class="st-inline" style="justify-content:center;margin-top:8px"><button class="st-btn ghost sm" @click="loadQr">重新生成</button><button class="st-btn ghost sm" @click="downloadQr">下载</button></div>
      </div>

      <div class="st-panel mode-panel">
        <div class="st-kicker">积分模式</div>
        <div class="trophy">🏆</div>
        <div class="st-tiny">段位模式已开启</div>
      </div>
    </div>

    <div class="toggle-row">
      <div class="st-panel toggle"><div><b>荷官余额调整</b><p>允许荷官手工增加或扣减玩家本金、赠金</p></div><button class="switch" :class="{on:d.settings?.dealerAdjustmentEnabled}" @click="toggle('dealerAdjustmentEnabled')"><i></i></button></div>
      <div class="st-panel toggle"><div><b>荷官端水印</b><p>在荷官端所有页面显示员工身份水印</p></div><button class="switch" :class="{on:d.settings?.watermarkEnabled}" @click="toggle('watermarkEnabled')"><i></i></button></div>
    </div>

    <div class="st-panel rebuy-panel">
      <div class="st-kicker">REBUY LIMIT</div><b>每位玩家每场 Rebuy 上限</b><p>0 表示不限次数；降低上限只影响后续 Rebuy，已完成次数和扣款保持不变。</p>
      <div class="st-inline" style="margin-top:10px"><button class="st-btn ghost sm" @click="setRebuy(-1)">−</button><span class="rebuy-val">{{ d.settings?.rebuyLimit || 0 }}</span><button class="st-btn ghost sm" @click="setRebuy(1)">＋</button><button class="st-btn primary sm" @click="save({rebuyLimit:d.settings?.rebuyLimit||0})">保存</button></div>
    </div>

    <div class="st-panel banner-panel"><div class="st-panel-head"><h2>客户端首页 Banner</h2><span class="st-tiny">顾客端活动位</span></div><div class="banner-empty">未配置 Banner · 顾客端显示默认门店主视觉</div></div>

    <div v-if="screenOpen" class="screen-bg" @click.self="screenOpen=false"><div class="screen-modal"><div class="st-panel-head"><h2>{{ screenTitle }}</h2><button class="st-btn ghost sm" @click="screenOpen=false">关闭</button></div><div class="st-table-wrap"><table class="st-table"><thead><tr><th>#</th><th>玩家</th><th>SID</th><th>{{ screenTitle.includes('酒卡')?'酒卡':'段位分' }}</th></tr></thead><tbody><tr v-for="(r,i) in screenRows" :key="r.sid"><td>{{ i+1 }}</td><td>{{ r.name }}</td><td class="st-mono">{{ r.sid }}</td><td>{{ r.score }}</td></tr></tbody></table></div></div></div>
  </div>
</template>

<style scoped>
.dash-actions{display:flex;gap:8px;justify-content:flex-end;margin-bottom:10px}.screen-bg{position:fixed;inset:0;background:#000000d9;z-index:80;display:flex;align-items:center;justify-content:center;padding:24px}.screen-modal{width:min(900px,100%);max-height:80vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.screen-modal .st-table td{font-size:18px;padding:14px 10px}.dash-grid{display:grid;grid-template-columns:1.25fr .7fr 1fr .65fr;gap:10px;margin-bottom:12px}.store-panel{min-height:220px}.store-panel h2{font-size:24px;margin:8px 0 2px}.store-panel p{font-size:12px;margin:0}.store-stats{display:grid;grid-template-columns:repeat(3,1fr);gap:8px;margin-top:16px}.store-stats div{background:#0b0b0b;border:1px solid var(--st-border);border-radius:7px;padding:8px}.store-stats span{display:block;font-size:9px;color:var(--st-muted-2)}.store-stats b{display:block;font-size:15px;margin-top:2px}.logo-panel,.qr-panel,.mode-panel{display:flex;flex-direction:column;align-items:center;justify-content:center;gap:8px}.logo-box{width:150px;height:120px;background:#000;border:1px solid #222;display:flex;flex-direction:column;align-items:center;justify-content:center;color:#c98287}.brand-mark{width:38px;height:38px;border-radius:50%;border:1px solid #c9aa6e;display:grid;place-items:center;color:#c9aa6e;font-family:Georgia,serif;font-size:22px;margin-bottom:4px}.qr-box{background:#fff;padding:8px;border-radius:2px;min-width:148px;min-height:148px;display:grid;place-items:center}.qr-img{width:132px;height:132px;display:block}.trophy{width:56px;height:56px;border-radius:10px;background:#1d1810;border:1px solid #5a4a30;display:grid;place-items:center;font-size:26px}.toggle-row{display:grid;grid-template-columns:1fr 1fr;gap:10px;margin-bottom:12px}.toggle{display:flex;align-items:center;justify-content:space-between;gap:18px}.toggle b{font-size:12px}.toggle p{font-size:10px;color:var(--st-muted);margin:4px 0 0}.switch{width:38px;height:20px;border-radius:99px;background:#2a2521;border:1px solid #3a332c;position:relative;flex:none;padding:0}.switch i{position:absolute;top:2px;left:2px;width:14px;height:14px;border-radius:50%;background:#897f73;transition:.2s}.switch.on{background:#b52a32;border-color:#b52a32}.switch.on i{left:20px;background:#fff}.rebuy-panel p{font-size:10px;color:var(--st-muted);margin:4px 0}.rebuy-val{display:inline-grid;place-items:center;min-width:48px;height:30px;border:1px solid var(--st-border);border-radius:5px;background:#0b0b0b}.banner-empty{border:1px dashed var(--st-border-2);border-radius:7px;padding:26px;text-align:center;color:var(--st-muted);font-size:11px}@media(max-width:1200px){.dash-actions{display:flex;gap:8px;justify-content:flex-end;margin-bottom:10px}.screen-bg{position:fixed;inset:0;background:#000000d9;z-index:80;display:flex;align-items:center;justify-content:center;padding:24px}.screen-modal{width:min(900px,100%);max-height:80vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.screen-modal .st-table td{font-size:18px;padding:14px 10px}.dash-grid{grid-template-columns:1fr 1fr}}@media(max-width:800px){.dash-grid,.toggle-row{grid-template-columns:1fr}}
</style>
