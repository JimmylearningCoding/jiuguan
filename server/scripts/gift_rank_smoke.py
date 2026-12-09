#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""礼包/段位系统：列表统计、礼包启停、赛季/段位/模板规则读取。"""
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
 print('gift/rank smoke'); a=client()
 s,x=call(a,'POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'hzmm','password':'34341234'}); check('login',s==200,str(x)); t=x['data']['accessToken']
 s,x=call(a,'GET','/api/v1/gifts',t=t); check('gift list',s==200 and x['data'],str(x)); g=x['data'][0]; check('gift stats',all(k in g for k in ['holderCount','heldQuantity','contents']),str(g)[:300])
 original=g.get('status',1)
 try:
  s,x=call(a,'PATCH',f"/api/v1/gifts/{g['id']}/status",{'enabled':False},t); check('gift disable',s==200,str(x))
  s,x=call(a,'GET','/api/v1/gifts',t=t); check('gift disabled persisted',next((v['status'] for v in x['data'] if v['id']==g['id']),None)==0,str(x)[:300])
 finally:
  s,x=call(a,'PATCH',f"/api/v1/gifts/{g['id']}/status",{'enabled':True},t); check('gift restore',s==200,str(x))
 s,x=call(a,'GET','/api/v1/gifts/reward-products',t=t); check('reward items',s==200 and isinstance(x['data'],list),str(x)[:300])
 s,x=call(a,'GET','/api/v1/gifts/holdings?page=1&pageSize=20',t=t); check('holdings',s==200 and 'rows' in x['data'] and all(k in x['data']['rows'][0] for k in ['sid','giftName','activeQuantity','openedQuantity','expiredQuantity']) if x['data'].get('rows') else True,str(x)[:400])
 s,x=call(a,'GET','/api/v1/gifts/records?page=1&pageSize=20',t=t); check('records',s==200 and 'rows' in x['data'] and all(k in x['data']['rows'][0] for k in ['sid','giftName','action','quantity','createdAt']) if x['data'].get('rows') else True,str(x)[:400])
 s,x=call(a,'GET','/api/v1/gifts/records?action=%E8%8E%B7%E5%BE%97&page=1&pageSize=20',t=t); check('records action filter',s==200 and all(r['action']=='获得' for r in x['data']['rows']),str(x)[:400])
 s,x=call(a,'GET','/api/v1/gifts',t=t); check('gift categories',s==200 and any(g.get('category')=='MATCH' for g in x['data']),str(x)[:300])
 s,x=call(a,'GET','/api/v1/rank/system',t=t); check('rank system',s==200 and x['data'].get('currentSeason'),str(x)[:300]); cur=x['data']['currentSeason']; check('rank tiers',isinstance(cur.get('tiers'),list) and len(cur['tiers'])>0,str(cur)[:300]); check('template rules',isinstance(cur.get('templateRules'),list) and len(cur['templateRules'])>0,str(cur.get('templateRules'))[:300])
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
