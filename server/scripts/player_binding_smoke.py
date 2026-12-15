#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""顾客即玩家：顾客登录即生成玩家、注册补资料、同手机号玩家自动绑定，不再有开卡中间态。"""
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
 check('customer login triggers registration '+phone,s==200 and x.get('data',{}).get('registrationRequired') and x.get('data',{}).get('registrationToken'),str(x)[:220])
 return x['data']['registrationToken']
def register(o,token,nickname):
 s,x=call(o,'POST','/api/v1/customer/auth/register',{'registrationToken':token,'nickname':nickname,'avatarUrl':'/default-avatar.svg','agreedToTerms':True,'password':'SmokePass123'})
 check('register '+nickname,s==200 and x.get('data',{}).get('accessToken'),str(x)[:220]); return x['data']['accessToken']
def main():
 print('customer=player smoke'); a=client(); suffix=str(random.randint(10000000,99999999))
 s,x=call(a,'POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'admin','password':'admin123'}); check('admin login',s==200,str(x)); at=x['data']['accessToken']
 phone='139'+suffix
 reg=start_customer(a,phone)
 s,x=call(a,'GET','/api/v1/players?page=1&pageSize=50&keyword='+phone,t=at); rows=x.get('data',{}).get('rows',[]); check('customer is immediately a player',s==200 and len(rows)==1 and rows[0]['phone']==phone,str(x)[:300]); sid=rows[0]['sid']
 ct=register(a,reg,'顾客即玩家')
 s,x=call(a,'GET','/api/v1/customer/profile',t=ct); check('registered profile has same player',s==200 and x['data']['player']['sid']==sid,str(x)[:250])
 s,x=call(a,'GET','/api/v1/players?page=1&pageSize=50&keyword='+phone,t=at); rows=x.get('data',{}).get('rows',[]); check('no duplicate player after registration',len(rows)==1 and rows[0]['sid']==sid,str(x)[:250])
 # existing unlinked player with same phone is bound at login
 phone2='138'+suffix
 s,x=call(a,'POST','/api/v1/players',{'name':'自动绑定冒烟','phone':phone2},at); check('unbound player created',s==200 and not x['data'].get('customerId'),str(x)[:200]); sid2=x['data']['sid']
 reg2=start_customer(a,phone2); ct2=register(a,reg2,'自动绑定冒烟')
 s,x=call(a,'GET','/api/v1/customer/profile',t=ct2); check('customer login auto binds existing player',s==200 and x['data']['player']['sid']==sid2,str(x)[:250])
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
