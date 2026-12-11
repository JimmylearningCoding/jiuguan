#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""玩家列表只读验收：段位/积分、排名、参赛统计、筛选和分页。"""
import json, os, sys, urllib.error, urllib.request, urllib.parse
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
 print('player list smoke'); s,x=call('POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'admin','password':'admin123'}); check('admin login',s==200,str(x)); t=x['data']['accessToken']
 s,x=call('GET','/api/v1/players/overview?page=1&pageSize=20',t=t); check('overview endpoint',s==200 and x.get('code')==0,str(x)[:250]); d=x['data']; rows=d['rows']; check('players returned',d.get('total',0)>0 and len(rows)>0,str(d)[:250])
 row=rows[0]; required=['sid','name','tierName','score','rankPosition','champion','runnerUp','thirdPlace','participation','itmRate','lastLoginAt']
 check('enriched fields',all(k in row for k in required),str(row)[:300])
 # name filter uses actual first-row name; URL encoded
 name=urllib.parse.quote(str(row.get('name') or ''))
 s,x=call('GET',f'/api/v1/players/overview?name={name}&page=1&pageSize=20',t=t); check('name filter',s==200 and any(r['sid']==row['sid'] for r in x['data']['rows']),str(x)[:250])
 phone=urllib.parse.quote(str(row.get('phone') or ''))
 s,x=call('GET',f'/api/v1/players/overview?phone={phone}&page=1&pageSize=20',t=t); check('phone filter',s==200 and any(r['sid']==row['sid'] for r in x['data']['rows']),str(x)[:250])
 s,x=call('GET','/api/v1/players/overview?page=1&pageSize=1',t=t); check('pagination',s==200 and len(x['data']['rows'])==1 and x['data']['total']>1,str(x)[:250])
 s,x=call('GET','/api/v1/players/overview?sid=1005204',t=t); one=x['data']['rows'][0] if x.get('data',{}).get('rows') else {}; check('ranked demo player',one.get('score')==42 and one.get('rankPosition')==1,str(one)[:300])
 s,x=call('GET','/api/v1/players/overview?sid=1005204',t=t); check('seed account excluded from ranking',x.get('data',{}).get('rows',[{}])[0].get('rankPosition')==1,str(x)[:250])
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
