<script setup lang="ts">
import { ref, watch } from 'vue'

type Row = { id: number; itemName: string; bizType: string; createdAt: string; changeQty: number }
const props = defineProps<{
  kind: 'GAME_CARD' | 'DRINK_CARD'
  refresh: number
  fetchLogs: (path: string) => Promise<{rows: Row[]; hasMore?: boolean}>
  formatDrink: (qty: number) => string
}>()
const title = props.kind === 'GAME_CARD' ? '游戏卡流水' : '酒卡流水'
const labels: Record<string,string> = { BATTLE_JOIN:'比赛报名', BATTLE_REBUY:'比赛 Rebuy', BATTLE_ADD_ON:'比赛 Add-on', BATTLE_REWARD:'名次奖励', BATTLE_REFUND:'比赛退回', PACKAGE:'套餐到账' }
const rows = ref<Row[]>([])
const expanded = ref(false)
const page = ref(1)
const more = ref(false)
const loading = ref(false)
const error = ref('')
let request = 0

async function load(showAll: boolean, target: number) {
  const id = ++request
  loading.value = true
  error.value = ''
  try {
    const result = await props.fetchLogs(`/v1/customer/assets/logs?type=${props.kind}&page=${target}&pageSize=${showAll ? 20 : 3}`)
    if (id !== request) return
    rows.value = result.rows
    more.value = !!result.hasMore
    expanded.value = showAll
    page.value = target
  } catch {
    if (id === request) error.value = '流水加载失败，请重试'
  } finally {
    if (id === request) loading.value = false
  }
}
watch(() => props.refresh, () => load(expanded.value, page.value), { immediate: true })
</script>

<template>
  <section class="c-card history">
    <h3>{{ title }}</h3>
    <div v-for="row in rows" :key="row.id" class="entry">
      <span>{{ row.itemName }}<small class="st-tiny">{{ labels[row.bizType] || row.bizType }} · {{ String(row.createdAt || '').slice(0,16).replace('T',' ') }}</small></span>
      <b>{{ row.changeQty > 0 ? '+' : '' }}{{ kind === 'DRINK_CARD' ? formatDrink(row.changeQty) : row.changeQty + ' 张' }}</b>
    </div>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <div v-else-if="!rows.length" class="c-empty">{{ loading ? '加载中…' : '暂无' + title }}</div>
    <div v-if="expanded && (page > 1 || more)" class="pages">
      <button v-if="page > 1" class="privacy-link" :disabled="loading" @click="load(true, page - 1)">上一页</button>
      <button v-if="more" class="privacy-link" :disabled="loading" @click="load(true, page + 1)">下一页</button>
    </div>
    <div v-if="more || expanded" class="actions">
      <button class="toggle" :disabled="loading" :aria-expanded="expanded" @click="load(!expanded, 1)">{{ expanded ? '收起' : '展开更多' }}</button>
    </div>
  </section>
</template>

<style scoped>
.history h3 { margin:0 0 6px; font-size:16px }
.entry { display:flex; align-items:center; justify-content:space-between; gap:12px; padding:10px 0 }
.entry + .entry, .actions { border-top:1px solid #302b29 }
.entry span { min-width:0; overflow-wrap:anywhere }
.entry small { display:block; margin-top:3px; font-size:12px; color:#afa69a }
.entry b { white-space:nowrap; font-variant-numeric:tabular-nums }
.actions,.pages { display:flex; justify-content:center; gap:12px; padding-top:6px }
.history button { border:0; background:transparent; color:#dbbd8b; font:inherit; font-size:13px; min-height:40px; padding:0 14px; cursor:pointer }
.toggle::after { content:""; display:inline-block; width:6px; height:6px; margin:0 0 3px 8px; border:solid currentColor; border-width:0 1px 1px 0; transform:rotate(45deg) }
.toggle[aria-expanded="true"]::after { transform:rotate(225deg); margin-bottom:0 }
.history button:disabled { opacity:.6 }
</style>
