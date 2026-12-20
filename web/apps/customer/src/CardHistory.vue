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
  <section class="c-card">
    <div class="c-row"><h3>{{ title }}</h3>
      <button v-if="more || expanded" class="privacy-link" :disabled="loading" :aria-expanded="expanded" @click="load(!expanded, 1)">{{ expanded ? '收起' : '展开更多' }}</button>
    </div>
    <div v-for="row in rows" :key="row.id" class="c-row">
      <span>{{ row.itemName }}<small class="st-tiny">{{ row.bizType }} · {{ String(row.createdAt || '').slice(0,16) }}</small></span>
      <b>{{ row.changeQty > 0 ? '+' : '' }}{{ kind === 'DRINK_CARD' ? formatDrink(row.changeQty) : row.changeQty + ' 张' }}</b>
    </div>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <div v-else-if="!rows.length" class="c-empty">{{ loading ? '加载中…' : '暂无' + title }}</div>
    <div v-if="expanded && (page > 1 || more)" class="c-row">
      <button v-if="page > 1" class="privacy-link" :disabled="loading" @click="load(true, page - 1)">上一页</button>
      <button v-if="more" class="privacy-link" :disabled="loading" @click="load(true, page + 1)">下一页</button>
    </div>
  </section>
</template>
