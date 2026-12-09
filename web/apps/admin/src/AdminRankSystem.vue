<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import DateTimePicker from '@somtop/ui/src/DateTimePicker.vue'

const data = ref<any>({ currentSeason:null, nextSeason:null, templates:[] })
const which = ref<'current'|'next'>('current')
const tab = ref<'tiers'|'rules'>('tiers')
const items = ref<any[]>([])
const rewardModal = ref(false); const rewardTier = ref<any>(null)
const rewardForm = ref<any>({rewardType:'TICKET',itemId:null,count:1,expireDays:30})
const ruleModal = ref(false); const ruleForm = ref<any>(null)
const fileInput = ref<HTMLInputElement|null>(null); const uploadTarget = ref<any>(null)
const rules = [{key:'attendanceBonuses',label:'连续到场奖励',unit:'次'},{key:'topThreeBonuses',label:'连续前三奖励',unit:'次'},{key:'absenceDeductions',label:'缺席扣分',unit:'次'}]
const msg = ref(''); const err = ref(''); const saving = ref(false)
const season = computed(() => which.value==='current' ? data.value.currentSeason : data.value.nextSeason)
const templates = computed(() => data.value.templates || [])
const itemOptions = computed(() => items.value.map(i=>({value:i.id,label:`${i.name}（${i.itemType}）`})))
const scoreSummary = (r:any) => (r.placementScores||[]).map((x:any)=>x.score).join('/')
const templateName = (id:any) => templates.value.find((t:any)=>Number(t.id)===Number(id))?.name || `#${id}`

async function load(){
  err.value=''
  try { const r=await http.get<ApiResult<any>>('/v1/rank/system'); if(r.code!==0) throw new Error(r.message); data.value=r.data
    try { const c=await http.get<ApiResult<any>>('/v1/catalog'); items.value=c.code===0?c.data.items||[]:[] } catch { items.value=[] }
  } catch(e){ err.value=e instanceof Error?e.message:'加载失败' }
}
const itemName=(id:any)=>items.value.find(i=>Number(i.id)===Number(id))?.name || (id?`#${id}`:'未选择')
function openReward(t:any){ rewardTier.value=t; rewardForm.value={rewardType:'TICKET',itemId:itemOptions.value[0]?.value||null,count:1,expireDays:30}; rewardModal.value=true }
function saveReward(){ if(!rewardTier.value) return; rewardTier.value.rewards=rewardTier.value.rewards||[]; rewardTier.value.rewards.push({...rewardForm.value,count:Number(rewardForm.value.count)||1,expireDays:Number(rewardForm.value.expireDays)||0}); rewardModal.value=false }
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
  try { const r=await http.put<ApiResult<any>>('/v1/rank/system',{season:s}); if(r.code!==0) throw new Error(r.message); data.value=r.data; msg.value='段位配置已保存' } catch(e){ err.value=e instanceof Error?e.message:'保存失败' } finally { saving.value=false }
}
async function importDefaults(){
  if(!season.value?.id) return
  if(!window.confirm('导入后将替换当前赛季全部段位，原有礼包/复活筹码会清空，是否继续？')) return
  try { const r=await http.post<ApiResult<any>>(`/v1/rank/system/import-defaults?seasonId=${season.value.id}`); if(r.code!==0) throw new Error(r.message); data.value=r.data; msg.value='默认段位已导入' } catch(e){ err.value=e instanceof Error?e.message:'导入失败' }
}
async function syncNext(){
  try { const r=await http.post<ApiResult<any>>('/v1/rank/system/sync-next'); if(r.code!==0) throw new Error(r.message); data.value=r.data; msg.value='已同步到下个赛季' } catch(e){ err.value=e instanceof Error?e.message:'同步失败' }
}
onMounted(load)
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><div><h2>段位系统</h2><span class="st-tiny">配置门店赛季、段位礼包和比赛段位积分</span></div><div class="st-inline"><button class="st-btn ghost sm" @click="load">刷新</button><button class="st-btn ghost sm" @click="syncNext">同步到下个赛季</button><button class="st-btn primary" :disabled="saving" @click="save">{{ saving?'保存中…':'保存配置' }}</button></div></div>
      <div class="mode-line"><span class="st-tag green">正在使用段位模式</span><span class="st-tiny">每天中午 12:00 作为营业日分界</span></div>
      <div class="tabs"><button :class="{on:which==='current'}" @click="which='current'">当前赛季 <b>{{ data.currentSeason?.seasonName || '—' }}</b></button><button :class="{on:which==='next'}" @click="which='next'">下个赛季 <b>{{ data.nextSeason?.seasonName || '—' }}</b></button></div>
      <template v-if="season">
        <div class="season-form"><div class="form-row"><label>赛季名称</label><input v-model="season.seasonName" class="st-input"/></div><div class="form-row"><label>开始日期</label><DateTimePicker v-model="season.startAt" mode="datetime" placeholder="选择开始时间"/></div><div class="form-row"><label>结束日期</label><DateTimePicker v-model="season.endAt" mode="datetime" placeholder="选择结束时间"/></div></div>
        <div class="subtabs"><button :class="{on:tab==='tiers'}" @click="tab='tiers'">段位与礼包</button><button :class="{on:tab==='rules'}" @click="tab='rules'">比赛模板积分</button><span class="st-spacer"/><button class="st-btn ghost sm" @click="importDefaults">导入默认段位信息</button></div>
        <template v-if="tab==='tiers'"><div class="st-tiny" style="margin-bottom:6px">礼包可留空，可组合酒水券、酒卡和道具</div><div class="st-table-wrap"><table class="st-table"><thead><tr><th>序号</th><th>段位图标</th><th>头像框</th><th>段位名称</th><th>累计积分</th><th>复活额外筹码</th><th>礼包内容</th><th>操作</th></tr></thead><tbody>
          <tr v-for="(t,i) in season.tiers" :key="t.tierCode||i"><td>{{ i+1 }}</td><td><div class="img-field"><img v-if="t.iconUrl" :src="t.iconUrl" alt=""/><span v-else class="img-empty">无</span><button class="st-btn ghost xs" @click="uploadTier(t,'iconUrl')">上传</button></div></td><td><div class="img-field"><img v-if="t.avatarFrameUrl" :src="t.avatarFrameUrl" alt=""/><span v-else class="img-empty">无</span><button class="st-btn ghost xs" @click="uploadTier(t,'avatarFrameUrl')">上传</button></div></td><td><input v-model="t.name" class="st-input name"/></td><td><input v-model.number="t.thresholdScore" type="number" class="st-input mini"/></td><td><input v-model.number="t.rebuyExtraChips" type="number" class="st-input mini"/></td><td class="rewards-cell"><div class="reward-summary" v-for="(r,j) in t.rewards" :key="j"><span class="chip">{{ r.rewardType==='TICKET'?'酒水券':r.rewardType==='DRINK_CARD'?'酒卡':'实物' }} · {{ itemName(r.itemId) }} × {{ r.count }}<em v-if="r.expireDays"> · {{ r.expireDays }}天</em></span><button class="st-btn link danger-text" @click="removeReward(t,j)">删除</button></div><div v-if="!t.rewards?.length" class="st-tiny">不发礼包</div><button class="st-btn ghost xs" @click="openReward(t)">+ 添加奖励</button></td><td><button class="st-btn link danger-text" @click="removeTier(i)">删除段位</button></td></tr>
        </tbody></table><div v-if="!season.tiers?.length" class="st-empty" style="margin:10px">暂无段位，点击“导入默认段位信息”或增加段位</div></div><button class="st-btn ghost sm" style="margin-top:8px" @click="addTier">+ 增加段位</button>
          <div class="section-head"><div><h3>门店连续规则</h3><span class="st-tiny">这些规则不区分比赛模板</span></div><button class="st-btn ghost sm" @click="syncNext">同步到下个赛季</button></div>
          <div class="rule-grid"><div v-for="rd in rules" :key="rd.key" class="rule-card"><div class="rule-head"><b>{{ rd.label }}</b><button class="st-btn ghost xs" @click="addBonus(rd.key)">+ 增加档位</button></div><div v-for="(b,i) in (season[rd.key]||[])" :key="i" class="rule-row"><span>连续</span><input v-model.number="b.count" type="number" min="1" class="st-input xs"/><span>{{ rd.unit }}</span><span>奖励/扣</span><input v-model.number="b.score" type="number" class="st-input xs"/><span>分</span><button class="st-btn link danger-text" @click="removeBonus(rd.key,i)">删除</button></div><div v-if="!season[rd.key]?.length" class="st-tiny">暂未配置</div></div></div>
        </template>
        <template v-else><div class="st-tiny" style="margin-bottom:6px">上桌、Rebuy、名次、每日首胜和连胜累计按模板分别配置</div><div class="template-rule-list"><div v-for="r in (season.templateRules||[])" :key="r.templateId" class="template-rule"><div><b>{{ templateName(r.templateId) }}</b><span class="st-tiny">上桌 +{{ r.participationScore||0 }} · Rebuy +{{ r.rebuyScore||0 }} · 首胜前 {{ r.firstWinTopN||0 }} 名 +{{ r.firstWinScore||0 }} · 名次 {{ scoreSummary(r) }} · 连胜 {{ r.streakEnabled?'开':'关' }}</span></div><button class="st-btn ghost sm" @click="openRule(r)">配置名次奖励</button></div></div><div v-if="!season.templateRules?.length" class="st-empty">暂无模板积分规则</div><button class="st-btn ghost sm" style="margin-top:8px" @click="addRule(templates[0]?.id)">+ 增加模板规则</button></template>
      </template>
      <div v-else class="st-empty">尚未配置赛季</div>
    </div>

    <input ref="fileInput" type="file" accept="image/png,image/jpeg,image/webp" style="display:none" @change="onFile"/>
    <div v-if="rewardModal" class="st-modal-bg" @click.self="rewardModal=false"><div class="st-modal small"><div class="st-panel-head"><h2>添加段位奖励</h2><button class="st-btn ghost sm" @click="rewardModal=false">关闭</button></div><div class="form-row"><label>奖励类型</label><select v-model="rewardForm.rewardType" class="st-select"><option value="TICKET">酒水券</option><option value="DRINK_CARD">酒卡</option><option value="PHYSICAL">实物</option></select></div><div class="form-row"><label>奖励内容</label><select v-model.number="rewardForm.itemId" class="st-select"><option v-for="o in itemOptions" :key="o.value" :value="o.value">{{ o.label }}</option></select></div><div class="form-grid"><div class="form-row"><label>数量</label><input v-model.number="rewardForm.count" type="number" min="1" class="st-input"/></div><div class="form-row"><label>有效天数</label><input v-model.number="rewardForm.expireDays" type="number" min="0" class="st-input"/></div></div><button class="st-btn primary" style="width:100%" @click="saveReward">添加</button></div></div>
    <div v-if="ruleModal" class="st-modal-bg" @click.self="ruleModal=false"><div class="st-modal"><div class="st-panel-head"><h2>{{ templateName(ruleForm?.templateId) }} · 名次奖励</h2><button class="st-btn ghost sm" @click="ruleModal=false">关闭</button></div><div class="form-grid"><div class="form-row"><label>上桌分</label><input v-model.number="ruleForm.participationScore" type="number" class="st-input"/></div><div class="form-row"><label>Rebuy 分</label><input v-model.number="ruleForm.rebuyScore" type="number" class="st-input"/></div></div><div class="form-grid"><div class="form-row"><label>首胜名次</label><input v-model.number="ruleForm.firstWinTopN" type="number" class="st-input"/></div><div class="form-row"><label>首胜分</label><input v-model.number="ruleForm.firstWinScore" type="number" class="st-input"/></div></div><div class="form-row"><label>名次积分</label><div class="st-inline"><label class="st-tiny">第1名</label><input v-model.number="placement(ruleForm,1).score" type="number" class="st-input xs"/><label class="st-tiny">第2名</label><input v-model.number="placement(ruleForm,2).score" type="number" class="st-input xs"/><label class="st-tiny">第3名</label><input v-model.number="placement(ruleForm,3).score" type="number" class="st-input xs"/></div></div><label class="st-tiny"><input v-model="ruleForm.streakEnabled" type="checkbox"/> 启用连胜累计</label><button class="st-btn primary" style="width:100%;margin-top:12px" @click="saveRule">确定</button></div></div>
  </div>
</template>

<style scoped>
.mode-line{display:flex;gap:10px;align-items:center;margin-bottom:8px}.tabs,.subtabs{display:flex;gap:4px;border-bottom:1px solid var(--st-border);margin-bottom:10px;align-items:center}.tabs button,.subtabs button{border:0;background:transparent;color:var(--st-muted);padding:8px 12px;border-bottom:2px solid transparent;font-size:12px}.tabs button.on,.subtabs button.on{color:var(--st-text);border-bottom-color:var(--st-accent)}.tabs b{font-size:10px;color:var(--st-gold,#c9aa6e);margin-left:4px}.st-spacer{flex:1}.season-form{display:grid;grid-template-columns:1.2fr 1fr 1fr;gap:10px;margin-bottom:8px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.st-input.mini{width:82px}.st-input.name{width:130px}.rewards-cell{min-width:300px}.reward-row{display:flex;gap:3px;align-items:center;margin-bottom:3px}.reward-row .st-select{width:88px}.reward-row .wide{width:150px}.reward-row .tiny{width:64px}.danger-text{color:#f08a8f!important}@media(max-width:900px){.season-form{grid-template-columns:1fr}.st-table td,.st-table th{font-size:10px}}

.img-field{display:flex;flex-direction:column;align-items:center;gap:3px}.img-field img{width:34px;height:34px;object-fit:cover;border-radius:4px;border:1px solid var(--st-border)}.img-empty{width:34px;height:34px;display:grid;place-items:center;border:1px dashed var(--st-border);border-radius:4px;color:var(--st-muted-2);font-size:9px}.st-btn.xs{padding:2px 5px;font-size:9px}.reward-summary{display:flex;gap:4px;align-items:center;margin-bottom:3px}.chip{font-size:9px;background:#1a1712;border:1px solid #3a3024;border-radius:3px;padding:2px 5px;color:#d8c8aa;max-width:220px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.chip em{font-style:normal;color:#8d8175}.section-head{display:flex;justify-content:space-between;align-items:center;border-top:1px solid var(--st-border);margin-top:16px;padding-top:10px}.section-head h3{font-size:13px;margin:0}.rule-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:8px;margin-top:7px}.rule-card{border:1px solid var(--st-border);border-radius:6px;padding:9px;background:#0d0d0d}.rule-head{display:flex;justify-content:space-between;align-items:center;margin-bottom:6px}.rule-head b{font-size:11px}.rule-row{display:flex;gap:4px;align-items:center;font-size:10px;color:var(--st-muted);margin-bottom:4px}.st-input.xs{width:52px;padding:4px}.template-rule-list{display:flex;flex-direction:column;gap:6px}.template-rule{display:flex;justify-content:space-between;align-items:center;border:1px solid var(--st-border);border-radius:6px;padding:8px 10px;background:#0d0d0d}.template-rule b{display:block;font-size:12px;margin-bottom:2px}.st-modal-bg{position:fixed;inset:0;background:#000000d9;z-index:90;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(620px,100%);max-height:90vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.st-modal.small{width:min(440px,100%)}.form-row{margin-bottom:9px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.form-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}@media(max-width:900px){.rule-grid{grid-template-columns:1fr}.template-rule{flex-direction:column;align-items:flex-start;gap:6px}}
</style>
