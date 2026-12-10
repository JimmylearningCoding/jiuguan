#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""酒卡与酒水套餐：酒水券、套餐档位、套餐内容、首页配置。"""
import json, os, sys, time, urllib.error, urllib.request, http.cookiejar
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
 print('wine smoke'); a=client()
 s,x=call(a,'POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'hzmm','password':'34341234'}); check('login',s==200,str(x)); t=x['data']['accessToken']
 s,x=call(a,'GET','/api/v1/catalog',t=t); items=x['data']['items']; check('ticket seed',s==200 and any(i['itemType']=='TICKET' for i in items),str(items)[:300]); check('package seed',any(i['itemType']=='PACKAGE' for i in items),str(items)[:300]); drink=next(i for i in items if i['itemType']=='DRINK_CARD'); ticket=next(i for i in items if i['itemType']=='TICKET')
 suffix=time.strftime('%H%M%S')
 s,x=call(a,'POST','/api/v1/catalog/items',{'itemType':'TICKET','name':'冒烟酒水券'+suffix,'unit':'张','description':'冒烟','sellStatus':1,'skus':[],'components':[],'optionGroups':[]},t); check('ticket create',s==200,str(x)); tid=x['data']['id']
 s,x=call(a,'POST','/api/v1/catalog/items',{'itemType':'PACKAGE','name':'冒烟套餐'+suffix,'unit':'份','description':'冒烟','sellStatus':1,'skus':[{'skuCode':'WINE-'+suffix,'cashPriceCent':8800,'unitsPrice':None}],'components':[{'compItemId':next(i['id'] for i in items if i['id']==1201),'compType':'GAME_CARD','quantity':1,'expireDays':30},{'compItemId':drink['id'],'compType':'DRINK_CARD','quantity':5,'expireDays':None}],'optionGroups':[]},t); check('package create',s==200,str(x)); pid=x['data']['id']; check('package price/components',s==200 and x['data']['skus'][0]['cashPriceCent']==8800 and len(x['data']['components'])==2,str(x))
 s,x=call(a,'PUT','/api/v1/wine/home',{'positions':[{'position':1,'itemId':pid,'imageUrl':''}]},t); check('home save',s==200,str(x))
 s,x=call(a,'GET','/api/v1/wine/home',t=t); check('home persisted',s==200 and x['data']['positions'][0]['itemId']==pid,str(x))
 check('home restore',call(a,'PUT','/api/v1/wine/home',{'positions':[]},t)[0]==200)
 check('ticket disable',call(a,'DELETE',f'/api/v1/catalog/items/{tid}',t=t)[0]==200)
 check('package disable',call(a,'DELETE',f'/api/v1/catalog/items/{pid}',t=t)[0]==200)
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
