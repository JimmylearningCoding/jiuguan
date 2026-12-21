<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'

const props = defineProps<{ notices?: { id: number; title?: string; imageUrl?: string }[] }>()
const posters = computed(() => (props.notices || []).filter(notice => notice.imageUrl?.trim()))
const track = ref<HTMLElement | null>(null)
const active = ref(0)
const paused = ref(false)
const touching = ref(false)
const inView = ref(false)
const motion = window.matchMedia('(prefers-reduced-motion: reduce)')
const reducedMotion = ref(motion.matches)
let timer: ReturnType<typeof setTimeout> | undefined
let observer: IntersectionObserver | undefined

function schedule() {
  clearTimeout(timer)
  if (posters.value.length < 2 || paused.value || touching.value || reducedMotion.value
    || !inView.value || document.hidden) return
  timer = setTimeout(() => {
    if (active.value < posters.value.length - 1) select(active.value + 1)
    else select(0, false)
  }, 6000)
}

function select(index: number, animate = true) {
  const rail = track.value
  const slide = rail?.children[index] as HTMLElement | undefined
  if (!rail || !slide) return
  const left = slide.offsetLeft
  if (Math.abs(rail.scrollLeft - left) < 1) {
    active.value = index
    schedule()
    return
  }
  rail.scrollTo({ left, behavior: animate && !reducedMotion.value ? 'smooth' : 'auto' })
  schedule()
}

function syncScroll() {
  const rail = track.value
  if (!rail) return
  const first = rail.children[0] as HTMLElement | undefined
  const second = rail.children[1] as HTMLElement | undefined
  const step = first && second ? second.offsetLeft - first.offsetLeft : 0
  active.value = step ? Math.min(posters.value.length - 1, Math.round(rail.scrollLeft / step)) : 0
  schedule()
}

function endTouch() {
  touching.value = false
  schedule()
}

function updateMotion() {
  reducedMotion.value = motion.matches
  schedule()
}

watch(() => posters.value.map(poster => poster.id).join(','), async () => {
  active.value = 0
  await nextTick()
  if (track.value) track.value.scrollLeft = 0
  schedule()
})

watch(track, (element, previous) => {
  if (previous) observer?.unobserve(previous)
  inView.value = !observer && !!element
  if (element) observer?.observe(element)
  schedule()
})

onMounted(() => {
  if (typeof IntersectionObserver !== 'undefined') {
    observer = new IntersectionObserver(([entry]) => {
      inView.value = entry.isIntersecting
      schedule()
    }, { threshold: 0.25 })
    if (track.value) observer.observe(track.value)
  } else {
    inView.value = !!track.value
  }
  document.addEventListener('visibilitychange', schedule)
  motion.addEventListener?.('change', updateMotion)
  schedule()
})
onBeforeUnmount(() => {
  clearTimeout(timer)
  observer?.disconnect()
  document.removeEventListener('visibilitychange', schedule)
  motion.removeEventListener?.('change', updateMotion)
})
</script>

<template>
  <section v-if="posters.length" class="activities" aria-label="店内活动">
    <div class="activity-heading">
      <h3>店内活动</h3>
      <button v-if="posters.length > 1 && !reducedMotion" type="button" class="autoplay" @click="paused = !paused; schedule()">
        {{ paused ? '继续轮播' : '暂停轮播' }}
      </button>
    </div>
    <div
      ref="track"
      class="poster-track"
      :class="{ multiple: posters.length > 1 }"
      @scroll.passive="syncScroll"
      @touchstart.passive="touching = true; schedule()"
      @touchend.passive="endTouch"
      @touchcancel.passive="endTouch"
    >
      <div v-for="(poster, index) in posters" :key="poster.id" class="poster">
        <img :src="poster.imageUrl" :alt="poster.title || '店内活动海报 ' + (index + 1)" :loading="index > 1 ? 'lazy' : 'eager'" draggable="false" />
      </div>
    </div>
    <div v-if="posters.length > 1" class="poster-pages">
      <button v-for="(poster, index) in posters" :key="poster.id" type="button" :class="{ current: active === index }"
        :aria-current="active === index ? 'true' : undefined" :aria-label="'第 ' + (index + 1) + ' 张海报'" @click="select(index)" />
    </div>
  </section>
</template>

<style scoped>
.activity-heading { display: flex; align-items: center; justify-content: space-between; margin: 16px 0 8px; gap: 12px; }
.activity-heading h3 { margin: 0; font-size: 14px; }
.autoplay { background: transparent; border: 0; color: #d5ad74; font-size: 11px; padding: 5px 0 5px 8px; }
.poster-track { position: relative; display: flex; gap: 10px; overflow-x: auto; scroll-snap-type: x mandatory; scrollbar-width: none; }
.poster-track::-webkit-scrollbar { display: none; }
.poster { flex: 0 0 100%; min-width: 0; overflow: hidden; border-radius: 12px; scroll-snap-align: start; background: #151210; }
.multiple .poster { flex-basis: calc(100% - 28px); }
.multiple::after { content: ''; flex: 0 0 18px; }
.poster img { display: block; width: 100%; aspect-ratio: 4 / 5; object-fit: contain; }
.poster-pages { display: flex; justify-content: center; flex-wrap: wrap; margin: 4px 0 0; }
.poster-pages button { display: grid; place-items: center; width: 22px; height: 24px; padding: 0; border: 0; background: transparent; }
.poster-pages button::after { content: ''; width: 6px; height: 6px; border-radius: 50%; background: #776454; }
.poster-pages .current::after { background: #d5ad74; }
</style>
