#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""比赛记录/座位管理：列表字段、筛选、详情、牌桌编号、座位码房间列表。"""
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
  with o.open(req,timeout=20) as r:
   raw=r.read().decode(); return r.status,json.loads(raw) if raw else None
 except urllib.error.HTTPError as e:
  raw=e.read().decode();
  try: return e.code,json.loads(raw) if raw else None
  except: return e.code,{'raw':raw}
def main():
 print('battle records/seats smoke'); a=client()
 s,x=call(a,'POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'hzmm','password':'34341234'}); check('login',s==200,str(x)); t=x['data']['accessToken']
 s,x=call(a,'GET','/api/v1/battles?page=1&pageSize=5',t=t); check('records list',s==200 and x['data']['rows'],str(x)); rows=x['data']['rows']; check('record fields',all(k in rows[0] for k in ['templateName','battleType','templateCode','tableNames','expectedStartAt','pendingCount','confirmedCount','createdByName']),str(rows[0])[:500])
 bid=rows[0]['id']; s,x=call(a,'GET',f'/api/v1/battles?battleId={bid}&page=1&pageSize=5',t=t); check('filter battleId',s==200 and all(r['id']==bid for r in x['data']['rows']),str(x)[:300])
 s,x=call(a,'GET',f'/api/v1/battles/{bid}',t=t); check('detail',s==200 and 'battle' in x['data'] and 'tables' in x['data'] and 'players' in x['data'],str(x)[:400]); check('detail seats',len(x['data']['tables'])>0 and x['data']['tables'][0].get('seatCount',0)>0,str(x['data']['tables'])[:300])
 s,x=call(a,'GET','/api/v1/rooms',t=t); check('rooms',s==200 and x['data'],str(x)[:300]); room=x['data'][0]; check('room numbers',room.get('tableId') is not None,str(room))
 s,x=call(a,'GET',f"/api/v1/admin/qrcodes/room/{room['id']}/seats?env=release",t=t); check('seat room list',s==200 and len(x['data']['seats'])==room['seatCount'],str(x)[:300])
 s,x=call(a,'GET','/api/v1/booths',t=t); check('booths',s==200 and isinstance(x['data'],list),str(x)[:300])
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
