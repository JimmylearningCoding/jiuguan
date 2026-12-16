<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import DateTimePicker from '@somtop/ui/src/DateTimePicker.vue'
import { cacheKey, getPageCache, setPageCache } from './pageCache'
const props = defineProps<{ permissions?: string[] }>()
const canReorderNotices = computed(() => { const p=props.permissions || []; return p.includes('store:update') || p.includes('*:*:*') })
const rows = ref<any[]>([])
const modal = ref(false)
const editing = ref<any>(null)
const err = ref(''); const msg = ref(''); const loading = ref(false); const moveModal = ref<any>(null); const moveSaving = ref(false); const moveErr = ref('')
const form = ref<any>({ title:'', type:1, expireTime:'', content:'', content2:'', url:'', remark:'', imgUrl:'', status:0 })
const fileInput = ref<HTMLInputElement | null>(null)
const NOTICES_CACHE='notices'
type NoticesCache={rows:any[]}
function readNoticesCache(){ const c=getPageCache<NoticesCache>(cacheKey(NOTICES_CACHE)); if(!c) return false; rows.value=c.rows||[]; return true }
function writeNoticesCache(){ setPageCache(cacheKey(NOTICES_CACHE),{rows:rows.value} as NoticesCache) }
const preview = ref<any | null>(null)
const previewIsDraft = ref(false)
const previewCloseButton = ref<HTMLButtonElement | null>(null)
let previewTrigger: HTMLElement | null = null
function showPreview(notice:any, draft:boolean, event:MouseEvent){
  previewTrigger = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  preview.value = {...notice}
  previewIsDraft.value = draft
  nextTick(()=>previewCloseButton.value?.focus())
}
function closePreview(){
  preview.value = null
  nextTick(()=>previewTrigger?.focus())
}
function previewStatus(notice:any){
  if(previewIsDraft.value) return '未保存预览'
  if(Number(notice.status)!==0) return '未生效'
  if(notice.expireTime && new Date(String(notice.expireTime).replace(' ','T')).getTime() < Date.now()) return '已过期'
  return '生效中'
}
async function load() {
  loading.value=true; err.value=''
  try { const r=await http.get<ApiResult<any[]>>('/v1/notices'); if(r.code!==0) throw new Error(r.message); rows.value=r.data||[]; writeNoticesCache() }
  catch(e){ err.value=e instanceof Error?e.message:'加载失败' } finally { loading.value=false }
}
function open(n?:any) {
  editing.value=n||null
  form.value = n ? { title:n.title,type:Number(n.type)||0,expireTime:n.expireTime?String(n.expireTime).replace('T',' ').slice(0,19):'',content:n.content||n.body||'',content2:n.content2||n.body2||'',url:n.url||n.externalUrl||'',remark:n.remark||'',imgUrl:n.imgUrl||n.imageUrl||'',status:Number(n.status)||0 } : { title:'',type:1,expireTime:'',content:'',content2:'',url:'',remark:'',imgUrl:'',status:0 }
  modal.value=true
}
async function save() {
  if(!form.value.title.trim()){err.value='请输入标题';return}
  const expireTime = form.value.expireTime || null
  const body:any={...form.value, expireTime}
  try { const r = editing.value ? await http.put<ApiResult<any>>(`/v1/notices/${editing.value.id}`,body) : await http.post<ApiResult<any>>('/v1/notices',body); if(r.code!==0) throw new Error(r.message); modal.value=false; msg.value=editing.value?'公告已更新':'公告已创建'; await load() } catch(e){ err.value=e instanceof Error?e.message:'保存失败' }
}
async function remove(n:any) { if(!window.confirm(`确认删除「${n.title}」？`)) return; try { const r=await http.delete<ApiResult<any>>(`/v1/notices/${n.id}`); if(r.code!==0) throw new Error(r.message); msg.value='公告已删除'; await load() } catch(e){ err.value=e instanceof Error?e.message:'删除失败' } }
async function toggle(n:any) {
  try { const body={ ...n, status: Number(n.status)===0?1:0 }; const r=await http.put<ApiResult<any>>(`/v1/notices/${n.id}`,body); if(r.code!==0) throw new Error(r.message); await load() } catch(e){ err.value=e instanceof Error?e.message:'更新失败' }
}
function chooseImage(){ fileInput.value?.click() }
async function onFile(e:Event){ const f=(e.target as HTMLInputElement).files?.[0]; if(!f) return; const fd=new FormData(); fd.append('file',f); try { const token=sessionStorage.getItem('somtop.accessToken')||''; const res=await fetch('/api/v1/files',{method:'POST',headers:{Authorization:`Bearer ${token}`},body:fd}); const j=await res.json(); if(j.code!==0) throw new Error(j.message); form.value.imgUrl=j.data.url; msg.value='图片已上传' } catch(e){ err.value=e instanceof Error?e.message:'上传失败' } ;(e.target as HTMLInputElement).value='' }
function setExpire(days: number | null) {
  if (days === null) { form.value.expireTime = ''; return }
  const d = new Date(); d.setDate(d.getDate() + days); d.setHours(23,59,59,0)
  const pad=(n:number)=>String(n).padStart(2,'0')
  form.value.expireTime = `${d.getFullYear()}-${pad(d.getMonth()+1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}
function typeLabel(t:any){ return Number(t)===1?'活动角标':'普通公告' }
function fmt(s:any){ return s?String(s).replace('T',' ').slice(0,19):'—' }
function moveLabel(direction:string){ return direction==='UP' ? '上移' : '下移' }
function askMove(n:any, direction:'UP'|'DOWN') {
  if(!canReorderNotices.value) return
  const index=rows.value.findIndex(r=>Number(r.id)===Number(n.id))
  const target=index + (direction==='UP' ? -1 : 1)
  if(index<0 || target<0 || target>=rows.value.length) return
  moveErr.value=''
  moveModal.value={ notice:n, direction, neighbor:rows.value[target], fromPosition:index+1, toPosition:target+1 }
}
function closeMoveModal(){ if(moveSaving.value) return; moveModal.value=null; moveErr.value='' }
async function confirmMove(){
  const m=moveModal.value
  if(!m || moveSaving.value) return
  moveSaving.value=true; moveErr.value=''
  try {
    const r=await http.patch<ApiResult<any>>(`/v1/notices/${m.notice.id}/move`,{direction:m.direction})
    if(r.code!==0) throw new Error(r.message)
    const dir=moveLabel(m.direction)
    moveModal.value=null; msg.value=`公告已${dir}`; await load()
  } catch(e){ moveErr.value=e instanceof Error?e.message:'排序调整失败' }
  finally { moveSaving.value=false }
}
onMounted(async()=>{ const cached=readNoticesCache(); if(cached) load(); else await load() })
</script>

<template>
  <div>
    <input ref="fileInput" type="file" accept="image/png,image/jpeg,image/webp" style="display:none" @change="onFile" />
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><div><h2>公告 / 活动</h2><span class="st-tiny">使用上下按钮调整展示顺序；仅店长及以上可操作</span></div><div class="st-inline"><button class="st-btn ghost sm" @click="load">刷新</button><button class="st-btn primary sm" @click="open()">+ 新增活动</button></div></div>
      <div class="st-table-wrap"><table class="st-table"><thead><tr><th>序号</th><th>配图</th><th>标题</th><th>类型</th><th>排序</th><th>生效</th><th>创建时间</th><th>过期时间</th><th>外部 URL</th><th>备注</th><th>操作</th></tr></thead><tbody>
        <tr v-for="(n,i) in rows" :key="n.id"><td>{{ (i+1) }}</td><td><div class="notice-img"><img v-if="n.imgUrl" :src="n.imgUrl" alt="" /><span v-else>—</span></div></td><td><b>{{ n.title }}</b><div class="st-tiny">{{ (n.content || '').slice(0,40) }}</div></td><td>{{ typeLabel(n.type) }}</td><td><div v-if="canReorderNotices" class="notice-sort-actions"><button type="button" class="st-btn ghost sm" :disabled="i===0 || moveSaving" title="上移" aria-label="上移公告" @click="askMove(n,'UP')">↑</button><button type="button" class="st-btn ghost sm" :disabled="i===rows.length-1 || moveSaving" title="下移" aria-label="下移公告" @click="askMove(n,'DOWN')">↓</button></div><span v-else class="st-tiny">{{ n.sort }}</span></td><td><button class="switch" :class="{on:Number(n.status)===0}" @click="toggle(n)"><i></i></button><span class="st-tiny">{{ Number(n.status)===0?'生效':'停用' }}</span></td><td>{{ fmt(n.createdAt) }}</td><td>{{ fmt(n.expireTime) }}</td><td>{{ n.url || '—' }}</td><td>{{ n.remark || '—' }}</td><td><button class="st-btn link" @click="showPreview(n,false,$event)">预览</button><button class="st-btn link" @click="open(n)">修改</button><button class="st-btn link danger-text" @click="remove(n)">删除</button></td></tr>
      </tbody></table><div v-if="!rows.length" class="st-empty" style="margin:12px">No Data</div></div>
      <div class="st-pagination"><span>Total {{ rows.length }}</span><span>20/page</span></div>
    </div>

    <div v-if="modal" class="st-modal-bg" @click.self="modal=false"><div class="st-modal"><div class="st-panel-head"><h2>{{ editing?'修改公告':'新增公告' }}</h2><button class="st-btn ghost sm" @click="modal=false">关闭</button></div>
      <div class="required-note"><span class="required-star" aria-hidden="true">*</span> 为必填项，当前仅标题必填</div>
      <div class="form-row"><label>标题 <span class="required-star" aria-hidden="true">*</span></label><input v-model="form.title" class="st-input" maxlength="80" required aria-required="true" aria-label="标题（必填）" /></div>
      <div class="form-row"><label>公告类型</label><select v-model.number="form.type" class="st-select"><option :value="0">普通公告</option><option :value="1">活动角标</option></select><div class="field-note">普通公告：日常通知；活动角标：活动类标识，顾客端以金色标签展示。新建公告默认排在列表最后，可在列表中使用上/下按钮调整顺序。</div></div>
      <div class="form-row"><label>过期时间</label><DateTimePicker v-model="form.expireTime" mode="datetime" placeholder="不填则长期有效" /><div class="st-inline" style="margin-top:5px"><button type="button" class="st-btn ghost sm" @click="setExpire(0)">今天 23:59</button><button type="button" class="st-btn ghost sm" @click="setExpire(7)">7 天后</button><button type="button" class="st-btn ghost sm" @click="setExpire(null)">长期有效</button><span class="st-tiny">不填则长期有效</span></div></div>
      <div class="form-row"><label>正文 1</label><textarea v-model="form.content" class="st-input" rows="3" style="height:70px;padding:8px;width:100%" /><div class="field-note">顾客端首页“店内活动”展示的第一段正文。</div></div>
      <div class="form-row"><label>正文 2</label><textarea v-model="form.content2" class="st-input" rows="2" style="height:52px;padding:8px;width:100%" /><div class="field-note">顾客端点击公告后，正文 2 会作为第二段显示。</div></div>
      <div class="form-grid"><div class="form-row"><label>外部 URL</label><input v-model="form.url" class="st-input" /><div class="field-note">仅支持 http/https 链接；顾客端公告详情会显示“打开外部链接”。</div></div><div class="form-row"><label>备注</label><input v-model="form.remark" class="st-input" /></div></div>
      <div class="form-row"><label>图片 URL</label><div class="st-inline"><input v-model="form.imgUrl" class="st-input" placeholder="图片 URL 或相对路径" /><button class="st-btn ghost sm" @click="chooseImage">上传</button></div><div class="field-note">顾客端打开公告详情时会显示此图片。</div><div v-if="form.imgUrl" class="preview"><img :src="form.imgUrl" alt="" /></div></div>
      <div class="st-inline" style="margin:10px 0"><label class="st-tiny"><input v-model.number="form.status" type="checkbox" :true-value="0" :false-value="1" /> 生效</label></div>
      <div class="notice-actions"><button type="button" class="st-btn ghost" @click="showPreview(form,true,$event)">预览当前内容</button><button class="st-btn primary" @click="save">保存</button></div>
    </div></div>
    <div v-if="preview" class="notice-preview-bg" @click.self="closePreview" @keydown.esc="closePreview">
      <div class="notice-preview-modal" role="dialog" aria-modal="true" aria-labelledby="notice-preview-title">
        <div class="st-panel-head"><div><h2 id="notice-preview-title">公告预览</h2><span class="st-tiny">{{ previewStatus(preview) }}</span></div><button ref="previewCloseButton" type="button" class="st-btn ghost sm" @click="closePreview">关闭</button></div>
        <article class="notice-preview-card">
          <div class="notice-preview-meta"><span class="st-tag">{{ typeLabel(preview.type) }}</span><span v-if="preview.expireTime" class="st-tiny">过期时间：{{ fmt(preview.expireTime) }}</span></div>
          <img v-if="preview.imgUrl || preview.imageUrl" class="notice-preview-image" :src="preview.imgUrl || preview.imageUrl" alt="公告配图" />
          <h3>{{ preview.title || '未填写标题' }}</h3>
          <p v-if="preview.content || preview.body" class="notice-preview-copy">{{ preview.content || preview.body }}</p>
          <p v-if="preview.content2 || preview.body2" class="notice-preview-copy">{{ preview.content2 || preview.body2 }}</p>
          <p v-if="!preview.content && !preview.body && !preview.content2 && !preview.body2" class="st-tiny">暂无正文</p>
          <div v-if="preview.url || preview.externalUrl" class="notice-preview-link">外部链接：{{ preview.url || preview.externalUrl }}</div>
        </article>
      </div>
    </div>
    <div v-if="moveModal" class="st-modal-bg" @click.self="closeMoveModal">
      <div class="st-modal notice-move-modal">
        <div class="st-panel-head"><h2>确认调整公告排序</h2><button class="st-btn ghost sm" :disabled="moveSaving" @click="closeMoveModal">关闭</button></div>
        <div class="notice-move-card"><b>「{{ moveModal.notice.title }}」</b><span class="st-tiny">当前第 {{ moveModal.fromPosition }} 位</span></div>
        <p class="notice-move-copy">确认将「{{ moveModal.notice.title }}」{{ moveLabel(moveModal.direction) }}到第 {{ moveModal.toPosition }} 位吗？</p>
        <p class="notice-move-copy">调整后它会排在「{{ moveModal.neighbor.title }}」{{ moveModal.direction==='UP' ? '之前' : '之后' }}，并立即影响顾客端“店内活动”的展示顺序。</p>
        <p v-if="moveErr" class="st-notice red" role="alert" style="margin:8px 0">{{ moveErr }}</p>
        <div class="st-inline" style="justify-content:flex-end;margin-top:12px"><button class="st-btn ghost" :disabled="moveSaving" @click="closeMoveModal">取消</button><button class="st-btn primary" :disabled="moveSaving" @click="confirmMove">{{ moveSaving ? '调整中…' : '确认' + moveLabel(moveModal.direction) }}</button></div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.notice-img{width:54px;height:38px;border:1px solid var(--st-border);border-radius:4px;background:#0b0b0b;display:grid;place-items:center;overflow:hidden;color:var(--st-muted-2);font-size:9px}.notice-img img{width:100%;height:100%;object-fit:cover}.switch{width:34px;height:18px;border-radius:99px;background:#2a2521;border:1px solid #3a332c;position:relative;padding:0;vertical-align:middle}.switch i{position:absolute;left:2px;top:2px;width:12px;height:12px;border-radius:50%;background:#897f73}.switch.on{background:#b52a32;border-color:#b52a32}.switch.on i{left:18px;background:#fff}.danger-text{color:#f08a8f!important}.form-row{margin-bottom:9px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.field-note{font-size:10px;line-height:1.5;color:var(--st-muted);margin-top:4px}.required-note{font-size:10px;color:var(--st-muted);margin:0 0 8px}.required-star{color:#ff5b62;font-weight:700;margin-left:2px}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}.preview{margin-top:6px}.preview img{max-height:90px;border-radius:5px;border:1px solid var(--st-border)}.st-modal-bg{position:fixed;inset:0;background:#000000d9;z-index:80;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(640px,100%);max-height:90vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}@media(max-width:700px){.form-grid{grid-template-columns:1fr}}
.notice-sort-actions{display:inline-flex;gap:4px;align-items:center}.notice-sort-actions .st-btn{min-width:28px;padding:3px 7px;font-size:12px}.notice-move-card{display:flex;justify-content:space-between;align-items:center;gap:10px;border:1px solid var(--st-border);border-radius:6px;padding:9px 10px;background:#0d0d0d}.notice-move-copy{font-size:12px;line-height:1.7;color:var(--st-text-2);margin:10px 0 0}.notice-actions{display:flex;gap:10px;margin-top:12px}.notice-actions .st-btn{flex:1}.notice-preview-bg{position:fixed;inset:0;background:#000000e6;z-index:90;display:flex;align-items:center;justify-content:center;padding:20px}.notice-preview-modal{width:min(560px,100%);max-height:90vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.notice-preview-card{margin-top:14px;padding:20px;background:#191614;border:1px solid var(--st-border);border-radius:10px}.notice-preview-meta{display:flex;align-items:center;gap:10px;flex-wrap:wrap;margin-bottom:14px}.notice-preview-image{display:block;width:100%;max-height:280px;object-fit:contain;margin-bottom:16px;border-radius:7px;background:#0b0b0b}.notice-preview-card h3{margin:0 0 14px;font-size:20px;line-height:1.4}.notice-preview-copy{white-space:pre-wrap;overflow-wrap:anywhere;line-height:1.7;margin:0 0 12px}.notice-preview-link{border-top:1px solid var(--st-border);padding-top:12px;margin-top:14px;color:var(--st-muted);overflow-wrap:anywhere}@media(max-width:700px){.notice-actions{flex-direction:column}}
</style>
