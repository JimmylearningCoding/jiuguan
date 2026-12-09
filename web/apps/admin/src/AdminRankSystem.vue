<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
import DateTimePicker from '@somtop/ui/src/DateTimePicker.vue'

const data = ref<any>({ currentSeason:null, nextSeason:null, templates:[] })
const which = ref<'current'|'next'>('current')
const tab = ref<'tiers'|'rules'>('tiers')
const items = ref<any[]>([])
const msg = ref(''); const err = ref(''); const saving = ref(false)
const season = computed(() => which.value==='current' ? data.value.currentSeason : data.value.nextSeason)
const templates = computed(() => data.value.templates || [])
const itemOptions = computed(() => items.value.map(i=>({value:i.id,label:`${i.name}（${i.itemType}）`})))
const templateName = (id:any) => templates.value.find((t:any)=>Number(t.id)===Number(id))?.name || `#${id}`

async function load(){
  err.value=''
  try { const r=await http.get<ApiResult<any>>('/v1/rank/system'); if(r.code!==0) throw new Error(r.message); data.value=r.data
    try { const c=await http.get<ApiResult<any>>('/v1/catalog'); items.value=c.code===0?c.data.items||[]:[] } catch { items.value=[] }
  } catch(e){ err.value=e instanceof Error?e.message:'加载失败' }
}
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
          <tr v-for="(t,i) in season.tiers" :key="t.tierCode||i"><td>{{ i+1 }}</td><td><input v-model="t.iconUrl" class="st-input mini" placeholder="图标 URL"/></td><td><input v-model="t.avatarFrameUrl" class="st-input mini" placeholder="头像框 URL"/></td><td><input v-model="t.name" class="st-input name"/></td><td><input v-model.number="t.thresholdScore" type="number" class="st-input mini"/></td><td><input v-model.number="t.rebuyExtraChips" type="number" class="st-input mini"/></td><td class="rewards-cell"><div v-for="(r,j) in t.rewards" :key="j" class="reward-row"><select v-model="r.rewardType" class="st-select"><option value="TICKET">酒水券</option><option value="DRINK_CARD">酒卡</option><option value="PHYSICAL">实物</option></select><select v-model.number="r.itemId" class="st-select wide"><option v-for="o in itemOptions" :key="o.value" :value="o.value">{{ o.label }}</option></select><input v-model.number="r.count" type="number" class="st-input tiny" placeholder="数量"/><input v-model.number="r.expireDays" type="number" class="st-input tiny" placeholder="天数"/><button class="st-btn link danger-text" @click="removeReward(t,j)">×</button></div><button class="st-btn link" @click="addReward(t)">添加奖励</button></td><td><button class="st-btn link danger-text" @click="removeTier(i)">删除段位</button></td></tr>
        </tbody></table><div v-if="!season.tiers?.length" class="st-empty" style="margin:10px">暂无段位，点击“导入默认段位信息”或增加段位</div></div><button class="st-btn ghost sm" style="margin-top:8px" @click="addTier">+ 增加段位</button></template>
        <template v-else><div class="st-tiny" style="margin-bottom:6px">上桌、Rebuy、名次、每日首胜和连胜累计按模板分别配置</div><div class="st-table-wrap"><table class="st-table"><thead><tr><th>模板</th><th>上桌分</th><th>Rebuy 分</th><th>首胜名次</th><th>首胜分</th><th>第1名</th><th>第2名</th><th>第3名</th><th>连胜</th></tr></thead><tbody>
          <tr v-for="r in (season.templateRules||[])" :key="r.templateId"><td>{{ templateName(r.templateId) }}</td><td><input v-model.number="r.participationScore" type="number" class="st-input mini"/></td><td><input v-model.number="r.rebuyScore" type="number" class="st-input mini"/></td><td><input v-model.number="r.firstWinTopN" type="number" class="st-input mini"/></td><td><input v-model.number="r.firstWinScore" type="number" class="st-input mini"/></td><td v-for="rank in [1,2,3]" :key="rank"><input v-model.number="placement(r,rank).score" type="number" class="st-input mini"/></td><td><input v-model="r.streakEnabled" type="checkbox"/></td></tr>
        </tbody></table></div><button class="st-btn ghost sm" style="margin-top:8px" @click="addRule(templates[0]?.id)">+ 增加模板规则</button></template>
      </template>
      <div v-else class="st-empty">尚未配置赛季</div>
    </div>
  </div>
</template>

<style scoped>
.mode-line{display:flex;gap:10px;align-items:center;margin-bottom:8px}.tabs,.subtabs{display:flex;gap:4px;border-bottom:1px solid var(--st-border);margin-bottom:10px;align-items:center}.tabs button,.subtabs button{border:0;background:transparent;color:var(--st-muted);padding:8px 12px;border-bottom:2px solid transparent;font-size:12px}.tabs button.on,.subtabs button.on{color:var(--st-text);border-bottom-color:var(--st-accent)}.tabs b{font-size:10px;color:var(--st-gold,#c9aa6e);margin-left:4px}.st-spacer{flex:1}.season-form{display:grid;grid-template-columns:1.2fr 1fr 1fr;gap:10px;margin-bottom:8px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.st-input.mini{width:82px}.st-input.name{width:130px}.rewards-cell{min-width:300px}.reward-row{display:flex;gap:3px;align-items:center;margin-bottom:3px}.reward-row .st-select{width:88px}.reward-row .wide{width:150px}.reward-row .tiny{width:64px}.danger-text{color:#f08a8f!important}@media(max-width:900px){.season-form{grid-template-columns:1fr}.st-table td,.st-table th{font-size:10px}}
</style>
