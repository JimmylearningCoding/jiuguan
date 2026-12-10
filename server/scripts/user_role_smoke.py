#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""用户/角色：列表字段、创建、改角色、状态、重置密码、移出门店、角色 CRUD 与权限。"""
import json, os, random, sys, urllib.error, urllib.request, http.cookiejar
BASE=os.environ.get('BASE_URL','http://127.0.0.1:8080').rstrip('/'); passed=0
def check(n,c,d=''):
 global passed
 if not c: raise AssertionError(f'{n} FAILED {d}')
 passed+=1; print('  PASS ',n)
def client():
 jar=http.cookiejar.CookieJar(); return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
def call(o,m,p,b=None,t=None):
 data=None if b is None else json.dumps(b).encode(); req=urllib.request.Request(BASE+p,data=data,method=m); req.add_header('Content-Type','application/json')
 if t: req.add_header('Authorization','Bearer '+t)
 try:
  with o.open(req,timeout=20) as r:
   raw=r.read().decode(); return r.status,json.loads(raw) if raw else None
 except urllib.error.HTTPError as e:
  raw=e.read().decode();
  try: return e.code,json.loads(raw) if raw else None
  except: return e.code,{'raw':raw}
def main():
 print('user/role smoke'); a=client(); suffix=random.randint(100000,999999)
 s,x=call(a,'POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'hzmm','password':'34341234'}); check('login',s==200,str(x)); t=x['data']['accessToken']
 s,x=call(a,'GET','/api/v1/users',t=t); check('user list',s==200 and len(x['data'])>0,str(x)[:300]); u0=x['data'][0]; check('user fields',all(k in u0 for k in ['roleName','loginIp','loginDate','membershipId']),str(u0)[:300])
 s,x=call(a,'GET','/api/v1/roles',t=t); check('role list',s==200 and len(x['data'])>0,str(x)[:300]); check('role fields',all(k in x['data'][0] for k in ['roleName','terminal','permissions','status']),str(x['data'][0])[:300])
 check('platform super hidden',all(r.get('roleKey')!='SUPER_ADMIN' for r in x['data']),str([r.get('roleKey') for r in x['data']]))
 owner=next((r for r in x['data'] if r.get('roleKey')=='OWNER'),{})
 check('owner has both terminals',any(k.startswith('dealer:') for k in owner.get('permissions',[])) and any(not k.startswith('dealer:') for k in owner.get('permissions',[])),str(owner.get('permissions'))[:300])
 check('dealer terminal perms',any(k=='dealer:worklog' for r in x['data'] for k in r.get('permissions',[])),'')
 s,px=call(a,'PATCH','/api/v1/roles/105',{'roleName':'篡改平台角色','terminal':'ADMIN','status':0,'permissions':[]},t); check('protected super role',s!=200,str(px)[:200])
 s,px=call(a,'PATCH','/api/v1/users/4/status',{'status':0},t); check('protected platform user',s!=200,str(px)[:200])
 s,px=call(a,'DELETE','/api/v1/users/4/membership',t=t); check('protected platform membership',s!=200,str(px)[:200])
 manager=next((r for r in x['data'] if r['terminal']=='ADMIN' and r['roleKey'] not in ('OWNER','SUPER_ADMIN')),x['data'][0])
 s,x=call(a,'POST','/api/v1/users',{'username':'smoke_'+str(suffix),'password':'Test1234!','nickname':'用户冒烟','phone':'13900000001','roleId':manager['id']},t); check('create user',s==200,str(x)[:300]); uid=x['data']['id']
 s,x=call(a,'GET','/api/v1/users',t=t); row=next((r for r in x['data'] if r['id']==uid),None); check('new user visible',row is not None and row.get('roleId')==manager['id'],str(row)[:300])
 s,x=call(a,'PATCH',f'/api/v1/users/{uid}/status',{'status':0},t); check('user status',s==200,str(x)[:200])
 s,x=call(a,'POST',f'/api/v1/users/{uid}/reset-password',{'password':'Reset1234!'},t); check('reset password',s==200,str(x)[:200])
 s,x=call(a,'POST','/api/v1/roles',{'roleName':'冒烟角色'+str(suffix),'terminal':'ADMIN','status':1,'permissions':['dashboard:view']},t); check('create role',s==200,str(x)[:300]); rid=x['data']['id']
 s,x=call(a,'GET','/api/v1/roles',t=t); rr=next((r for r in x['data'] if r['id']==rid),None); check('role permissions',rr is not None and 'dashboard:view' in rr.get('permissions',[]),str(rr)[:300])
 s,x=call(a,'PATCH',f'/api/v1/roles/{rid}',{'roleName':'冒烟角色改'+str(suffix),'terminal':'ADMIN','status':0,'permissions':['dashboard:view','user:view']},t); check('update role',s==200,str(x)[:300])
 s,x=call(a,'DELETE',f'/api/v1/roles/{rid}',t=t); check('delete role',s==200,str(x)[:300])
 s,x=call(a,'DELETE',f'/api/v1/users/{uid}/membership',t=t); check('remove membership',s==200,str(x)[:300])
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
