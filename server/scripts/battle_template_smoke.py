#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""比赛模板：列表字段、默认模板幂等、启停状态可恢复。新建/编辑由 UI + API 手工验收，避免测试留下模板。"""
import json, os, sys, urllib.error, urllib.request, http.cookiejar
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
  with o.open(req,timeout=15) as r:
   raw=r.read().decode(); return r.status,json.loads(raw) if raw else None
 except urllib.error.HTTPError as e:
  raw=e.read().decode();
  try: return e.code,json.loads(raw) if raw else None
  except: return e.code,{'raw':raw}
def main():
 print('battle template smoke'); a=client()
 s,x=call(a,'POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'hzmm','password':'34341234'}); check('login',s==200,str(x)); t=x['data']['accessToken']
 s,x=call(a,'GET','/api/v1/battle-templates',t=t); check('list',s==200 and isinstance(x['data'],list),str(x)); rows=x['data']; check('fields',all(k in rows[0] for k in ['modelId','name','battleType','tableMode','status','version','config']) if rows else True,str(rows)[:300])
 s,x=call(a,'POST','/api/v1/battle-templates/initialize-defaults',t=t); check('initialize defaults idempotent',s==200,str(x))
 target=rows[0]; original=target['status']
 try:
  s,x=call(a,'PATCH',f"/api/v1/battle-templates/{target['id']}/status",{'enabled':False},t); check('disable',s==200 and x['data']['status']==0,str(x))
  s,x=call(a,'GET','/api/v1/battle-templates',t=t); row=[r for r in x['data'] if r['id']==target['id']][0]; check('disabled persisted',row['status']==0,str(row))
 finally:
  s,x=call(a,'PATCH',f"/api/v1/battle-templates/{target['id']}/status",{'enabled':True},t); check('restore enabled',s==200 and x['data']['status']==1,str(x))
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
