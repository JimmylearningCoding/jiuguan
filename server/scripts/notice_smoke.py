#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""公告管理：字段/类型/状态/正文2/备注/外部URL/顾客首页海报与生效过滤。"""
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
 print('notice smoke'); a=client(); c=client()
 s,x=call(a,'POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'hzmm','password':'34341234'}); check('login',s==200,str(x)); t=x['data']['accessToken']
 s,x=call(a,'GET','/api/v1/notices',t=t); check('list',s==200 and isinstance(x['data'],list),str(x)); check('list fields',all(k in x['data'][0] for k in ['content','content2','url','remark','type','status','createdAt']) if x['data'] else True,str(x)[:300])
 suffix=time.strftime('%H%M%S'); title='公告冒烟'+suffix
 body={'title':title,'type':1,'status':0,'sort':5,'expireTime':'2027-12-31T23:59','content':'正文一','content2':'正文二','url':'https://example.com/notice','remark':'运营备注','imgUrl':'/uploads/notice-smoke.png'}
 s,x=call(a,'POST','/api/v1/notices',{**body,'imgUrl':''},t); check('reject missing image',s==400,str(x))
 s,x=call(a,'POST','/api/v1/notices',body,t); check('create',s==200,str(x)); nid=x['data']['id']
 s,x=call(a,'GET','/api/v1/notices',t=t); row=[n for n in x['data'] if n['id']==nid][0]
 check('type activity',row['type']==1 and row['typeLabel']=='活动角标',str(row))
 check('status active',row['status']==0,str(row))
 check('content2',row['content2']=='正文二',str(row))
 check('remark',row['remark']=='运营备注',str(row))
 check('external url',row['url']=='https://example.com/notice',str(row))
 # customer home sees active notice
 call(c,'POST','/api/v1/customer/auth/sms',{'storeId':11,'phone':'13800000000'})
 s,x=call(c,'POST','/api/v1/customer/auth/login',{'storeId':11,'phone':'13800000000','code':'123456'}); ct=x['data']['accessToken']
 s,x=call(c,'GET','/api/v1/customer/home',t=ct); check('home active',s==200 and any(n['title']==title for n in x['data']['notices']),str(x))
 poster=next(n for n in x['data']['notices'] if n['title']==title)
 check('home poster fields',set(poster)=={'id','title','imageUrl'} and poster['imageUrl']==body['imgUrl'],str(poster))
 s,x=call(c,'GET','/api/v1/customer/public/home?storeId=11')
 check('public home poster',s==200 and any(n==poster for n in x['data']['notices']),str(x))
 # disable
 s,x=call(a,'PUT',f'/api/v1/notices/{nid}',{**body,'status':1},t); check('update status',s==200,str(x))
 s,x=call(c,'GET','/api/v1/customer/home',t=ct); check('home filters disabled',s==200 and not any(n['title']==title for n in x['data']['notices']),str(x))
 # delete
 s,x=call(a,'DELETE',f'/api/v1/notices/{nid}',t=t); check('delete',s==200,str(x))
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
