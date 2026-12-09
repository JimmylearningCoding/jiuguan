<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { http, type ApiResult } from '@somtop/api-client'
const rows = ref<any[]>([]); const roles = ref<any[]>([])
const filter = ref({ username:'', nickname:'' })
const msg = ref(''); const err = ref('')
const userModal = ref(false); const editing = ref<any>(null)
const pwdModal = ref(false); const pwdTarget = ref<any>(null); const newPassword = ref('')
const form = ref<any>({ username:'', nickname:'', phone:'', password:'', roleId:null })
const activeRoles = computed(()=>roles.value.filter(r=>Number(r.status)!==0 && r.terminal!=='CUSTOMER'))
const roleName=(id:any)=>roles.value.find(r=>Number(r.id)===Number(id))?.roleName||'—'
const statusText=(s:any)=>Number(s)===1?'启用':'停用'
async function load(){
  err.value=''
  try { const [u,r]=await Promise.all([http.get<ApiResult<any[]>>('/v1/users'),http.get<ApiResult<any[]>>('/v1/roles')]); if(u.code!==0) throw new Error(u.message); rows.value=(u.data||[]).filter((x:any)=>(!filter.value.username||x.username.toLowerCase().includes(filter.value.username.toLowerCase()))&&(!filter.value.nickname||String(x.nickname||'').includes(filter.value.nickname))); if(r.code===0) roles.value=r.data||[] } catch(e){ err.value=e instanceof Error?e.message:'加载失败' }
}
function openNew(){ editing.value=null; form.value={username:'',nickname:'',phone:'',password:'',roleId:activeRoles.value[0]?.id||null}; userModal.value=true }
function openEdit(u:any){ editing.value=u; form.value={username:u.username,nickname:u.nickname||'',phone:u.phone||'',password:'',roleId:u.roleId}; userModal.value=true }
async function save(){
  err.value=''
  if(!form.value.username.trim()){err.value='请输入用户名';return}
  if(!editing.value && !form.value.password.trim()){err.value='请输入密码';return}
  try { const r=editing.value?await http.patch<ApiResult<any>>(`/v1/users/${editing.value.id}`,{nickname:form.value.nickname,phone:form.value.phone,roleId:form.value.roleId}):await http.post<ApiResult<any>>('/v1/users',{username:form.value.username.trim(),nickname:form.value.nickname,phone:form.value.phone,password:form.value.password,roleId:form.value.roleId}); if(r.code!==0) throw new Error(r.message); userModal.value=false; msg.value='用户已保存'; await load() } catch(e){ err.value=e instanceof Error?e.message:'保存失败' }
}
async function toggle(u:any){ try { const r=await http.patch<ApiResult<any>>(`/v1/users/${u.id}/status`,{status:Number(u.status)===1?0:1}); if(r.code!==0) throw new Error(r.message); msg.value='状态已更新'; await load() } catch(e){ err.value=e instanceof Error?e.message:'状态修改失败' } }
function openPwd(u:any){ pwdTarget.value=u; newPassword.value=''; pwdModal.value=true }
async function resetPwd(){ if(newPassword.value.length<8){err.value='密码至少 8 位';return} try { const r=await http.post<ApiResult<any>>(`/v1/users/${pwdTarget.value.id}/reset-password`,{password:newPassword.value}); if(r.code!==0) throw new Error(r.message); pwdModal.value=false; msg.value='密码已重置' } catch(e){ err.value=e instanceof Error?e.message:'重置失败' } }
async function remove(u:any){ if(!window.confirm(`确认将「${u.displayName||u.username}」移出门店？`)) return; try { const r=await http.delete<ApiResult<any>>(`/v1/users/${u.id}/membership`); if(r.code!==0) throw new Error(r.message); msg.value='已移出门店'; await load() } catch(e){ err.value=e instanceof Error?e.message:'移出失败' } }
function exportCsv(){ const header='ID,用户名,昵称,角色,状态,登录IP,登录时间\n'; const body=rows.value.map(u=>[u.id,u.username,u.nickname,u.roleName||roleName(u.roleId),statusText(u.status),u.loginIp||'',u.loginDate||''].map(v=>`"${String(v??'').replace(/"/g,'""')}"`).join(',')).join('\n'); const blob=new Blob(['\ufeff'+header+body],{type:'text/csv;charset=utf-8'}); const a=document.createElement('a'); a.href=URL.createObjectURL(blob); a.download='用户列表.csv'; a.click(); URL.revokeObjectURL(a.href) }
onMounted(load)
</script>

<template>
  <div>
    <p v-if="msg" class="st-notice green" style="margin-bottom:10px">{{ msg }}</p><p v-if="err" class="st-notice red" style="margin-bottom:10px">{{ err }}</p>
    <div class="st-panel">
      <div class="st-panel-head"><div><h2>用户列表</h2><span class="st-tiny">听花酒馆（桥南店）的后台与荷官端共用账号</span></div><div class="st-inline"><button class="st-btn ghost sm" @click="exportCsv">导出</button><button class="st-btn primary sm" @click="openNew">+ 新增用户</button></div></div>
      <div class="filterbar"><input v-model="filter.username" class="st-input" placeholder="用户名"/><input v-model="filter.nickname" class="st-input" placeholder="昵称"/><button class="st-btn primary sm" @click="load">查询</button><button class="st-btn ghost sm" @click="filter={username:'',nickname:''};load()">重置</button></div>
      <div class="st-table-wrap"><table class="st-table"><thead><tr><th>ID</th><th>用户名</th><th>昵称</th><th>角色</th><th>状态</th><th>登录 IP</th><th>登录时间</th><th>操作</th></tr></thead><tbody>
        <tr v-for="u in rows" :key="u.id"><td class="st-mono">{{ u.id }}</td><td>{{ u.username }}</td><td>{{ u.displayName || u.nickname || '—' }}</td><td>{{ u.roleName || roleName(u.roleId) }}</td><td><button class="st-btn link" @click="toggle(u)">{{ statusText(u.status) }}</button></td><td>{{ u.loginIp || '—' }}</td><td>{{ u.loginDate ? String(u.loginDate).replace('T',' ').slice(0,16) : '—' }}</td><td><button class="st-btn link" @click="openEdit(u)">编辑</button><button class="st-btn link" @click="openPwd(u)">重置密码</button><button class="st-btn link danger-text" @click="remove(u)">移出门店</button></td></tr>
      </tbody></table><div v-if="!rows.length" class="st-empty" style="margin:12px">暂无用户</div></div>
      <div class="st-pagination"><span>Total {{ rows.length }}</span><span>20/page</span></div>
    </div>

    <div v-if="userModal" class="st-modal-bg" @click.self="userModal=false"><div class="st-modal"><div class="st-panel-head"><h2>{{ editing?'编辑用户':'新增用户' }}</h2><button class="st-btn ghost sm" @click="userModal=false">关闭</button></div><div class="form-row"><label>用户名</label><input v-model="form.username" class="st-input" :disabled="!!editing"/></div><div class="form-row"><label>昵称</label><input v-model="form.nickname" class="st-input"/></div><div class="form-row" v-if="!editing"><label>密码</label><input v-model="form.password" type="password" class="st-input" placeholder="8-32位，含大小写、数字和符号"/><div class="st-tiny" style="margin-top:4px">密码须为 8-32 位，同时包含大写字母、小写字母、数字和英文符号，不得包含空格</div></div><div class="form-row"><label>角色</label><select v-model.number="form.roleId" class="st-select"><option v-for="r in activeRoles" :key="r.id" :value="r.id">{{ r.roleName }}</option></select></div><button class="st-btn primary" style="width:100%" @click="save">保存</button></div></div>

    <div v-if="pwdModal" class="st-modal-bg" @click.self="pwdModal=false"><div class="st-modal small"><div class="st-panel-head"><h2>重置密码</h2><button class="st-btn ghost sm" @click="pwdModal=false">关闭</button></div><div class="st-tiny" style="margin-bottom:8px">{{ pwdTarget?.username }} · {{ pwdTarget?.displayName }}</div><input v-model="newPassword" type="password" class="st-input" placeholder="新密码"/><button class="st-btn primary" style="width:100%;margin-top:10px" @click="resetPwd">确认重置</button></div></div>
  </div>
</template>

<style scoped>
.filterbar{display:flex;gap:6px;align-items:center;margin-bottom:10px}.filterbar .st-input{width:180px}.form-row{margin-bottom:9px}.form-row label{display:block;font-size:10px;color:var(--st-muted);margin-bottom:4px}.st-table td .st-btn + .st-btn{margin-left:8px}.danger-text{color:#f08a8f!important}.st-modal-bg{position:fixed;inset:0;background:#000000d9;z-index:80;display:flex;align-items:center;justify-content:center;padding:20px}.st-modal{width:min(560px,100%);background:#111;border:1px solid var(--st-border-2);border-radius:12px;padding:18px}.st-modal.small{width:min(420px,100%)}
</style>
