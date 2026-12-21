#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""设计重构配套业务冒烟：后台看板/设置/公告/工时/榜单/门店 Logo/Rebuy 上限。"""
import json, os, sys, time, urllib.error, urllib.request, http.cookiejar
BASE=os.environ.get('BASE_URL','http://127.0.0.1:8080').rstrip('/')
passed=0
def check(n,c,d=''):
    global passed
    if not c: raise AssertionError(f'{n} FAILED {d}')
    passed+=1; print('  PASS ',n)
def client():
    jar=http.cookiejar.CookieJar(); return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar)),jar
def call(o,m,p,b=None,t=None,h=None,token=None):
    if token: t=token
    data=None if b is None else json.dumps(b).encode(); req=urllib.request.Request(BASE+p,data=data,method=m); req.add_header('Content-Type','application/json')
    if t: req.add_header('Authorization','Bearer '+t)
    for k,v in (h or {}).items(): req.add_header(k,v)
    try:
        with o.open(req,timeout=15) as r:
            raw=r.read().decode(); return r.status,(json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        raw=e.read().decode()
        try: return e.code,json.loads(raw) if raw else None
        except Exception: return e.code,{'raw':raw}

def release_assignments(o, token):
    s, x = call(o, "GET", "/api/v1/battles?page=1&pageSize=100", token=token)
    for b in (x or {}).get("data", {}).get("rows", []):
        s, board = call(o, "GET", f"/api/v1/battles/{b['id']}/table-assignments", token=token)
        for row in (board or {}).get("data", {}).get("assignments", []):
            if row.get("active"):
                call(o, "POST", f"/api/v1/battles/{b['id']}/tables/{row['tableId']}/revoke", {"reason":"smoke cleanup"}, token)

def main():
    print(f'redesign smoke @ {BASE}'); a,_=client(); d,_=client(); c,_=client()
    s,x=call(a,'POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'admin','password':'admin123'}); check('admin login',s==200); at=x['data']['accessToken']
    s,x=call(a,'GET','/api/v1/admin/dashboard',token=at); check('dashboard',s==200 and 'revenueCent' in x['data'] and 'settings' in x['data'],str(x))
    s,x=call(a,'PUT','/api/v1/admin/store-settings',{'rebuyLimit':1},at); check('settings save',s==200 and x['data']['rebuyLimit']==1,str(x))
    s,x=call(a,'PUT','/api/v1/admin/store-logo',{'logoUrl':''},at); check('logo save',s==200,str(x))
    s,x=call(a,'POST','/api/v1/notices',{'title':'重构冒烟公告','type':'NORMAL','body':'用于验证','imgUrl':'/uploads/notice-smoke.png','sort':1,'enabled':True},at); check('notice create',s==200,str(x)); nid=x['data']['id']
    s,x=call(a,'GET','/api/v1/admin/work-logs',token=at); check('work logs',s==200 and isinstance(x['data'],list),str(x))
    s,x=call(a,'GET','/api/v1/rank/overview',token=at); check('rank overview',s==200 and len(x['data']['rankings'])>=1,str(x))
    check('ranking tierName','tierName' in x['data']['rankings'][0],str(x))
    s,x=call(a,'GET','/api/v1/users',token=at); check('users',s==200 and len(x['data'])>=3,str(x))
    s,x=call(a,'GET','/api/v1/roles',token=at); check('roles',s==200 and len(x['data'])>=4,str(x))
    # 顾客首页读取公告
    call(c,'POST','/api/v1/customer/auth/sms',{'storeId':11,'phone':'13800000000'})
    s,x=call(c,'POST','/api/v1/customer/auth/login',{'storeId':11,'phone':'13800000000','code':'123456'}); ct=x['data']['accessToken']
    s,x=call(c,'GET','/api/v1/customer/home',token=ct); check('home notices',s==200 and any(n['title']=='重构冒烟公告' for n in x['data']['notices']),str(x))
    s,x=call(a,'DELETE',f'/api/v1/notices/{nid}',token=at); check('notice delete',s==200,str(x))
    # H5 游戏卡 Rebuy 契约
    suffix=time.strftime('%H%M%S')
    s,x=call(a,'POST','/api/v1/players/1005204/item-adjustments',{'itemId':1201,'direction':'CREDIT','quantity':5,'expireDays':30,'reason':'redesign H5'},at,{'Idempotency-Key':'redesign-gift-'+suffix}); check('game cards grant',s==200,str(x))
    dl,_=client(); s,x=call(dl,'POST','/api/v1/auth/login',{'tenantCode':'somtop','username':'dealer','password':'dealer123','terminal':'dealer'}); dt=x['data']['accessToken']
    s,x=call(dl,'POST','/api/v1/rooms',{'name':'重构桌'+suffix,'seatCount':9},dt); room=x['data']['id']
    s,x=call(dl,'POST','/api/v1/battles',{'templateId':4,'roomIds':[room],'name':'重构赛'+suffix,'openTime':'2026-12-10 10:00:00','startTime':'2026-12-10 20:00:00'},dt); bid=x['data']['battle']['id']; tid=x['data']['tables'][0]['id']
    call(dl,'POST',f'/api/v1/battles/{bid}/open-seating',token=dt)
    call(dl,'POST',f'/api/v1/battles/{bid}/players',{'sid':'1005204'},dt)
    call(dl,'POST',f'/api/v1/battles/{bid}/players/1005204/seat',{'tableId':tid,'seatNo':1},dt)
    call(a,'POST','/api/v1/players/1005205/item-adjustments',{'itemId':1201,'direction':'CREDIT','quantity':2,'expireDays':30,'reason':'redesign second player'},at,{'Idempotency-Key':'redesign-second-'+suffix})
    call(dl,'POST',f'/api/v1/battles/{bid}/players',{'sid':'1005205'},dt)
    call(dl,'POST',f'/api/v1/battles/{bid}/players/1005205/seat',{'tableId':tid,'seatNo':2},dt)
    call(dl,'POST',f'/api/v1/battles/{bid}/start',token=dt)
    release_assignments(a,at)
    s,x=call(dl,'POST',f'/api/v1/battles/{bid}/tables/{tid}/claim',token=dt); check('table claim',s==200,str(x))
    s,x=call(dl,'POST',f'/api/v1/battles/{bid}/players/1005204/chips-zero',{'tableId':tid},dt,{'Idempotency-Key':'redesign-zero-'+suffix}); check('chips zero',s==200,str(x))
    s,x=call(dl,'POST',f'/api/v1/battles/{bid}/players/1005204/rebuy',{'tableId':tid},dt,{'Idempotency-Key':'redesign-rebuy-'+suffix}); check('rebuy first',s==200,str(x))
    print(f'\nALL PASS: {passed} assertions'); return 0
if __name__=='__main__':
    try: sys.exit(main())
    except AssertionError as e: print('\nFAILED:',e); sys.exit(1)
