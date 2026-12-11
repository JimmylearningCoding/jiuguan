#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""资产类型 smoke：游戏卡独立类型、酒卡独立类型、报名只扣游戏卡、点单只扣酒卡。"""
import json, os, sys, time, urllib.error, urllib.request, http.cookiejar
BASE=os.environ.get('BASE_URL','http://127.0.0.1:8080').rstrip('/'); passed=0
def check(n,c,d=''):
 global passed
 if not c: raise AssertionError(f'{n} FAILED {d}')
 passed+=1; print('  PASS ',n)
def client():
 jar=http.cookiejar.CookieJar(); return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
def call(o,m,p,b=None,t=None,h=None):
 data=None if b is None else json.dumps(b).encode(); r=urllib.request.Request(BASE+p,data=data,method=m); r.add_header('Content-Type','application/json')
 if t:r.add_header('Authorization','Bearer '+t)
 for k,v in (h or {}).items():r.add_header(k,v)
 try:
  with urllib.request.urlopen(r,timeout=20) as x:return x.status,json.loads(x.read().decode())
 except urllib.error.HTTPError as e:
  raw=e.read().decode()
  try:return e.code,json.loads(raw) if raw else None
  except:return e.code,{'raw':raw}
def login(o,u,p,terminal='admin'):
 s,x=call(o,'POST','/api/v1/auth/login',{'tenantCode':'somtop','username':u,'password':p,'terminal':terminal}); check(f'{u} login',s==200,str(x)); return x['data']['accessToken']
def amounts(o,t):
 s,x=call(o,'GET','/api/v1/players/1005204/assets',t=t); batches=x['data']['itemBatches']; game=sum(b['remaining'] for b in batches if b['itemType']=='GAME_CARD'); drink=sum(b['remaining'] for b in batches if b['itemType']=='DRINK_CARD'); return game,drink,batches
def main():
 print('asset card smoke'); a=client(); d=client(); c=client(); suffix=time.strftime('%H%M%S')
 admin=login(a,'admin','admin123'); dealer=login(d,'dealer','dealer123','dealer')
 s,x=call(a,'GET','/api/v1/catalog',t=admin); items=x['data']['items']; game=next((i for i in items if i['itemType']=='GAME_CARD'),None); drink=next((i for i in items if i['itemType']=='DRINK_CARD'),None)
 check('game card explicit type',game is not None and game['id']==1201,str(items)[:300]); check('drink card explicit type',drink is not None and drink['id']==1003,str(items)[:300])
 pkg=next((i for i in items if i.get('components') and any(c['compType']=='GAME_CARD' for c in i['components'])),None); check('package has game+drink components',pkg is not None and any(c['compType']=='DRINK_CARD' for c in pkg['components']),str(pkg)[:300])
 # Grant cards and establish isolated battle
 call(a,'POST','/api/v1/players/1005204/item-adjustments',{'itemId':1201,'direction':'CREDIT','quantity':3,'expireDays':30,'reason':'asset smoke'},admin,{'Idempotency-Key':'asset-game-'+suffix})
 call(a,'POST','/api/v1/players/1005204/item-adjustments',{'itemId':1003,'direction':'CREDIT','quantity':2000,'expireDays':None,'reason':'asset smoke'},admin,{'Idempotency-Key':'asset-drink-'+suffix})
 g0,dr0,_=amounts(a,admin)
 s,x=call(d,'POST','/api/v1/rooms',{'name':'资产桌'+suffix,'seatCount':9},dealer); room=x['data']['id']
 s,x=call(d,'POST','/api/v1/battles',{'templateId':4,'roomIds':[room],'name':'资产赛'+suffix,'openTime':'2026-12-11 10:00:00','startTime':'2026-12-11 20:00:00'},dealer); bid=x['data']['battle']['id']; tid=x['data']['tables'][0]['id']
 call(d,'POST',f'/api/v1/battles/{bid}/open-seating',t=dealer)
 s,x=call(d,'POST',f'/api/v1/battles/{bid}/players',{'sid':'1005204'},dealer); check('battle join',s==200,str(x))
 g1,dr1,_=amounts(a,admin); check('join deducts exactly one game card',g1==g0-1,f'{g0}->{g1}'); check('join does not deduct drink card',dr1==dr0,f'{dr0}->{dr1}')
 call(d,'POST',f'/api/v1/battles/{bid}/players/1005204/seat',{'tableId':tid,'seatNo':1},dealer)
 # Customer self-service drink order after seating
 subprocess=None
 import subprocess as sp
 phone='13800000000'; sp.run(['docker','exec','somtop-redis-local','redis-cli','DEL',f'sms:cooldown:1:{phone}',f'sms:1:{phone}'],stdout=sp.DEVNULL)
 call(c,'POST','/api/v1/customer/auth/sms',{'storeId':11,'phone':phone}); s,x=call(c,'POST','/api/v1/customer/auth/login',{'storeId':11,'phone':phone,'code':'123456'}); check('customer login',s==200,str(x)); ct=x['data']['accessToken']
 s,x=call(c,'POST','/api/v1/customer/orders',{'items':[{'itemId':1004,'skuId':2004,'quantity':1}],'deliveryType':'SEAT','deliveryPosition':'资产验收','remark':'asset smoke'},ct,{'Idempotency-Key':'asset-order-'+suffix}); check('drink order creates',s==200 and x['data']['order']['status']==1,str(x)[:300])
 g2,dr2,_=amounts(a,admin); check('drink order deducts drink card',dr2<dr1,f'{dr1}->{dr2}'); check('drink order does not deduct game card',g2==g1,f'{g1}->{g2}')
 # Admin card adjustment API stays explicit
 s,x=call(a,'POST','/api/v1/players/1005204/item-adjustments',{'itemId':1201,'direction':'CREDIT','quantity':2,'expireDays':30,'reason':'asset smoke'},admin,{'Idempotency-Key':'asset-game2-'+suffix}); check('game card adjust',s==200 and any(b['itemType']=='GAME_CARD' for b in x['data']['itemBatches']),str(x)[:300])
 s,x=call(a,'POST','/api/v1/players/1005204/item-adjustments',{'itemId':1003,'direction':'CREDIT','quantity':1000,'expireDays':None,'reason':'asset smoke'},admin,{'Idempotency-Key':'asset-drink2-'+suffix}); check('drink card adjust',s==200 and any(b['itemType']=='DRINK_CARD' for b in x['data']['itemBatches']),str(x)[:300])
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
