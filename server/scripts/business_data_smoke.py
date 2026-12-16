#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""经营数据汇总：统计卡片、趋势、当前资产、票卡消耗、榜单/明细。"""
import json, os, sys, urllib.error, urllib.request, http.cookiejar
BASE=os.environ.get('BASE_URL','http://127.0.0.1:8080').rstrip('/'); passed=0
def check(n,c,d=''):
 global passed
 if not c: raise AssertionError(f'{n} FAILED {d}')
 passed+=1; print('  PASS ',n)
def client():
 jar=http.cookiejar.CookieJar(); return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
def main():
 print('business data smoke'); a=client()
 s,raw=None,None
 req=urllib.request.Request(BASE+'/api/v1/auth/login',data=json.dumps({'tenantCode':'somtop','username':'hzmm','password':'34341234'}).encode(),method='POST'); req.add_header('Content-Type','application/json')
 with a.open(req,timeout=15) as r: login=json.loads(r.read().decode())
 check('login',login.get('code')==0,str(login)); t=login['data']['accessToken']
 req=urllib.request.Request(BASE+'/api/v1/business-data/summary?start=2026-12-01&end=2026-12-09',method='GET'); req.add_header('Authorization','Bearer '+t)
 with a.open(req,timeout=20) as r: x=json.loads(r.read().decode())
 check('summary api',x.get('code')==0 and 'summary' in x['data'],str(x)[:300]); d=x['data']; sm=d['summary']
 check('summary fields',all(k in sm for k in ['receiptsCent','netReceiptsCent','consumptionCent','gameCardNetCount','drinkCardNetUnits']),str(sm)[:300])
 check('trend',len(d.get('trend',[]))==9,str(len(d.get('trend',[]))))
 check('current assets',all(k in d.get('currentAssets',{}) for k in ['principalCent','availableCent','gameCardCount','drinkCardUnits','debtCent']),str(d.get('currentAssets',{}))[:300])
 check('asset consumption',isinstance(d.get('assetConsumption'),list),str(d.get('assetConsumption'))[:300])
 check('fund details',isinstance(d.get('fundDetails'),list),str(d.get('fundDetails'))[:300])
 check('player filter mode',d.get('playerFilter',{}).get('mode')=='ALL',str(d.get('playerFilter'))[:200])
 check('rankings',isinstance(d.get('rankings'),list),str(d.get('rankings'))[:300])
 check('details',isinstance(d.get('details'),list),str(d.get('details'))[:300])
 check('rules',len(d.get('rules',[]))>0,str(d.get('rules'))[:300])
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
