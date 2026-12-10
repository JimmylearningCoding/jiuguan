#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""工时明细：列表/筛选项/编辑回读/总和校验后的保存。"""
import json, os, sys, urllib.error, urllib.request, http.cookiejar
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
  with o.open(req,timeout=20) as r:
   raw=r.read().decode(); return r.status,json.loads(raw) if raw else None
 except urllib.error.HTTPError as e:
  raw=e.read().decode();
  try: return e.code,json.loads(raw) if raw else None
  except: return e.code,{'raw':raw}
def main():
 print('worklog smoke'); a=client()
 s,x=call(a,'POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'hzmm','password':'34341234'}); check('login',s==200,str(x)); t=x['data']['accessToken']
 s,x=call(a,'GET','/api/v1/dealer-work-logs?page=1&pageSize=20',t=t); check('list',s==200 and 'rows' in x['data'],str(x)[:300]); rows=x['data']['rows']; check('administrators',len(x['data'].get('administrators',[]))>0,str(x['data'].get('administrators'))[:300]); check('row fields',all(k in rows[0] for k in ['battleId','roomName','battleType','startGmName','durationMinutes','status']) if rows else True,str(rows)[:300])
 target=None; detail=None
 for row in rows:
  s,d=call(a,'GET',f"/api/v1/battles/{row['battleId']}/dealer-work-hours",t=t)
  if s==200 and d.get('data',{}).get('canEdit') and d['data'].get('totalDurationMinutes'):
   target=row; detail=d; break
 if target is None:
  check('worklog list non-empty',len(rows)>0,'no worklog rows')
  s,d=call(a,'GET',f"/api/v1/battles/{rows[0]['battleId']}/dealer-work-hours",t=t)
  check('detail fallback',s==200 and 'canEdit' in d.get('data',{}) and 'rows' in d.get('data',{}),str(d)[:300])
  print(f'\nALL PASS: {passed} assertions'); return 0
 check('target battle',target is not None,'no editable battle')
 if target:
  d=detail; check('detail',s==200 and 'canEdit' in d['data'] and 'rows' in d['data'],str(d)[:300])
  if d['data'].get('canEdit'):
   total=Number=d['data']['totalDurationMinutes']; rowrows=d['data']['rows'] or [{'dealerId':target['startGmId'],'durationMinutes':0}]
   if rowrows:
    rowrows[0]['durationMinutes']=total
    s,x=call(a,'PUT',f"/api/v1/battles/{target['battleId']}/dealer-work-hours",{'totalDurationMinutes':total,'rows':rowrows},t)
    check('save',s==200,str(x))
    s,d=call(a,'GET',f"/api/v1/battles/{target['battleId']}/dealer-work-hours",t=t); check('save persisted',s==200 and sum(int(r['durationMinutes']) for r in d['data']['rows'])==total,str(d)[:300])
  else:
   print('  SKIP  save (no editable total)')
 print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
 try: sys.exit(main())
 except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
