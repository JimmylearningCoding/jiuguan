#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""顾客桌况公开页：房间列表、活动比赛、座位数、隐私字段与空桌状态。"""
import json, os, sys, urllib.error, urllib.request
BASE=os.environ.get('BASE_URL','http://127.0.0.1:8080').rstrip('/'); passed=0
def check(n,c,d=''):
 global passed
 if not c: raise AssertionError(f'{n} FAILED {d}')
 passed+=1; print('  PASS ',n)
def get(path):
 try:
  with urllib.request.urlopen(BASE+path,timeout=20) as x: return x.status,json.loads(x.read().decode())
 except urllib.error.HTTPError as e: return e.code,json.loads(e.read().decode())
def main():
 print('customer battle rooms smoke')
 s,x=get('/api/v1/customer/public/battle-rooms?storeId=11'); check('public rooms endpoint',s==200 and x.get('code')==0,str(x)[:250]); d=x.get('data',{}); rooms=d.get('rooms',[])
 check('rooms returned',bool(rooms),str(d)[:250])
 active=[r for r in rooms if r.get('status')=='ACTIVE']
 check('active room exists',bool(active),str(rooms)[:300])
 if active:
  r=active[0]; check('active room has battle/table',bool(r.get('battleId')) and bool(r.get('tableId')),str(r)[:250]); check('seats match seat count',len(r.get('seats',[]))==r.get('seatCount'),str(r)[:250]); check('empty seats can be computed',r.get('emptySeats')==r.get('seatCount')-len([s for s in r.get('seats',[]) if s.get('status')=='OCCUPIED']),str(r)[:300]); check('no phone/sid leaked',all('phone' not in s and 'sid' not in s for s in r.get('seats',[])),str(r)[:300])
 idle=[r for r in rooms if r.get('status')=='IDLE']; check('idle rooms returned',bool(idle),str(rooms)[:300])
 ten=[r for r in rooms if r.get('seatCount')==10]; check('10-seat room configured',bool(ten),str(rooms)[:300])
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
