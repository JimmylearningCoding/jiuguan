#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""运营总览只读验收：门店经营指标与礼包/酒卡库存字段。"""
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
 print('dashboard metrics smoke'); s,x=call('POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'admin','password':'admin123'}); check('admin login',s==200,str(x)); t=x['data']['accessToken']
 s,x=call('GET','/api/v1/admin/dashboard',t=t); check('dashboard endpoint',s==200 and x.get('code')==0,str(x)[:250]); d=x['data']
 required=['totalPlayers','activeBattles','pendingOrders','debtCent','balanceCent','todayOrders','todayBattles','currentParticipants','drinkCardStock','validGifts','giftRemaining','giftExpiring7','unrefundedClosedOrders','businessDayStart','businessDayEnd']
 check('business fields present',all(k in d for k in required),str(d)[:400])
 check('business day window',str(d.get('businessDayStart','')).endswith('06:00') and str(d.get('businessDayEnd','')).endswith('06:00'),str(d)[:200])
 check('player count numeric',isinstance(d.get('totalPlayers'),int) and d['totalPlayers']>=0,str(d)[:200])
 check('wallet balance numeric',isinstance(d.get('balanceCent'),int) and d['balanceCent']>=0,str(d)[:200])
 check('today order/battle numeric',isinstance(d.get('todayOrders'),int) and isinstance(d.get('todayBattles'),int),str(d)[:200])
 check('drink stock numeric',isinstance(d.get('drinkCardStock'),int) and d['drinkCardStock']>=0,str(d)[:200])
 check('gift counts numeric',isinstance(d.get('validGifts'),int) and isinstance(d.get('giftRemaining'),int) and isinstance(d.get('giftExpiring7'),int),str(d)[:200])
 check('expiring gifts within valid',d.get('giftExpiring7',0)<=d.get('validGifts',0),str(d)[:200])
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
