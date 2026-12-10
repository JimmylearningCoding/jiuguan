#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""二维码/座位码冒烟：门店码、单座码、整桌 ZIP、数据库 URL、顾客查座。"""
import io, json, os, sys, zipfile, urllib.error, urllib.request, http.cookiejar
BASE=os.environ.get('BASE_URL','http://127.0.0.1:8080').rstrip('/'); passed=0
ROOM=os.environ.get('ROOM_ID','1')
SEAT=os.environ.get('SEAT_NO','1')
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
  with o.open(req,timeout=20) as r: return r.status,r.read(),dict(r.headers)
 except urllib.error.HTTPError as e: return e.code,e.read(),dict(e.headers)
def login(o,u,p,mfa=None):
 b={'tenantCode':'somtop','username':u,'password':p}
 s,raw,h=call(o,'POST','/api/v1/auth/login',b); d=json.loads(raw); assert s==200,(s,d); return d['data']['accessToken']
def main():
 global ROOM, SEAT
 print('qr/sms smoke'); a=client(); t=login(a,'hzmm','34341234')
 # 动态找一场进行中比赛和已落座座位，避免依赖固定房间
 s,raw,h=call(a,'GET','/api/v1/battles?status=1',t=t)
 SEAT=str(SEAT)
 battles=json.loads(raw).get('data',{}).get('rows',[]) if s==200 else []
 if battles:
  s2,raw2,h2=call(a,'GET',f"/api/v1/battles/{battles[0]['id']}",t=t)
  det=json.loads(raw2).get('data',{}) if s2==200 else {}
  tables=det.get('tables') or []
  players=[p for p in (det.get('players') or []) if p.get('seatNo')]
  if tables: ROOM=str(tables[0]['roomId'])
  if players: SEAT=str(players[0]['seatNo'])
 s,raw,h=call(a,'GET','/api/v1/admin/qrcodes/store',t=t)
 check('store qr png',s==200 and raw[:8]==b'\x89PNG\r\n\x1a\n' and h.get('Content-Type','').startswith('image/png'),str((s,h)))
 s,raw,h=call(a,'GET',f'/api/v1/admin/qrcodes/seat?roomId={ROOM}&seatNo={SEAT}&env=local',t=t)
 check('seat qr png',s==200 and raw[:8]==b'\x89PNG\r\n\x1a\n',str((s,h)))
 s,raw,h=call(a,'GET',f'/api/v1/admin/qrcodes/room/{ROOM}/zip?env=local',t=t)
 check('room zip',s==200 and raw[:2]==b'PK',str((s,h)))
 z=zipfile.ZipFile(io.BytesIO(raw)); names=z.namelist(); check('room zip 9 seats',len(names)==9,str(names))
 s,raw,h=call(a,'GET',f'/api/v1/admin/qrcodes/seats?roomId={ROOM}',t=t)
 rows=json.loads(raw)['data']; check('seat qr rows',len(rows)>=9,str(rows)[:200]); check('seat url content',any(f'roomId={ROOM}' in str(x.get('qrUrl')) and f'seatNo={SEAT}' in str(x.get('qrUrl')) for x in rows),str(rows)[:300])
 # customer login / seat lookup (QR target API)
 c=client(); call(c,'POST','/api/v1/customer/auth/sms',{'storeId':11,'phone':'13800000000'})
 s,raw,h=call(c,'POST','/api/v1/customer/auth/login',{'storeId':11,'phone':'13800000000','code':'123456'}); ct=json.loads(raw)['data']['accessToken']
 s,raw,h=call(c,'GET',f'/api/v1/customer/seat?roomId={ROOM}&seatNo={SEAT}',t=ct); d=json.loads(raw)['data']
 check('customer seat lookup',s==200 and d.get('found') is True,str(d))
 # local SMS debug still works
 s,raw,h=call(c,'POST','/api/v1/customer/auth/sms',{'storeId':11,'phone':'13800000000'}); d=json.loads(raw)
 check('local sms debug',s==200 and d.get('data',{}).get('debugCode')=='123456',str(d))
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
