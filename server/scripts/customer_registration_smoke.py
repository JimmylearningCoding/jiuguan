#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""顾客首次登录注册：注册凭证、头像上传、昵称/协议校验、注册后自动建零资产玩家。"""
import json, os, random, sys, urllib.error, urllib.request
BASE=os.environ.get('BASE_URL','http://127.0.0.1:8080').rstrip('/'); passed=0
def check(n,c,d=''):
 global passed
 if not c: raise AssertionError(f'{n} FAILED {d}')
 passed+=1; print('  PASS ',n)
def call(m,p,b=None,t=None):
 data=None if b is None else json.dumps(b).encode(); r=urllib.request.Request(BASE+p,data=data,method=m); r.add_header('Content-Type','application/json')
 if t:r.add_header('Authorization','Bearer '+t)
 try:
  with urllib.request.urlopen(r,timeout=20) as x:
   raw=x.read().decode(); return x.status,json.loads(raw) if raw else None
 except urllib.error.HTTPError as e:
  raw=e.read().decode();
  try:return e.code,json.loads(raw) if raw else None
  except:return e.code,{'raw':raw}
def upload(token):
 boundary='----somtop-smoke-boundary'; png=bytes.fromhex('89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c4890000000d4944415478da63f8ffff3f0005fe02fea7358b6b0000000049454e44ae426082')
 body=(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="avatar.png"\r\nContent-Type: image/png\r\n\r\n').encode()+png+f'\r\n--{boundary}--\r\n'.encode()
 r=urllib.request.Request(BASE+'/api/v1/customer/auth/avatar',data=body,method='POST'); r.add_header('Content-Type',f'multipart/form-data; boundary={boundary}'); r.add_header('X-Registration-Token',token)
 try:
  with urllib.request.urlopen(r,timeout=20) as x: return x.status,json.loads(x.read().decode())
 except urllib.error.HTTPError as e: return e.code,json.loads(e.read().decode())
def main():
 print('customer registration smoke'); phone='136'+str(random.randint(10000000,99999999))
 s,x=call('POST','/api/v1/customer/auth/sms',{'storeId':11,'phone':phone}); check('sms',s==200,str(x)[:200])
 s,x=call('POST','/api/v1/customer/auth/login',{'storeId':11,'phone':phone,'code':'123456'}); d=x.get('data',{}); check('new login requires registration',s==200 and d.get('registrationRequired') and d.get('registrationToken') and not d.get('accessToken'),str(x)[:220]); token=d['registrationToken']
 # a second login must not bypass the pending registration
 s,x=call('POST','/api/v1/customer/auth/sms',{'storeId':11,'phone':phone}); s,x=call('POST','/api/v1/customer/auth/login',{'storeId':11,'phone':phone,'code':'123456'}); d=x.get('data',{}); check('pending registration cannot be bypassed',s==200 and d.get('registrationRequired') and d.get('registrationToken') and not d.get('accessToken'),str(x)[:220]); token=d['registrationToken']
 s,x=call('POST','/api/v1/customer/auth/register',{'registrationToken':token,'nickname':'未同意','avatarUrl':'/uploads/x.png','agreedToTerms':False,'password':'SmokePass123'}); check('agreement required',s==400,str(x)[:200])
 s,x=upload(token); check('avatar upload',s==200 and x.get('data',{}).get('url'),str(x)[:220]); avatar=x['data']['url']
 s,x=call('POST','/api/v1/customer/auth/register',{'registrationToken':token,'nickname':'注册冒烟','avatarUrl':avatar,'agreedToTerms':True,'password':'SmokePass123'}); check('register succeeds',s==200 and x.get('data',{}).get('accessToken'),str(x)[:220]); ct=x['data']['accessToken']
 s,x=call('GET','/api/v1/customer/profile',t=ct); d=x.get('data',{}); check('profile saved',s==200 and d.get('customer',{}).get('nickname')=='注册冒烟' and d.get('customer',{}).get('avatarUrl')==avatar,str(x)[:300])
 check('player created on registration',bool(d.get('player',{}).get('sid')),str(x)[:300])
 check('new player has zero assets',d.get('assets',{}).get('gameCardQty')==0 and d.get('assets',{}).get('drinkCardUnits')==0,str(x)[:300])
 s,x=call('POST','/api/v1/customer/auth/sms',{'storeId':11,'phone':phone}); s,x=call('POST','/api/v1/customer/auth/login',{'storeId':11,'phone':phone,'code':'123456'}); check('existing customer logs in normally',s==200 and x.get('data',{}).get('accessToken') and not x.get('data',{}).get('registrationRequired'),str(x)[:220])
 s,x=call('POST','/api/v1/customer/auth/password-login',{'storeId':11,'phone':phone,'password':'SmokePass123'}); check('customer password login',s==200 and x.get('data',{}).get('accessToken'),str(x)[:220])
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
