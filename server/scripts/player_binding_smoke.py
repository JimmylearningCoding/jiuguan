#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""顾客开卡与自动绑定：注册前开卡、注册后资产、重复开卡幂等、未绑定玩家自动绑定。"""
import json, os, random, sys, urllib.error, urllib.request, http.cookiejar
BASE=os.environ.get('BASE_URL','http://127.0.0.1:8080').rstrip('/'); passed=0
def check(n,c,d=''):
 global passed
 if not c: raise AssertionError(f'{n} FAILED {d}')
 passed+=1; print('  PASS ',n)
def client():
 jar=http.cookiejar.CookieJar(); return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
def call(o,m,p,b=None,t=None):
 data=None if b is None else json.dumps(b).encode(); r=urllib.request.Request(BASE+p,data=data,method=m); r.add_header('Content-Type','application/json')
 if t:r.add_header('Authorization','Bearer '+t)
 try:
  with urllib.request.urlopen(r,timeout=20) as x:
   raw=x.read().decode(); return x.status,json.loads(raw) if raw else None
 except urllib.error.HTTPError as e:
  raw=e.read().decode();
  try:return e.code,json.loads(raw) if raw else None
  except:return e.code,{'raw':raw}
def start_customer(o,phone):
 call(o,'POST','/api/v1/customer/auth/sms',{'storeId':11,'phone':phone})
 s,x=call(o,'POST','/api/v1/customer/auth/login',{'storeId':11,'phone':phone,'code':'123456'})
 check('new customer requires registration '+phone,s==200 and x.get('data',{}).get('registrationRequired') and not x.get('data',{}).get('accessToken'),str(x)[:220])
 return x['data']['registrationToken']
def register(o,token,nickname):
 s,x=call(o,'POST','/api/v1/customer/auth/register',{'registrationToken':token,'nickname':nickname,'avatarUrl':'/uploads/smoke-avatar.png','agreedToTerms':True})
 check('register '+nickname,s==200 and x.get('data',{}).get('accessToken'),str(x)[:220]); return x['data']['accessToken']
def main():
 print('player binding smoke'); a=client(); suffix=str(random.randint(10000000,99999999))
 s,x=call(a,'POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'admin','password':'admin123'}); check('admin login',s==200,str(x)); at=x['data']['accessToken']
 # open card before the customer finishes registration
 phone='139'+suffix
 reg=start_customer(a,phone)
 s,x=call(a,'GET','/api/v1/players/pending-customers?keyword='+phone,t=at); check('pending customer visible in admin list',s==200 and any(r['phone']==phone for r in x.get('data',[])),str(x)[:250])
 s,x=call(a,'POST','/api/v1/players/open-card',{'phone':phone,'name':'开卡冒烟'},at); check('open card before registration',s==200 and x['data']['customerId']>0,str(x)[:250]); sid=x['data']['sid']
 s,x=call(a,'GET','/api/v1/players/pending-customers?keyword='+phone,t=at); check('pending customer leaves list after open',s==200 and not any(r['phone']==phone for r in x.get('data',[])),str(x)[:250])
 ct=register(a,reg,'开卡冒烟')
 s,x=call(a,'GET','/api/v1/customer/profile',t=ct); check('registered customer sees opened asset',s==200 and x['data']['player']['sid']==sid,str(x)[:250])
 s,x=call(a,'POST','/api/v1/players/open-card',{'phone':phone,'name':'重复'},at); check('open card idempotent',s==200 and x['data']['sid']==sid,str(x)[:200])
 missing='139'+str(int(suffix)+1).zfill(8)
 s,x=call(a,'POST','/api/v1/players/open-card',{'phone':missing,'name':'无顾客'},at); check('missing customer rejected',s==404,str(x)[:200])
 # registration binds a pre-existing unlinked player with the same phone
 phone2='138'+suffix
 s,x=call(a,'POST','/api/v1/players',{'name':'自动绑定冒烟','phone':phone2},at); check('unbound player created',s==200 and not x['data'].get('customerId'),str(x)[:200]); sid2=x['data']['sid']
 reg2=start_customer(a,phone2); ct2=register(a,reg2,'自动绑定冒烟')
 s,x=call(a,'GET','/api/v1/customer/profile',t=ct2); check('registration auto binds existing player',s==200 and x['data']['player']['sid']==sid2,str(x)[:250])
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
