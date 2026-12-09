#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""报表导出：配置、五类 Excel、工作表结构。"""
import io, json, os, sys, urllib.error, urllib.request, zipfile, http.cookiejar
BASE=os.environ.get('BASE_URL','http://127.0.0.1:8080').rstrip('/'); passed=0
def check(n,c,d=''):
 global passed
 if not c: raise AssertionError(f'{n} FAILED {d}')
 passed+=1; print('  PASS ',n)
def client():
 jar=http.cookiejar.CookieJar(); return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
def login(a):
 body=json.dumps({'tenantCode':'somtop','username':'hzmm','password':'34341234'}).encode(); req=urllib.request.Request(BASE+'/api/v1/auth/login',data=body,method='POST'); req.add_header('Content-Type','application/json')
 with a.open(req,timeout=15) as r: return json.loads(r.read().decode())['data']['accessToken']
def get(a,path,t):
 req=urllib.request.Request(BASE+path); req.add_header('Authorization','Bearer '+t)
 with a.open(req,timeout=40) as r: return r.status,r.read(),dict(r.headers)
def main():
 print('report export smoke'); a=client(); t=login(a)
 s,raw,h=get(a,'/api/v1/reports',t); x=json.loads(raw); check('catalog',s==200 and x.get('code')==0 and len(x['data'].get('reports',[]))==5,str(x)[:300])
 keys=['reward-redemptions','ticket-ranking','ticket-details','stock-ledger','current-stock']
 for key in keys:
  s,raw,h=get(a,f'/api/v1/reports/{key}/export?start=2026-12-01&end=2026-12-09',t)
  check(key+' xlsx',s==200 and raw[:2]==b'PK' and h.get('Content-Type','').startswith('application/vnd.openxmlformats'),str((s,h,len(raw))))
  z=zipfile.ZipFile(io.BytesIO(raw)); check(key+' sheets',len([n for n in z.namelist() if n.startswith('xl/worksheets/sheet')])>=2,str(z.namelist())[:200])
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
