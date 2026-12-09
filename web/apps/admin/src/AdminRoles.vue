<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
const roles = ref<any[]>([]); const permissions = ref<any[]>([])
const tab = ref<'ADMIN'|'DEALER'>('ADMIN')
const msg = ref(''); const err = ref('')
const modal = ref(false); const editing = ref<any>(null)
const form = ref<any>({ roleName:'', terminal:'ADMIN', status:1, permissions:[] })
const groups = computed(()=>{
  const map:any={player:'玩家管理',asset:'玩家资产',battle:'比赛',order:'订单',payment:'收款',finance:'财务',catalog:'商品',item:'商品',gift:'礼包',rank:'段位',store:'门店',user:'用户',role:'角色',dashboard:'运营',notice:'公告',report:'报表',system:'系统',seat:'座位',work:'工时'}
  const g:any={}; for(const p of permissions.value){ if(tab.value==='ADMIN' && p.terminal==='DEALER') continue; if(tab.value==='DEALER' && p.terminal==='ADMIN') continue; const key=p.permissionKey; const prefix=String(key).split(':')[0]; (g[map[prefix]||prefix]??=[]).push(p) } return g
})
const visibleRoles = computed(()=>roles.value.filter(r=>r.terminal===tab.value && r.terminal!=='CUSTOMER'))
const isOwner = computed(()=>editing.value?.roleKey==='OWNER'||editing.value?.roleKey==='SUPER_ADMIN')
const enabledCount=(r:any)=>(r.permissions||[]).length
async function load(){ try { const [r,p]=await Promise.all([http.get<ApiResult<any[]>>('/v1/roles'),http.get<ApiResult<any[]>>('/v1/permissions')]); if(r.code!==0) throw new Error(r.message); roles.value=r.data||[]; permissions.value=p.code===0?p.data||[]:[] } catch(e){ err.value=e instanceof Error?e.message:'加载失败' } }
function openNew(){ editing.value=null; form.value={roleName:'',terminal:tab.value,status:1,permissions:[]}; modal.value=true }
function openEdit(r:any){ editing.value=r; form.value={roleName:r.roleName,terminal:r.terminal,status:Number(r.status),permissions:[...(r.permissions||[])]}; modal.value=true }
function has(k:string){ return form.value.permissions.includes(k) }
function togglePerm(k:string){ form.value.permissions=has(k)?form.value.permissions.filter((x:string)=>x!==k):[...form.value.permissions,k] }
async function save(){
  if(!form.value.roleName.trim()){err.value='请输入角色名称';return}
  const body={roleName:form.value.roleName.trim(),terminal:form.value.terminal,status:Number(form.value.status),permissions:form.value.permissions}
  try { const r=editing.value?await http.patch<ApiResult<any>>(`/v1/roles/${editing.value.id}`,body):await http.post<ApiResult<any>>('/v1/roles',body); if(r.code!==0) throw new Error(r.message); modal.value=false; msg.value='角色已保存'; await load() } catch(e){ err.value=e instanceof Error?e.message:'保存失败' }
}
async function toggleStatus(r:any){ try { const x=await http.patch<ApiResult<any>>(`/v1/roles/${r.id}/status`,{status:Number(r.status)===1?0:1}); if(x.code!==0) throw new Error(x.message); msg.value='状态已更新'; await load() } catch(e){ err.value=e instanceof Error?e.message:'状态修改失败' } }
async function remove(r:any){ if(!window.confirm(`确认删除角色「${r.roleName}」？`)) return; try { const x=await http.delete<ApiResult<any>>(`/v1/roles/${r.id}`); if(x.code!==0) throw new Error(x.message); msg.value='角色已删除'; await load() } catch(e){ err.value=e instanceof Error?e.message:'删除失败' } }
onMounted(load)
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><div><h2>角色列表</h2><span class="st-tiny">当前门店独立角色；同一角色分别配置管理后台和荷官端权限</span></div><button class="st-btn primary sm" @click="openNew">+ 新增角色</button></div>
      <div class="tabs"><button :class="{on:tab==='ADMIN'}" @click="tab='ADMIN'">管理后台</button><button :class="{on:tab==='DEALER'}" @click="tab='DEALER'">荷官端</button></div>
      <div class="st-table-wrap"><table class="st-table"><thead><tr><th>角色名称</th><th>终端</th><th>权限数量</th><th>状态</th><th>操作</th></tr></thead><tbody>
        <tr v-for="r in visibleRoles" :key="r.id"><td><b>{{ r.roleName }}</b></td><td>{{ r.terminal==='ADMIN'?'管理后台':'荷官端' }}</td><td>{{ enabledCount(r) }}</td><td><button class="st-btn link" @click="toggleStatus(r)">{{ Number(r.status)===1?'启用':'停用' }}</button></td><td><button class="st-btn link" @click="openEdit(r)">编辑</button><button v-if="Number(r.isBuiltin)!==1" class="st-btn link danger-text" @click="remove(r)">删除</button></td></tr>
      </tbody></table><div v-if="!visibleRoles.length" class="st-empty" style="margin:12px">暂无角色</div></div>
    </div>

    <div v-if="modal" class="st-modal-bg" @click.self="modal=false"><div class="st-modal"><div class="st-panel-head"><h2>{{ editing?'编辑角色':'新增角色' }}</h2><button class="st-btn ghost sm" @click="modal=false">关闭</button></div><div class="form-row"><label>角色名称</label><input v-model="form.roleName" class="st-input" :disabled="isOwner"/></div><div class="form-row"><label>状态</label><select v-model.number="form.status" class="st-select" :disabled="isOwner"><option :value="1">启用</option><option :value="0">停用</option></select></div><div class="perm-head">权限</div><div class="perm-groups"><div v-for="(items,label) in groups" :key="label" class="perm-group"><b>{{ label }}</b><label v-for="p in items" :key="p.permissionKey" class="perm"><input type="checkbox" :checked="has(p.permissionKey)" :disabled="isOwner" @change="togglePerm(p.permissionKey)"/><span>{{ p.permissionName }}</span></label></div></div><div class="st-inline" style="justify-content:flex-end;margin-top:12px"><button class="st-btn ghost" @click="modal=false">取消</button><button class="st-btn primary" :disabled="isOwner" @click="save">保存</button></div></div></div>
  </div>
</template>

<style scoped>
.tabs{display:flex;gap:0;border-bottom:1px solid var(--st-border);margin-bottom:10px}.tabs button{border:0;background:transparent;color:var(--st-muted);padding:11px 26px;border-bottom:2px solid transparent;font-size:13px}.tabs button.on{color:var(--st-text);border-bottom-color:var(--st-accent);background:#120d0d}.st-table td .st-btn + .st-btn{margin-left:8px}.danger-text{color:#f08a8f!important}.form-row{margin-bottom:9px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.st-modal-bg{position:fixed;inset:0;background:#000000d9;z-index:80;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(780px,100%);max-height:92vh;overflow:auto;background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.perm-head{font-size:12px;color:var(--st-gold,#c9aa6e);border-top:1px solid var(--st-border);padding-top:10px;margin:8px 0}.perm-groups{display:grid;grid-template-columns:repeat(3,1fr);gap:8px}.perm-group{border:1px solid var(--st-border);border-radius:5px;padding:8px;background:#0d0d0d}.perm-group>b{display:block;font-size:11px;margin-bottom:4px}.perm{display:flex;align-items:center;gap:4px;font-size:10px;color:var(--st-muted);padding:2px 0}.perm input{accent-color:var(--st-accent)}@media(max-width:800px){.perm-groups{grid-template-columns:1fr 1fr}}
</style>
