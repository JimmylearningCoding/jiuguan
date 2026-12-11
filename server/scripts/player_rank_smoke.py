#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""玩家资产排位只读验收：赛季、积分、段位、排名、下一段位。"""
import json, os, sys, urllib.error, urllib.request
BASE=os.environ.get('BASE_URL','http://127.0.0.1:8080').rstrip('/'); passed=0
def check(n,c,d=''):
 global passed
 if not c: raise AssertionError(f'{n} FAILED {d}')
 passed+=1; print('  PASS ',n)
def call(m,p,b=None,t=None):
 data=None if b is None else json.dumps(b).encode(); r=urllib.request.Request(BASE+p,data=data,method=m); r.add_header('Content-Type','application/json')
 if t:r.add_header('Authorization','Bearer '+t)
 try:
  with urllib.request.urlopen(r,timeout=20) as x:return x.status,json.loads(x.read().decode())
 except urllib.error.HTTPError as e:return e.code,json.loads(e.read().decode())
def main():
 print('player rank smoke'); s,x=call('POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'admin','password':'admin123'}); check('admin login',s==200,str(x)); t=x['data']['accessToken']
 s,x=call('GET','/api/v1/players/1005204/rank',t=t); check('rank endpoint',s==200 and x.get('code')==0,str(x)[:250]); d=x['data']
 check('season returned',bool(d.get('season',{}).get('name')),str(d)[:250]); check('score returned',isinstance(d.get('score'),int),str(d)[:250]); check('tier returned',bool(d.get('tier',{}).get('name')),str(d)[:250]); check('position returned',isinstance(d.get('position'),int) and d.get('position',0)>0,str(d)[:250]); check('rank logs returned',isinstance(d.get('logs'),list) and len(d.get('logs'))>0,str(d)[:250])
 s,x=call('GET','/api/v1/players/1005205/rank',t=t); d2=x.get('data',{}); check('next tier/progress returned',s==200 and bool(d2.get('nextTier')) and isinstance(d2.get('pointsToNext'),int),str(x)[:250])
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
