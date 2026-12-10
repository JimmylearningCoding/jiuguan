#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M7 顾客端 API 冒烟：登录/首页/门店/桌况/榜单/段位/资料/订单/权限边界。"""
import json, os, sys, time, urllib.error, urllib.request, http.cookiejar
BASE = os.environ.get("BASE_URL", "http://127.0.0.1:8080").rstrip("/")
passed = 0
def check(name, cond, detail=""):
    global passed
    if not cond: raise AssertionError(f"{name} FAILED {detail}")
    passed += 1; print(f"  PASS  {name}")
def client():
    jar = http.cookiejar.CookieJar(); return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar)), jar
def call(o, method, path, body=None, token=None, headers=None):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(BASE + path, data=data, method=method); req.add_header("Content-Type", "application/json")
    if token: req.add_header("Authorization", "Bearer " + token)
    for k, v in (headers or {}).items(): req.add_header(k, v)
    try:
        with o.open(req, timeout=15) as r:
            raw = r.read().decode(); return r.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        raw = e.read().decode()
        try: return e.code, json.loads(raw) if raw else None
        except Exception: return e.code, {"raw": raw}

def main():
    print(f"M7 smoke @ {BASE}")
    c, _ = client(); d, _ = client()
    suffix = time.strftime("%H%M%S")
    s, x = call(c, "POST", "/api/v1/customer/auth/sms", {"storeId": 11, "phone": "13800000000"})
    check("sms", s == 200 and x["code"] == 0, str(x))
    s, x = call(c, "POST", "/api/v1/customer/auth/login", {"storeId": 11, "phone": "13800000000", "code": "123456"})
    check("login", s == 200 and x["data"]["customer"]["id"] == 1, str(x))
    ct = x["data"]["accessToken"]

    s, x = call(c, "GET", "/api/v1/customer/home", token=ct)
    check("home", s == 200 and "store" in x["data"] and "notices" in x["data"], str(x))
    s, x = call(c, "GET", "/api/v1/customer/stores", token=ct)
    check("stores", s == 200 and len(x["data"]) >= 1, str(x))
    s, x = call(c, "GET", "/api/v1/customer/rank", token=ct)
    check("rank", s == 200 and x["data"]["score"] == 42 and len(x["data"]["tiers"]) >= 5, str(x))
    s, x = call(c, "GET", "/api/v1/customer/rankings?type=rank", token=ct)
    check("rankings", s == 200 and x["data"][0].get("isMe") is True and "sid" not in x["data"][0] and x["data"][0]["position"] == 1, str(x))
    s, x = call(c, "GET", "/api/v1/customer/rankings?type=card", token=ct)
    check("card rankings", s == 200 and all("sid" not in row for row in x["data"]), str(x))
    s, x = call(c, "GET", "/api/v1/customer/profile", token=ct)
    check("profile", s == 200 and x["data"]["player"]["sid"] == "1005204", str(x))
    s, x = call(c, "GET", "/api/v1/customer/assets/logs?type=wallet", token=ct)
    check("asset logs", s == 200 and "rows" in x["data"], str(x))
    s, x = call(c, "GET", "/api/v1/customer/debts", token=ct)
    check("debts", s == 200 and len(x["data"]) >= 1, str(x))
    s, x = call(c, "GET", "/api/v1/catalog/public", token=ct)
    check("catalog", s == 200 and len(x["data"]["items"]) >= 5, str(x))

    # 荷官创建一场开放落座比赛，顾客可见/查桌
    s, x = call(d, "POST", "/api/v1/auth/login", {"tenantCode": "somtop", "username": "dealer", "password": "dealer123", "terminal": "dealer"})
    dt = x["data"]["accessToken"]
    s, x = call(d, "POST", "/api/v1/rooms", {"name": "M7 Room " + suffix, "seatCount": 9}, dt)
    room = x["data"]["id"]
    s, x = call(d, "POST", "/api/v1/battles", {"templateId": 4, "roomIds": [room], "name": "M7 Smoke " + suffix, "openTime": "2026-12-10 10:00:00", "startTime": "2026-12-10 20:00:00"}, dt)
    bid = x["data"]["battle"]["id"]
    call(d, "POST", f"/api/v1/battles/{bid}/open-seating", token=dt)
    s, x = call(c, "GET", "/api/v1/customer/battles", token=ct)
    check("customer battles", s == 200 and any(b["id"] == bid for b in x["data"]), str(x))
    s, x = call(c, "GET", f"/api/v1/customer/battles/{bid}", token=ct)
    check("customer battle detail", s == 200 and len(x["data"]["tables"]) == 1, str(x))
    s, x = call(c, "GET", f"/api/v1/customer/seat?roomId={room}&seatNo=1", token=ct)
    check("seat lookup", s == 200 and x["data"]["found"] is True, str(x))

    # 顾客自提单
    s, x = call(c, "POST", "/api/v1/customer/orders", {"items": [{"itemId": 1004, "skuId": 2004, "quantity": 1}], "deliveryType": "PICKUP", "deliveryPosition": "顾客端"}, ct, {"Idempotency-Key": "m7-order-" + suffix})
    check("customer order safe result", (s == 200 and x["data"]["order"]["paidCent"] == 0) or s == 422, str(x))
    s, x = call(c, "GET", "/api/v1/customer/orders", token=ct)
    check("customer orders", s == 200 and x["data"]["total"] >= 1, str(x))

    # 权限边界
    for path, name in [("/api/v1/players", "players"), ("/api/v1/orders", "orders"), ("/api/v1/roles", "roles"), ("/api/platform/v1/tenants", "platform")]:
        s, x = call(c, "GET", path, token=ct)
        check(f"customer {name} 403", s == 403, str(x))

    print(f"\nALL PASS: {passed} assertions")
    return 0
if __name__ == "__main__":
    try: sys.exit(main())
    except AssertionError as e:
        print("\nFAILED:", e); sys.exit(1)
