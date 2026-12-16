<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import { getQrBlob, setQrBlob } from './qrCache'
const d = ref<any>({})
const emit = defineEmits<{ (e:'navigate', view:'orders'|'battles', status?:number):void }>()
const msg = ref('')
const err = ref('')
const rank = ref<any>({})
const screenOpen = ref(false)
const screenTitle = ref('')
const screenType = ref<'rank'|'card'>('rank')
const qrObjectUrl = ref('')
const qrBlob = ref<Blob | null>(null)
const screenRows = computed(() => screenType.value === 'card' ? (rank.value.cardRankings || []) : (rank.value.rankings || []))
const podium = computed(()=>[screenRows.value[1],screenRows.value[0],screenRows.value[2]].map((row,index)=>({row,place:[2,1,3][index]})).filter(x=>x.row))
const restRows = computed(()=>screenRows.value.slice(3))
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
async function openScreen(type: string) {
  try { const r = await http.get<ApiResult<any>>('/v1/rank/overview'); if (r.code !== 0) throw new Error(r.message); rank.value = r.data; screenType.value = type === 'card' ? 'card' : 'rank'; screenTitle.value = screenType.value === 'card' ? '荣誉榜大屏' : '段位榜大屏'; screenOpen.value = true } catch (e) { err.value = e instanceof Error ? e.message : '加载失败' }
}
async function changeLogo() {
  const url = window.prompt('门店 Logo 图片 URL（可先上传到 /uploads）', d.value.store?.logoUrl || ''); if (url === null) return
  try { const r = await http.put<ApiResult<any>>('/v1/admin/store-logo', { logoUrl: url }); if (r.code !== 0) throw new Error(r.message); d.value.store.logoUrl = url; msg.value = 'Logo 已更新'; setTimeout(() => msg.value = '', 1600) } catch (e) { err.value = e instanceof Error ? e.message : '保存失败' }
}
async function loadQr(force = false) {
  const storeId = d.value.store?.id || sessionStorage.getItem('somtop.storeId') || '0'
  const cacheKey = `store:${storeId}`
  try {
    let blob = force ? undefined : getQrBlob(cacheKey)
    if (!blob) {
      const token = sessionStorage.getItem('somtop.accessToken') || ''
      const res = await fetch('/api/v1/admin/qrcodes/store', { headers: { Authorization: `Bearer ${token}` } })
      if (!res.ok) throw new Error('二维码生成失败')
      blob = await res.blob()
      setQrBlob(cacheKey, blob)
    }
    qrBlob.value = blob
    if (qrObjectUrl.value) URL.revokeObjectURL(qrObjectUrl.value)
    qrObjectUrl.value = URL.createObjectURL(blob)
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

const metricIcons: Record<string,string> = {
  users:'<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/></svg>',
  inbox:'<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><polyline points="22 12 16 12 14 15 10 15 8 12 2 12"/><path d="M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"/></svg>',
  trophy:'<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M8 21h8"/><path d="M12 17v4"/><path d="M7 4h10v5a5 5 0 0 1-10 0z"/><path d="M7 5H4v2a3 3 0 0 0 3 3"/><path d="M17 5h3v2a3 3 0 0 1-3 3"/></svg>',
  receipt:'<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M4 2v20l2-1 2 1 2-1 2 1 2-1 2 1V2l-2 1-2-1-2 1-2-1-2 1z"/><path d="M8 7h8M8 11h8M8 15h5"/></svg>',
  card:'<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="2" y="5" width="20" height="14" rx="2"/><path d="M2 10h20"/></svg>',
  gift:'<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="8" width="18" height="13" rx="2"/><path d="M12 8v13M3 12h18"/><path d="M7.5 8a2.5 2.5 0 0 1 0-5C11 3 12 8 12 8s1-5 4.5-5a2.5 2.5 0 0 1 0 5"/></svg>',
  calendar:'<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v4M8 2v4M3 10h18"/></svg>',
  userPlus:'<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><line x1="19" y1="8" x2="19" y2="14"/><line x1="22" y1="11" x2="16" y2="11"/></svg>',
  wine:'<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M8 22h8"/><path d="M12 15v7"/><path d="M7 3h10l-1 7a4 4 0 0 1-8 0z"/><path d="M6 3h2M16 3h2"/></svg>',
  clock:'<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><polyline points="12 7 12 12 15 14"/></svg>',
  undo:'<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M9 14 4 9l5-5"/><path d="M4 9h10.5a5.5 5.5 0 0 1 0 11H11"/></svg>'
}
function metricIcon(name:string){ return metricIcons[name] || metricIcons.users }
function money(c: number | undefined) { return '¥' + ((c || 0) / 100).toFixed(2) }
onMounted(async () => { await load(); await loadQr() })
onBeforeUnmount(() => { if (qrObjectUrl.value) URL.revokeObjectURL(qrObjectUrl.value) })
</script>

<template>
  <div>
    <Teleport to="#page-actions"><div class="dash-actions"><button class="st-btn primary" @click="openScreen('rank')">段位榜大屏</button><button class="st-btn primary" @click="openScreen('card')">荣誉榜大屏</button><button class="st-btn ghost" @click="load">刷新数据</button></div></Teleport>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p>
    <p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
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
        <div class="logo-box"><img v-if="d.store?.logoUrl" :src="d.store.logoUrl" alt="logo" style="max-height:90px" /><template v-else><img src="/sr-logo.png" alt="STARRIVER" style="max-height:90px" /></template></div>
        <button class="st-btn ghost sm" @click="changeLogo">修改 Logo</button>
      </div>

      <div class="st-panel qr-panel">
        <div class="st-panel-head"><div class="st-kicker">门店二维码</div><span class="st-tiny">H5 版</span></div>
        <div class="qr-box"><img v-if="qrObjectUrl" :src="qrObjectUrl" alt="门店二维码" class="qr-img" /><div v-else class="st-tiny" style="color:#666;padding:30px">生成中…</div></div>
        <div class="st-tiny" style="text-align:center;margin-top:8px">扫码进入当前门店</div>
        <div class="st-inline" style="justify-content:center;margin-top:8px"><button class="st-btn ghost sm" @click="loadQr(true)">重新生成</button><button class="st-btn ghost sm" @click="downloadQr">下载</button></div>
      </div>

      <div class="st-panel mode-panel">
        <div class="st-kicker">积分模式</div>
        <div class="trophy">🏆</div>
        <div class="st-tiny">段位模式已开启</div>
      </div>
    </div>

    <div class="live-metrics">
      <div class="live-metric tone-gold"><div class="live-icon" v-html="metricIcon('users')"></div><div><div class="live-k">玩家总数</div><div class="live-v">{{ d.totalPlayers || 0 }}</div></div></div>
      <button type="button" class="live-metric tone-red metric-button" @click="emit('navigate','orders',0)"><div class="live-icon" v-html="metricIcon('inbox')"></div><div><div class="live-k">待处理订单</div><div class="live-v">{{ d.pendingOrders || 0 }}</div></div></button>
      <button type="button" class="live-metric tone-green metric-button" @click="emit('navigate','battles',2)"><div class="live-icon" v-html="metricIcon('trophy')"></div><div><div class="live-k">进行中比赛</div><div class="live-v">{{ d.activeBattles || 0 }}</div></div></button>
      <div class="live-metric tone-orange"><div class="live-icon" v-html="metricIcon('receipt')"></div><div><div class="live-k">未结欠费</div><div class="live-v">{{ money(d.debtCent) }}</div></div></div>
      <div class="live-metric tone-blue"><div class="live-icon" v-html="metricIcon('card')"></div><div><div class="live-k">余额总额</div><div class="live-v">{{ money(d.balanceCent) }}</div></div></div>
      <div class="live-metric tone-purple"><div class="live-icon" v-html="metricIcon('gift')"></div><div><div class="live-k">有效礼包</div><div class="live-v">{{ d.validGifts || 0 }}</div></div></div>
    </div>

    <div class="business-panel">
      <div class="business-head"><div><h2>经营数据</h2><span class="st-tiny">{{ d.businessDayStart?.slice(0,10) }} 06:00 至次日 06:00</span></div><button class="st-btn ghost sm" @click="load">刷新</button></div>
      <div class="business-grid">
        <div class="live-metric compact tone-gold"><div class="live-icon" v-html="metricIcon('receipt')"></div><div><div class="live-k">本营业日实收</div><div class="live-v">{{ money(d.revenueCent) }}</div></div></div>
        <div class="live-metric compact tone-red"><div class="live-icon" v-html="metricIcon('calendar')"></div><div><div class="live-k">今日订单</div><div class="live-v">{{ d.todayOrders || 0 }}</div></div></div>
        <div class="live-metric compact tone-gold"><div class="live-icon" v-html="metricIcon('userPlus')"></div><div><div class="live-k">今日新增玩家</div><div class="live-v">{{ d.newPlayers || 0 }}</div></div></div>
        <div class="live-metric compact tone-green"><div class="live-icon" v-html="metricIcon('trophy')"></div><div><div class="live-k">今日比赛</div><div class="live-v">{{ d.todayBattles || 0 }}</div></div></div>
        <div class="live-metric compact tone-green"><div class="live-icon" v-html="metricIcon('users')"></div><div><div class="live-k">当前参赛人数</div><div class="live-v">{{ d.currentParticipants || 0 }}</div></div></div>
        <div class="live-metric compact tone-orange"><div class="live-icon" v-html="metricIcon('receipt')"></div><div><div class="live-k">欠费余额</div><div class="live-v">{{ money(d.debtCent) }}</div></div></div>
        <div class="live-metric compact tone-blue"><div class="live-icon" v-html="metricIcon('wine')"></div><div><div class="live-k">酒卡存量</div><div class="live-v">{{ ((d.drinkCardStock || 0) / 1000).toFixed(1) }} <small>张</small></div></div></div>
        <div class="live-metric compact tone-purple"><div class="live-icon" v-html="metricIcon('gift')"></div><div><div class="live-k">礼包剩余量</div><div class="live-v">{{ d.giftRemaining || 0 }}</div></div></div>
        <div class="live-metric compact tone-orange"><div class="live-icon" v-html="metricIcon('clock')"></div><div><div class="live-k">7 天内到期礼包</div><div class="live-v">{{ d.giftExpiring7 || 0 }}</div></div></div>
        <div class="live-metric compact tone-red"><div class="live-icon" v-html="metricIcon('undo')"></div><div><div class="live-k">未退款关闭订单</div><div class="live-v">{{ d.unrefundedClosedOrders || 0 }}</div></div></div>
      </div>
    </div>

    <div class="toggle-row">
      <div class="st-panel toggle"><div><b>荷官余额调整</b><p>允许荷官手工增加或扣减玩家本金、赠金</p></div><button class="switch" :class="{on:d.settings?.dealerAdjustmentEnabled}" @click="toggle('dealerAdjustmentEnabled')"><i></i></button></div>
      <div class="st-panel toggle"><div><b>荷官端水印</b><p>在荷官端所有页面显示员工身份水印</p></div><button class="switch" :class="{on:d.settings?.watermarkEnabled}" @click="toggle('watermarkEnabled')"><i></i></button></div>
    </div>

    <div class="st-panel banner-panel"><div class="st-panel-head"><h2>客户端首页 Banner</h2><span class="st-tiny">顾客端活动位</span></div><div class="banner-empty">未配置 Banner · 顾客端显示默认门店主视觉</div></div>

    <div v-if="screenOpen" class="screen-bg" @click.self="screenOpen=false"><div class="screen-modal" role="dialog" aria-modal="true" :aria-label="screenTitle">
      <div class="st-panel-head"><div><h2>{{ screenTitle }}</h2><span class="st-tiny">{{ screenType === 'card' ? '按酒卡数量排序' : '按赛季积分排序' }}</span></div><button class="st-btn ghost sm" @click="screenOpen=false">关闭</button></div>
      <div v-if="podium.length" class="podium">
        <div v-for="item in podium" :key="item.row.sid" class="podium-place" :class="'place-'+item.place">
          <span class="podium-medal">{{ item.place === 1 ? '🥇' : item.place === 2 ? '🥈' : '🥉' }}</span><span class="podium-rank">第 {{ item.place }} 名</span>
          <b>{{ item.row.name }}</b><small>{{ item.row.sid }}</small><strong>{{ item.row.score }} <em>{{ screenType === 'card' ? '张酒卡' : '积分' }}</em></strong><span v-if="screenType === 'rank'" class="tier-name">{{ item.row.tierName }}</span>
        </div>
      </div>
      <div v-else class="st-empty">暂无榜单数据</div>
      <div v-if="restRows.length" class="leaderboard-list"><div v-for="(r,i) in restRows" :key="r.sid" class="leaderboard-row"><span class="st-mono">{{ i+4 }}</span><b>{{ r.name }}</b><span class="st-mono">{{ r.sid }}</span><span>{{ screenType === 'rank' ? r.tierName : '' }}</span><strong>{{ r.score }}</strong></div></div>
    </div></div>
  </div>
</template>

<style scoped>
.dash-actions{display:flex;gap:8px;justify-content:flex-end;align-items:center}.screen-bg{position:fixed;inset:0;background:#000000d9;z-index:80;display:flex;align-items:center;justify-content:center;padding:24px}.screen-modal{width:min(900px,100%);max-height:80vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.screen-modal .st-table td{font-size:18px;padding:14px 10px}.dash-grid{display:grid;grid-template-columns:1.25fr .7fr 1fr .65fr;gap:10px;margin-bottom:12px}.store-panel{min-height:220px}.store-panel h2{font-size:24px;margin:8px 0 2px}.store-panel p{font-size:12px;margin:0}.store-stats{display:grid;grid-template-columns:repeat(3,1fr);gap:8px;margin-top:16px}.store-stats div{background:#0b0b0b;border:1px solid var(--st-border);border-radius:7px;padding:8px}.store-stats span{display:block;font-size:9px;color:var(--st-muted-2)}.store-stats b{display:block;font-size:15px;margin-top:2px}.logo-panel,.qr-panel,.mode-panel{display:flex;flex-direction:column;align-items:center;justify-content:center;gap:8px}.logo-box{width:150px;height:120px;background:#000;border:1px solid #222;display:flex;flex-direction:column;align-items:center;justify-content:center;color:#c98287}.brand-mark{width:38px;height:38px;border-radius:50%;border:1px solid #c9aa6e;display:grid;place-items:center;color:#c9aa6e;font-family:Georgia,serif;font-size:22px;margin-bottom:4px}.qr-box{background:#fff;padding:8px;border-radius:2px;min-width:148px;min-height:148px;display:grid;place-items:center}.qr-img{width:132px;height:132px;display:block}.trophy{width:56px;height:56px;border-radius:10px;background:#1d1810;border:1px solid #5a4a30;display:grid;place-items:center;font-size:26px}.toggle-row{display:grid;grid-template-columns:1fr 1fr;gap:10px;margin-bottom:12px}.toggle{display:flex;align-items:center;justify-content:space-between;gap:18px}.toggle b{font-size:12px}.toggle p{font-size:10px;color:var(--st-muted);margin:4px 0 0}.switch{width:38px;height:20px;border-radius:99px;background:#2a2521;border:1px solid #3a332c;position:relative;flex:none;padding:0}.switch i{position:absolute;top:2px;left:2px;width:14px;height:14px;border-radius:50%;background:#897f73;transition:.2s}.switch.on{background:#b52a32;border-color:#b52a32}.switch.on i{left:20px;background:#fff}.rebuy-panel p{font-size:10px;color:var(--st-muted);margin:4px 0}.rebuy-val{display:inline-grid;place-items:center;min-width:48px;height:30px;border:1px solid var(--st-border);border-radius:5px;background:#0b0b0b}.banner-empty{border:1px dashed var(--st-border-2);border-radius:7px;padding:26px;text-align:center;color:var(--st-muted);font-size:11px}@media(max-width:1200px){.dash-actions{display:flex;gap:8px;justify-content:flex-end;align-items:center}.screen-bg{position:fixed;inset:0;background:#000000d9;z-index:80;display:flex;align-items:center;justify-content:center;padding:24px}.screen-modal{width:min(900px,100%);max-height:80vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.screen-modal .st-table td{font-size:18px;padding:14px 10px}.dash-grid{grid-template-columns:1fr 1fr}}@media(max-width:800px){.dash-grid,.toggle-row{grid-template-columns:1fr}}
.metric-link{font:inherit;text-align:left;cursor:pointer;width:100%;color:inherit}.metric-link:hover,.metric-link:focus-visible{border-color:var(--st-accent);outline:none}.metric-link .s{color:#d8b579}.podium{display:flex;align-items:end;justify-content:center;gap:12px;margin:26px 0 22px}.podium-place{flex:1;min-width:0;max-width:240px;display:flex;flex-direction:column;align-items:center;text-align:center;gap:6px;padding:24px 12px 18px;border:1px solid #56432c;border-radius:10px;background:#1a1511}.podium-place.place-1{min-height:220px;border-color:#c8a35c;background:#211a10}.podium-place.place-2{min-height:185px}.podium-place.place-3{min-height:165px}.podium-medal{font-size:30px}.podium-rank{color:#d8b579;font-size:11px}.podium-place b{font-size:18px;overflow-wrap:anywhere}.podium-place small{color:#aaa097}.podium-place strong{font-size:25px;color:#f0d49d}.podium-place em{font-size:11px;font-style:normal;color:#d5c5a9}.tier-name{font-size:11px;color:#cfc2ae}.leaderboard-list{border-top:1px solid var(--st-border)}.leaderboard-row{display:grid;grid-template-columns:36px 1fr 1fr 1fr 70px;gap:10px;align-items:center;padding:12px;border-bottom:1px solid var(--st-border);font-size:12px}.leaderboard-row strong{text-align:right;color:#f0d49d}@media(max-width:600px){.podium{gap:5px}.podium-place{padding:12px 5px;min-height:150px!important}.podium-place b{font-size:12px}.podium-place strong{font-size:18px}.leaderboard-row{grid-template-columns:24px 1fr 55px}.leaderboard-row .st-mono:nth-of-type(2),.leaderboard-row span:nth-of-type(3){display:none}}.live-metrics{display:grid;grid-template-columns:repeat(3,1fr);gap:12px;margin-bottom:18px}.live-metric{display:flex;align-items:center;gap:13px;min-height:88px;padding:14px 16px;background:#0d0d0e;border:1px solid var(--st-border);border-top:2px solid var(--tone,#c9aa6e);border-radius:8px;color:var(--st-text);text-align:left;font:inherit}.live-metric .live-icon{width:42px;height:42px;flex:none;border:1px solid color-mix(in srgb,var(--tone,#c9aa6e) 60%,#2b2b2f);border-radius:6px;background:color-mix(in srgb,var(--tone,#c9aa6e) 10%,#0b0b0b);color:var(--tone,#c9aa6e);display:grid;place-items:center;padding:9px}.live-icon svg{width:100%;height:100%}.live-k{font-size:13px;color:var(--st-muted);line-height:1.4}.live-v{font-size:27px;font-weight:800;line-height:1.25;margin-top:2px;color:var(--st-text)}.live-v small{font-size:12px;font-weight:400;color:var(--st-muted)}.metric-button{cursor:pointer;width:100%}.metric-button:hover{border-color:var(--tone,#c9aa6e);background:#121213}.tone-gold{--tone:#c9aa6e}.tone-red{--tone:#c3454d}.tone-green{--tone:#65a77a}.tone-blue{--tone:#5f91bd}.tone-purple{--tone:#a476b0}.tone-orange{--tone:#c58c4a}.business-panel{margin-bottom:14px}.business-head{display:flex;align-items:center;justify-content:space-between;gap:12px;margin-bottom:10px}.business-head h2{font-size:17px;margin:0}.business-head .st-tiny{display:block;margin-top:3px}.business-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:10px}.live-metric.compact{min-height:76px;padding:11px 13px;border-radius:7px}.live-metric.compact .live-icon{width:36px;height:36px;padding:8px}.live-metric.compact .live-k{font-size:12px}.live-metric.compact .live-v{font-size:23px}@media(max-width:1100px){.live-metrics,.business-grid{grid-template-columns:repeat(2,1fr)}}@media(max-width:700px){.live-metrics,.business-grid{grid-template-columns:1fr}}
</style>
