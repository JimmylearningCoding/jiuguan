#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""商品配置冒烟：品类/商品/现金价/酒卡价/规格/排序/售卖开关。"""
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
   raw=r.read().decode(); return r.status,(json.loads(raw) if raw else None)
 except urllib.error.HTTPError as e:
  raw=e.read().decode();
  try: return e.code,json.loads(raw) if raw else None
  except: return e.code,{'raw':raw}
def main():
 print('catalog smoke'); a=client(); s,x=call(a,'POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'hzmm','password':'34341234'}); check('login',s==200,str(x)); t=x['data']['accessToken']
 s,x=call(a,'GET','/api/v1/catalog',t=t); check('catalog load',s==200 and 'categories' in x['data'] and 'items' in x['data'],str(x))
 names={c['name'] for c in x['data']['categories']}
 check('live categories',{'精酿','啤酒','软饮','威士忌'}.issubset(names),str(names))
 suffix=time.strftime('%H%M%S')
 s,x=call(a,'POST','/api/v1/catalog/categories',{'name':'冒烟品类'+suffix,'sort':500,'status':1},t); check('category create',s==200,str(x)); cid=x['data']['id']
 body={'categoryId':cid,'itemType':'PRODUCT','name':'冒烟商品'+suffix,'unit':'瓶','description':'冒烟','iconUrl':'','sellStatus':1,'sort':10,'skus':[{'skuCode':'SMOKE-'+suffix,'cashPriceCent':1234,'unitsPrice':2000,'drinkCardItemId':1003}],'components':[],'optionGroups':[{'name':'杯型','selectionType':1,'values':['小杯','大杯'],'sort':10}]}
 s,x=call(a,'POST','/api/v1/catalog/items',body,t); check('item create',s==200 and x['data']['categoryId']==cid,str(x)); iid=x['data']['id']
 check('cash/units price',x['data']['skus'][0]['cashPriceCent']==1234 and x['data']['skus'][0]['unitsPrice']==2000,str(x))
 check('spec groups',x['data']['optionGroups'][0]['values']==['小杯','大杯'],str(x))
 s,x=call(a,'PATCH',f'/api/v1/catalog/items/{iid}',{**body,'sellStatus':0},t); check('item update',s==200 and x['data']['sellStatus']==0,str(x))
 s,x=call(a,'PATCH',f'/api/v1/catalog/items/{iid}/sort',{'sort':20},t); check('item sort',s==200,str(x))
 s,x=call(a,'GET','/api/v1/catalog',t=t); item=[i for i in x['data']['items'] if i['id']==iid][0]; check('item persisted sort',item['sort']==20,str(item))
 s,x=call(a,'DELETE',f'/api/v1/catalog/items/{iid}',t=t); check('item disable',s==200,str(x))
 s,x=call(a,'DELETE',f'/api/v1/catalog/categories/{cid}',t=t); check('category delete',s==200,str(x))
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
