#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M6 荷官端 API 冒烟：登录/概况/工时/比赛/订单/玩家/权限边界。"""
import json, os, sys, urllib.error, urllib.request, http.cookiejar
BASE = os.environ.get("BASE_URL", "http://127.0.0.1:8080").rstrip("/")
passed = 0
def check(name, cond, detail=""):
    global passed
    if not cond: raise AssertionError(f"{name} FAILED {detail}")
    passed += 1; print(f"  PASS  {name}")
def client():
    jar = http.cookiejar.CookieJar(); return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar)), jar
def call(o, method, path, body=None, token=None):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(BASE + path, data=data, method=method); req.add_header("Content-Type", "application/json")
    if token: req.add_header("Authorization", "Bearer " + token)
    try:
        with o.open(req, timeout=15) as r:
            raw = r.read().decode(); return r.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        raw = e.read().decode()
        try: return e.code, json.loads(raw) if raw else None
        except Exception: return e.code, {"raw": raw}

def main():
    print(f"M6 smoke @ {BASE}")
    d, _ = client()
    s, x = call(d, "POST", "/api/v1/auth/login", {"tenantCode": "somtop", "username": "dealer", "password": "dealer123", "terminal": "dealer"})
    check("dealer login", s == 200 and x["data"]["user"]["audience"] == "dealer", str(x))
    t = x["data"]["accessToken"]
    s, x = call(d, "GET", "/api/v1/dealer/overview", token=t)
    check("dealer overview denied", s == 403, str(x))
    owner, _ = client()
    s, x = call(owner, "POST", "/api/v1/auth/login", {"tenantCode": "somtop", "username": "admin", "password": "admin123"})
    check("owner login", s == 200, str(x)); ot = x["data"]["accessToken"]
    s, x = call(owner, "GET", "/api/v1/dealer/overview?period=today", token=ot)
    check("overview", s == 200 and all(k in x["data"] for k in ("packageSalesCent", "packageOrders", "gameCardsConsumed", "drinkCardUnitsConsumed", "activeBattles", "workMinutes")), str(x))
    s, x = call(d, "GET", "/api/v1/dealer/work-logs", token=t)
    check("work logs", s == 200 and isinstance(x["data"], list), str(x))
    s, x = call(d, "GET", "/api/v1/battle-templates", token=t)
    check("templates", s == 200 and len(x["data"]) >= 3, str(x))
    s, x = call(d, "GET", "/api/v1/rooms", token=t)
    check("rooms", s == 200 and len(x["data"]) >= 3, str(x))
    s, x = call(d, "GET", "/api/v1/battles?page=1&pageSize=10", token=t)
    check("battle list", s == 200 and "rows" in x["data"], str(x))
    s, x = call(d, "GET", "/api/v1/orders?page=1&pageSize=10", token=t)
    check("order list", s == 200 and "rows" in x["data"], str(x))
    s, x = call(d, "GET", "/api/v1/players?page=1&pageSize=10", token=t)
    check("player list", s == 200 and x["data"]["total"] >= 1, str(x))
    s, x = call(d, "GET", "/api/v1/players/1005204/assets", token=t)
    check("player assets", s == 200 and "wallet" in x["data"], str(x))
    for path, name in [("/api/v1/roles", "roles"), ("/api/v1/audit-logs", "audit"), ("/api/v1/system/ping", "system"), ("/api/platform/v1/tenants", "platform")]:
        s, x = call(d, "GET", path, token=t)
        check(f"dealer {name} 403", s == 403, str(x))
    print(f"\nALL PASS: {passed} assertions")
    return 0
if __name__ == "__main__":
    try: sys.exit(main())
    except AssertionError as e:
        print("\nFAILED:", e); sys.exit(1)
