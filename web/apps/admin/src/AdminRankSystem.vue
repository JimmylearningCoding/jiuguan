<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import DateTimePicker from '@somtop/ui/src/DateTimePicker.vue'
import { cacheKey, getPageCache, setPageCache } from './pageCache'

const data = ref<any>({ currentSeason:null, nextSeason:null, templates:[] })
const which = ref<'current'|'next'>('current')
const openSection = ref<'tiers'|'rules'|'templates'|null>(null)
const tab = ref<'tiers'|'rules'>('tiers')
const items = ref<any[]>([])
const rewardModal = ref(false); const rewardTier = ref<any>(null)
const rewardForm = ref<any>({rewardType:'TICKET',itemId:null,count:1,expireDays:30})
const ruleModal = ref(false); const ruleForm = ref<any>(null)
const fileInput = ref<HTMLInputElement|null>(null); const uploadTarget = ref<any>(null)
const rules = [{key:'attendanceBonuses',label:'连续参赛',unit:'天'},{key:'topThreeBonuses',label:'连续前三',unit:'场'},{key:'absenceDeductions',label:'连续缺席扣分',unit:'天'}]
const msg = ref(''); const err = ref(''); const saving = ref(false)
const season = computed(() => which.value==='current' ? data.value.currentSeason : data.value.nextSeason)
const templates = computed(() => data.value.templates || [])
const itemOptions = computed(() => items.value.map(i=>({value:i.id,label:`${i.name}（${i.itemType}）`})))
const scoreSummary = (r:any) => (r.placementScores||[]).map((x:any)=>x.score).join('/')
const templateEnabled = (id:any) => templates.value.find((t:any)=>Number(t.id)===Number(id))?.enabled
function toggleSection(key:'tiers'|'rules'|'templates'){ openSection.value=openSection.value===key?null:key }
function arrangeDisable(){ msg.value='当前版本固定段位模式；安排停用/模式切换将在生产版接入' }
const templateName = (id:any) => templates.value.find((t:any)=>Number(t.id)===Number(id))?.name || `#${id}`
const RANK_CACHE='rank-system'
type RankCache={data:any;items:any[]}
const rankDirty=ref(false); let rankHydrating=false
function clone(v:any){ return JSON.parse(JSON.stringify(v)) }
function readRankCache(){ const c=getPageCache<RankCache>(cacheKey(RANK_CACHE)); if(!c?.data) return false; rankHydrating=true; data.value=clone(c.data); items.value=clone(c.items||[]); rankDirty.value=false; nextTick(()=>{rankHydrating=false}); return true }
function writeRankCache(){ if(!data.value) return; setPageCache(cacheKey(RANK_CACHE),{data:clone(data.value),items:clone(items.value)} as RankCache) }
function applyRankData(v:any){ rankHydrating=true; data.value=v; rankDirty.value=false; nextTick(()=>{rankHydrating=false}); writeRankCache() }
watch(data,()=>{ if(!rankHydrating) rankDirty.value=true },{deep:true})

async function load(background=false){
  err.value=''
  try {
    const r=await http.get<ApiResult<any>>('/v1/rank/system'); if(r.code!==0) throw new Error(r.message)
    if(background && rankDirty.value) return
    applyRankData(r.data)
    try { const c=await http.get<ApiResult<any>>('/v1/catalog'); items.value=c.code===0?c.data.items||[]:[] } catch { items.value=[] }
    writeRankCache()
  } catch(e){ err.value=e instanceof Error?e.message:'加载失败' }
}
const itemName=(id:any)=>items.value.find(i=>Number(i.id)===Number(id))?.name || (id?`#${id}`:'未选择')
function openReward(t:any){ rewardTier.value=t; rewardForm.value={rewardType:'TICKET',itemId:itemOptions.value[0]?.value||null,count:1,expireDays:30}; rewardModal.value=true }
function saveReward(){ if(!rewardTier.value) return; rewardTier.value.rewards=rewardTier.value.rewards||[]; rewardTier.value.rewards.push({...rewardForm.value,count:Number(rewardForm.value.count)||1,expireDays:Number(rewardForm.value.expireDays)||0}); rewardModal.value=false }
function configureRank(templateId:any){ window.dispatchEvent(new CustomEvent('somtop:open-battle-template',{detail:{id:templateId,tab:'rewards',from:'rank'}})) }
function openRule(r:any){ ruleForm.value=r; ruleModal.value=true }
function saveRule(){ ruleModal.value=false }
function addBonus(key:string){ const arr=season.value[key]||[]; arr.push({count:1,score:1}); season.value[key]=arr }
function removeBonus(key:string,i:number){ season.value[key].splice(i,1) }
function uploadTier(t:any,field:string){ uploadTarget.value={tier:t,field}; fileInput.value?.click() }
async function onFile(e:Event){ const f=(e.target as HTMLInputElement).files?.[0]; if(!f||!uploadTarget.value)return; const fd=new FormData(); fd.append('file',f); try { const token=sessionStorage.getItem('somtop.accessToken')||''; const res=await fetch('/api/v1/files',{method:'POST',headers:{Authorization:`Bearer ${token}`},body:fd}); const j=await res.json(); if(j.code!==0) throw new Error(j.message); uploadTarget.value.tier[uploadTarget.value.field]=j.data.url; msg.value='图片已上传' } catch(e){ err.value=e instanceof Error?e.message:'上传失败' } ;(e.target as HTMLInputElement).value='' }
function addTier(){ if(!season.value) return; season.value.tiers=season.value.tiers||[]; season.value.tiers.push({tierCode:'tier-'+Date.now(),name:'新段位',iconUrl:'',avatarFrameUrl:'',thresholdScore:0,rebuyExtraChips:0,rewards:[],sort:season.value.tiers.length+1}) }
function removeTier(i:number){ season.value.tiers.splice(i,1) }
function addReward(t:any){ t.rewards=t.rewards||[]; t.rewards.push({rewardType:'TICKET',itemId:itemOptions.value[0]?.value||null,count:1,expireDays:30}) }
function removeReward(t:any,i:number){ t.rewards.splice(i,1) }
function placement(r:any, rank:number){ r.placementScores=r.placementScores||[]; let x=r.placementScores.find((v:any)=>Number(v.rank)===rank); if(!x){ x={rank,score:0}; r.placementScores.push(x) } return x }
function addRule(templateId:any){ if(!season.value) return; season.value.templateRules=season.value.templateRules||[]; season.value.templateRules.push({templateId,streakEnabled:true,participationScore:0,rebuyScore:0,firstWinTopN:3,firstWinScore:0,placementScores:[1,2,3].map(rank=>({rank,score:0}))}) }
async function save(){
  if(!season.value) return
  const s=JSON.parse(JSON.stringify(season.value))
  s.seasonName=s.seasonName||'赛季'; s.startAt=s.startAt?String(s.startAt).replace('T',' '):null; s.endAt=s.endAt?String(s.endAt).replace('T',' '):null
  saving.value=true; err.value=''
  try { const r=await http.put<ApiResult<any>>('/v1/rank/system',{season:s}); if(r.code!==0) throw new Error(r.message); applyRankData(r.data); msg.value='段位配置已保存' } catch(e){ err.value=e instanceof Error?e.message:'保存失败' } finally { saving.value=false }
}
async function importDefaults(){
  if(!season.value?.id) return
  if(!window.confirm('导入后将替换当前赛季全部段位，原有礼包/复活筹码会清空，是否继续？')) return
  try { const r=await http.post<ApiResult<any>>(`/v1/rank/system/import-defaults?seasonId=${season.value.id}`); if(r.code!==0) throw new Error(r.message); applyRankData(r.data); msg.value='默认段位已导入' } catch(e){ err.value=e instanceof Error?e.message:'导入失败' }
}
async function syncNext(){
  try { const r=await http.post<ApiResult<any>>('/v1/rank/system/sync-next'); if(r.code!==0) throw new Error(r.message); applyRankData(r.data); msg.value='已同步到下个赛季' } catch(e){ err.value=e instanceof Error?e.message:'同步失败' }
}
onMounted(async()=>{ const cached=readRankCache(); if(cached) load(true); else await load() })
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><div><h2>段位系统</h2><span class="st-tiny">配置门店赛季、段位礼包和比赛段位积分</span></div><div class="st-inline"><button class="st-btn ghost sm" @click="arrangeDisable">安排停用</button><button class="st-btn primary" :disabled="saving" @click="save">{{ saving?'保存中…':'保存配置' }}</button></div></div>
      <div class="mode-line"><span class="dot"></span><b>正在使用段位模式</b><span class="st-tiny">暂无待执行的模式切换</span><span class="st-spacer"/><span class="st-tiny">最近维护 —</span></div>
      <div class="season-tabs"><button :class="{on:which==='current'}" @click="which='current'">当前赛季</button><button :class="{on:which==='next'}" @click="which='next'">下个赛季</button></div>
      <template v-if="season">
        <div class="season-block"><div class="block-title"><h3>赛季设置</h3><span class="st-tiny">每天中午 12:00 作为营业日分界</span></div><div class="season-form"><div class="form-row"><label>赛季名称</label><input v-model="season.seasonName" class="st-input"/></div><div class="form-row"><label>开始日期</label><DateTimePicker v-model="season.startAt" mode="date" placeholder="选择开始日期"/></div><div class="form-row"><label>结束日期</label><DateTimePicker v-model="season.endAt" mode="date" placeholder="选择结束日期"/></div></div></div>

        <div class="acc" :class="{open:openSection==='tiers'}"><div class="acc-head" @click="toggleSection('tiers')"><span class="chev">{{ openSection==='tiers'?'⌄':'›' }}</span><div class="acc-title"><b>段位与礼包</b><span>礼包可留空，可组合酒水券、酒卡和道具</span></div><div class="acc-actions" @click.stop><button class="st-btn ghost sm" @click="importDefaults">导入默认段位信息</button><button class="st-btn ghost sm" @click="syncNext">同步到下个赛季</button></div></div>
          <div v-if="openSection==='tiers'" class="acc-body"><div class="st-table-wrap"><table class="st-table"><thead><tr><th>序号</th><th>段位图标</th><th>头像框</th><th>段位名称</th><th>累计积分</th><th>复活额外筹码</th><th>礼包内容（类型 / 具体内容 / 数量 / 有效天数）</th><th>操作</th></tr></thead><tbody>
            <tr v-for="(t,i) in season.tiers" :key="t.tierCode||i"><td>{{ i+1 }}</td><td><div class="img-field"><img v-if="t.iconUrl" :src="t.iconUrl" alt=""/><span v-else class="img-empty">无</span><button class="st-btn ghost xs" @click="uploadTier(t,'iconUrl')">上传</button></div></td><td><div class="img-field"><img v-if="t.avatarFrameUrl" :src="t.avatarFrameUrl" alt=""/><span v-else class="img-empty">无</span><button class="st-btn ghost xs" @click="uploadTier(t,'avatarFrameUrl')">上传</button></div></td><td><input v-model="t.name" class="st-input name"/></td><td><input v-model.number="t.thresholdScore" type="number" class="st-input mini"/></td><td><input v-model.number="t.rebuyExtraChips" type="number" class="st-input mini"/></td><td class="rewards-cell"><div class="reward-summary" v-for="(r,j) in t.rewards" :key="j"><span class="chip">{{ r.rewardType==='TICKET'?'酒水券':r.rewardType==='DRINK_CARD'?'酒卡':'实物' }} · {{ itemName(r.itemId) }} × {{ r.count }}<em v-if="r.expireDays"> · {{ r.expireDays }}天</em></span><button class="st-btn link danger-text" @click="removeReward(t,j)">删除</button></div><div v-if="!t.rewards?.length" class="st-tiny">不发礼包</div><button class="st-btn ghost xs" @click="openReward(t)">+ 添加奖励</button></td><td><button class="st-btn link danger-text" @click="removeTier(i)">删除段位</button></td></tr>
          </tbody></table><div v-if="!season.tiers?.length" class="st-empty" style="margin:10px">暂无段位，点击“导入默认段位信息”或增加段位</div></div><button class="st-btn ghost sm" style="margin-top:8px" @click="addTier">+ 增加段位</button></div>
        </div>

        <div class="acc" :class="{open:openSection==='rules'}"><div class="acc-head" @click="toggleSection('rules')"><span class="chev">{{ openSection==='rules'?'⌄':'›' }}</span><div class="acc-title"><b>门店连续规则</b><span>这些规则不区分比赛模板</span></div><div class="acc-actions" @click.stop><button class="st-btn ghost sm" @click="syncNext">同步到下个赛季</button></div></div>
          <div v-if="openSection==='rules'" class="acc-body"><div class="rule-grid"><div v-for="rd in rules" :key="rd.key" class="rule-card"><div class="rule-head"><b>{{ rd.label }}</b><button class="st-btn ghost xs" @click="addBonus(rd.key)">+ 增加档位</button></div><div v-for="(b,i) in (season[rd.key]||[])" :key="i" class="rule-row"><span>连续</span><input v-model.number="b.count" type="number" min="1" class="st-input xs"/><span>{{ rd.unit }}</span><span>→</span><input v-model.number="b.score" type="number" class="st-input xs"/><span>分</span><button class="st-btn link danger-text" @click="removeBonus(rd.key,i)">删除</button></div><div v-if="!season[rd.key]?.length" class="st-tiny">暂未配置</div></div></div></div>
        </div>

        <div class="acc" :class="{open:openSection==='templates'}"><div class="acc-head" @click="toggleSection('templates')"><span class="chev">{{ openSection==='templates'?'⌄':'›' }}</span><div class="acc-title"><b>比赛模板积分</b><span>上桌、Rebuy、名次、每日首胜和连胜累计按模板分别配置</span></div><div class="acc-actions" @click.stop><button class="st-btn ghost sm" @click="syncNext">同步到下个赛季</button></div></div>
          <div v-if="openSection==='templates'" class="acc-body"><div class="template-rule-list"><div v-for="r in (season.templateRules||[])" :key="r.templateId" class="template-rule" :class="{disabled:templateEnabled(r.templateId)===false}"><div class="template-head"><div><b>{{ templateName(r.templateId) }}</b><label class="st-tiny"><input v-model="r.streakEnabled" type="checkbox"/> 参与连胜累计</label></div><button class="st-btn ghost sm" @click="configureRank(r.templateId)">配置名次奖励</button></div><div class="template-fields"><label>上桌分<input v-model.number="r.participationScore" type="number" class="st-input xs"/></label><label>每次 Rebuy<input v-model.number="r.rebuyScore" type="number" class="st-input xs"/></label><label>每日首胜分（前三名）<input v-model.number="r.firstWinScore" type="number" class="st-input xs"/></label><label>第 1 名分<input v-model.number="placement(r,1).score" type="number" class="st-input xs"/></label><label>第 2 名分<input v-model.number="placement(r,2).score" type="number" class="st-input xs"/></label><label>第 3 名分<input v-model.number="placement(r,3).score" type="number" class="st-input xs"/></label></div><div v-if="templateEnabled(r.templateId)===false" class="disabled-note">模板已停用：原段位配置已保留，重新启用模板后可继续编辑</div></div></div><div v-if="!season.templateRules?.length" class="st-empty">暂无模板积分规则</div><button class="st-btn ghost sm" style="margin-top:8px" @click="addRule(templates[0]?.id)">+ 增加模板规则</button></div>
        </div>
      </template>
      <div v-else class="st-empty">尚未配置赛季</div>
    </div>

    <input ref="fileInput" type="file" accept="image/png,image/jpeg,image/webp" style="display:none" @change="onFile"/>
    <div v-if="rewardModal" class="st-modal-bg" @click.self="rewardModal=false"><div class="st-modal small"><div class="st-panel-head"><h2>添加段位奖励</h2><button class="st-btn ghost sm" @click="rewardModal=false">关闭</button></div><div class="form-row"><label>奖励类型</label><select v-model="rewardForm.rewardType" class="st-select"><option value="TICKET">酒水券</option><option value="DRINK_CARD">酒卡</option><option value="PHYSICAL">实物</option></select></div><div class="form-row"><label>奖励内容</label><select v-model.number="rewardForm.itemId" class="st-select"><option v-for="o in itemOptions" :key="o.value" :value="o.value">{{ o.label }}</option></select></div><div class="form-grid"><div class="form-row"><label>数量</label><input v-model.number="rewardForm.count" type="number" min="1" class="st-input"/></div><div class="form-row"><label>有效天数</label><input v-model.number="rewardForm.expireDays" type="number" min="0" class="st-input"/></div></div><button class="st-btn primary" style="width:100%" @click="saveReward">添加</button></div></div>
    <div v-if="ruleModal" class="st-modal-bg" @click.self="ruleModal=false"><div class="st-modal"><div class="st-panel-head"><h2>{{ templateName(ruleForm?.templateId) }} · 名次奖励</h2><button class="st-btn ghost sm" @click="ruleModal=false">关闭</button></div><div class="form-grid"><div class="form-row"><label>上桌分</label><input v-model.number="ruleForm.participationScore" type="number" class="st-input"/></div><div class="form-row"><label>Rebuy 分</label><input v-model.number="ruleForm.rebuyScore" type="number" class="st-input"/></div></div><div class="form-grid"><div class="form-row"><label>首胜名次</label><input v-model.number="ruleForm.firstWinTopN" type="number" class="st-input"/></div><div class="form-row"><label>首胜分</label><input v-model.number="ruleForm.firstWinScore" type="number" class="st-input"/></div></div><div class="form-row"><label>名次积分</label><div class="st-inline"><label class="st-tiny">第1名</label><input v-model.number="placement(ruleForm,1).score" type="number" class="st-input xs"/><label class="st-tiny">第2名</label><input v-model.number="placement(ruleForm,2).score" type="number" class="st-input xs"/><label class="st-tiny">第3名</label><input v-model.number="placement(ruleForm,3).score" type="number" class="st-input xs"/></div></div><label class="st-tiny"><input v-model="ruleForm.streakEnabled" type="checkbox"/> 启用连胜累计</label><button class="st-btn primary" style="width:100%;margin-top:12px" @click="saveRule">确定</button></div></div>
  </div>
</template>

<style scoped>
.mode-line{display:flex;gap:8px;align-items:center;margin:10px 0 14px;font-size:11px;color:var(--st-muted)}.mode-line b{color:var(--st-text);font-weight:500}.dot{width:7px;height:7px;border-radius:50%;background:#45b96b;box-shadow:0 0 0 3px #45b96b22}.st-spacer{flex:1}.season-tabs{display:flex;gap:0;border-bottom:1px solid var(--st-border);margin-bottom:0}.season-tabs button{border:0;background:transparent;color:var(--st-muted);padding:11px 28px;border-bottom:2px solid transparent;font-size:13px}.season-tabs button.on{color:var(--st-text);border-bottom-color:var(--st-accent);background:#120d0d}.season-block{padding:14px 0;border-bottom:1px solid var(--st-border)}.block-title h3,.acc-title b{margin:0;font-size:14px}.block-title{display:flex;gap:10px;align-items:baseline;margin-bottom:9px}.season-form{display:grid;grid-template-columns:1.2fr 1fr 1fr;gap:10px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.acc{border-bottom:1px solid var(--st-border)}.acc-head{display:flex;align-items:center;gap:10px;padding:15px 2px;cursor:pointer}.acc-head:hover{background:#0e0e0e}.chev{width:18px;color:var(--st-muted);font-size:17px;flex:none}.acc-title{flex:1}.acc-title b{display:block;margin-bottom:3px}.acc-title span{display:block;font-size:10px;color:var(--st-muted)}.acc-actions{display:flex;gap:6px}.acc-body{padding:0 0 16px 28px}.img-field{display:flex;flex-direction:column;align-items:center;gap:3px}.img-field img{width:34px;height:34px;object-fit:cover;border-radius:4px;border:1px solid var(--st-border)}.img-empty{width:34px;height:34px;display:grid;place-items:center;border:1px dashed var(--st-border);border-radius:4px;color:var(--st-muted-2);font-size:9px}.st-btn.xs{padding:2px 5px;font-size:9px}.st-input.mini{width:82px}.st-input.name{width:130px}.st-input.xs{width:58px;padding:4px}.rewards-cell{min-width:300px}.reward-summary{display:flex;gap:4px;align-items:center;margin-bottom:3px}.chip{font-size:9px;background:#1a1712;border:1px solid #3a3024;border-radius:3px;padding:2px 5px;color:#d8c8aa;max-width:220px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.chip em{font-style:normal;color:#8d8175}.rule-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:8px}.rule-card{border:1px solid var(--st-border);border-radius:6px;padding:10px;background:#0d0d0d}.rule-head{display:flex;justify-content:space-between;align-items:center;margin-bottom:7px}.rule-head b{font-size:12px}.rule-row{display:flex;gap:5px;align-items:center;font-size:10px;color:var(--st-muted);margin-bottom:5px}.template-rule-list{display:flex;flex-direction:column;gap:7px}.template-rule{border:1px solid var(--st-border);border-radius:6px;padding:10px;background:#0d0d0d}.template-rule.disabled{opacity:.55}.template-head{display:flex;justify-content:space-between;align-items:center;margin-bottom:8px}.template-head b{font-size:13px;margin-right:12px}.template-fields{display:grid;grid-template-columns:repeat(6,1fr);gap:6px}.template-fields label{font-size:9px;color:var(--st-muted);display:flex;flex-direction:column;gap:3px}.template-fields .st-input{width:100%}.disabled-note{font-size:10px;color:var(--st-gold,#c9aa6e);margin-top:6px}.danger-text{color:#f08a8f!important}.st-modal-bg{position:fixed;inset:0;background:#000000d9;z-index:90;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(620px,100%);max-height:90vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.st-modal.small{width:min(440px,100%)}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}@media(max-width:900px){.season-form{grid-template-columns:1fr}.rule-grid{grid-template-columns:1fr}.template-fields{grid-template-columns:1fr 1fr}.acc-actions{flex-direction:column}.acc-head{align-items:flex-start}.acc-body{padding-left:0}}
</style>
