<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { login, logout, me } from '@somtop/api-client'
import M5View from './M5View.vue'
const token = ref(sessionStorage.getItem('somtop.accessToken') || '')
const username = ref(''); const password = ref(''); const mfaCode = ref('')
const error = ref(''); const loading = ref(false); const user = ref<any>(null); const view = ref('dashboard')
const titles: any = { dashboard:'运营看板', tenants:'租户管理', stores:'门店管理', onboarding:'开店向导', plans:'套餐与计费', features:'功能授权', templates:'模板中心', audit:'平台审计' }
async function doLogin() { error.value=''; loading.value=true; try { await login(username.value,password.value,true,'somtop','admin',mfaCode.value.trim()); token.value=sessionStorage.getItem('somtop.accessToken')||''; user.value=await me(true); view.value='dashboard' } catch(e){ error.value=e instanceof Error?e.message:'登录失败' } finally { loading.value=false } }
async function doLogout(){ await logout(true); token.value=''; user.value=null }
onMounted(async()=>{ if(token.value){ try{ user.value=await me(true) }catch{ doLogout() } } })
</script>

<template>
  <div v-if="!token" class="login-wrap">
    <div class="login-brand"><div class="st-brand-mark">P</div><div><b>SOMTOP</b><small>PLATFORM OPS</small></div></div>
    <form class="login-card" @submit.prevent="doLogin"><div class="st-kicker">SOMTOP · PLATFORM OPS</div><h1>平台运营端</h1><p class="st-muted">超级管理员 · 租户/门店/套餐/授权/审计</p>
      <label>账号<input v-model="username" class="st-input" autocomplete="username" /></label><label>密码<input v-model="password" class="st-input" type="password" autocomplete="current-password" /></label>
      <label>MFA 6 位验证码<input v-model="mfaCode" class="st-input" inputmode="numeric" autocomplete="one-time-code" maxlength="6" placeholder="认证器中的 6 位数字" /></label>
      <p v-if="error" class="st-notice red">{{ error }}</p><button class="st-btn primary login-btn" :disabled="loading">{{ loading?'登录中…':'登录' }}</button><div class="login-foot">平台账号需绑定 TOTP 认证器；生产不使用固定验证码</div>
    </form>
  </div>
  <div v-else class="st-shell">
    <aside class="st-sidebar">
      <div class="st-brand"><div class="st-brand-mark">P</div><div><b>SOMTOP</b><small>PLATFORM OPS</small></div></div>
      <div class="st-store-switch"><span>全平台</span><b>⌄</b></div>
      <div class="st-side-group"><div class="label">PLATFORM</div><a v-for="k in ['dashboard','tenants','stores','onboarding']" :key="k" :class="{on:view===k}" @click="view=k">{{ titles[k] }}</a></div>
      <div class="st-side-group"><div class="label">BILLING & CONFIG</div><a v-for="k in ['plans','features','templates']" :key="k" :class="{on:view===k}" @click="view=k">{{ titles[k] }}</a></div>
      <div class="st-side-group"><div class="label">GOVERNANCE</div><a :class="{on:view==='audit'}" @click="view='audit'">平台审计</a></div>
      <div class="st-side-note"><b>平台运营 = 超级管理员</b>可加店、授权、审计，也可进入任意门店后台；跨租户操作全量留痕。</div>
    </aside>
    <main class="st-main">
      <div class="st-topbar"><div class="st-crumb"><span>平台</span><b>{{ titles[view] }}</b><span class="st-tiny">/ platform</span></div><div class="st-top-actions"><div class="st-avatar">林</div><span class="st-tiny">{{ user?.displayName || '超级管理员' }}</span><button class="st-btn ghost sm" @click="doLogout">退出</button></div></div>
      <div class="st-content"><div class="st-page-head"><div><div class="st-kicker">PLATFORM OPS</div><h1>{{ titles[view] }}</h1><p>租户、门店、套餐、授权与平台审计</p></div><div class="actions"><button class="st-btn ghost" @click="view='onboarding'">+ 开店</button></div></div><M5View :mode="view" /></div>
    </main>
  </div>
</template>

<style scoped>
.login-wrap{min-height:100vh;display:grid;place-items:center;padding:30px;position:relative;z-index:1;background:radial-gradient(60% 80% at 50% 0%,#211a10,#050505 70%)}.login-brand{position:absolute;top:28px;left:34px;display:flex;align-items:center;gap:10px}.login-brand b{display:block;font-size:13px;letter-spacing:.16em}.login-brand small{display:block;font-family:var(--st-mono);font-size:8px;color:var(--st-muted-2);letter-spacing:.18em}.login-card{width:380px;background:#111;border:1px solid var(--st-border);border-radius:12px;padding:30px;box-shadow:0 30px 80px #0008}.login-card h1{font-size:28px;margin:8px 0 2px}.login-card p{font-size:12px;margin:4px 0}.login-card label{display:block;font-size:11px;color:var(--st-muted);margin-top:14px}.login-card .st-input{width:100%;margin-top:5px;height:38px}.login-btn{width:100%;margin-top:18px;height:40px}.login-foot{margin-top:14px;text-align:center;font-size:10px;color:var(--st-muted-2)}
</style>
