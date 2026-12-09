#!/usr/bin/env python3
# -*- coding: utf-8 -*-
import json, os, sys, urllib.error, urllib.request, http.cookiejar
BASE=os.environ.get('BASE_URL','http://127.0.0.1:8080').rstrip('/'); n=0
def check(x,c,d=''):
 global n
 if not c: raise AssertionError(f'{x} FAILED {d}')
 n+=1; print('  PASS ',x)
def client():
 jar=http.cookiejar.CookieJar(); return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
def call(o,m,p,b=None,t=None,token=None):
 if token: t=token
 data=None if b is None else json.dumps(b).encode(); req=urllib.request.Request(BASE+p,data=data,method=m); req.add_header('Content-Type','application/json')
 if t: req.add_header('Authorization','Bearer '+t)
 try:
  with o.open(req,timeout=15) as r:
   raw=r.read().decode(); return r.status,(json.loads(raw) if raw else None)
 except urllib.error.HTTPError as e:
  raw=e.read().decode();
  try: return e.code,json.loads(raw) if raw else None
  except: return e.code,{'raw':raw}
def main():
 print('super admin smoke'); a=client()
 s,x=call(a,'POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'hzmm','password':'34341234'})
 check('hzmm admin login',s==200 and x['data']['user']['role']=='SUPER_ADMIN',str(x)); t=x['data']['accessToken']
 check('wildcard permission','*:*:*' in x['data']['permissions'],str(x['data']['permissions']))
 for path in ['/api/v1/admin/dashboard','/api/v1/gifts','/api/v1/finance/reconciliation','/api/v1/notices','/api/v1/rank/overview','/api/v1/users']:
  s,x=call(a,'GET',path,t=t)
  check('access '+path,s==200,str(x))
 s,x=call(a,'POST','/api/platform/v1/auth/login',{'username':'hzmm','password':'34341234','mfaCode':'123456'})
 check('hzmm platform login',s==200 and x['data']['user']['role']=='SUPER_ADMIN',str(x)); pt=x['data']['accessToken']
 s,x=call(a,'GET','/api/platform/v1/dashboard',t=pt)
 check('platform dashboard',s==200,str(x))
 print(f'\nALL PASS: {n} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
