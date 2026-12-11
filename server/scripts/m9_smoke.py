#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M9 端到端冒烟：库存扣减、段位自动权益、CSV 导出、后台榜单/权限。"""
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
        with o.open(req, timeout=20) as r:
            raw = r.read().decode(); return r.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        raw = e.read().decode()
        try: return e.code, json.loads(raw) if raw else None
        except Exception: return e.code, {"raw": raw}
def login(o, username, password, terminal="admin"):
    s, x = call(o, "POST", "/api/v1/auth/login", {"tenantCode": "somtop", "username": username, "password": password, "terminal": terminal})
    check(f"{username} login", s == 200, str(x)); return x["data"]["accessToken"]
def products(o, token):
    s, x = call(o, "GET", "/api/v1/gifts/reward-products", token=token); return {p["id"]: p for p in x["data"]}


def release_assignments(o, token):
    s, x = call(o, "GET", "/api/v1/battles?page=1&pageSize=100", token=token)
    for b in (x or {}).get("data", {}).get("rows", []):
        s, board = call(o, "GET", f"/api/v1/battles/{b['id']}/table-assignments", token=token)
        for row in (board or {}).get("data", {}).get("assignments", []):
            if row.get("active"):
                call(o, "POST", f"/api/v1/battles/{b['id']}/tables/{row['tableId']}/revoke", {"reason":"smoke cleanup"}, token)

def main():
    print(f"M9 smoke @ {BASE}")
    a, _ = client(); d, _ = client()
    admin = login(a, "admin", "admin123"); dealer = login(d, "dealer", "dealer123", "dealer")
    suffix = time.strftime("%H%M%S")
    before = products(a, admin)[1]["stock"]
    s, x = call(a, "POST", "/api/v1/gifts/3/issue", {"playerSid": "1005204", "expireDays": 30}, admin, {"Idempotency-Key": "m9-issue-" + suffix})
    check("physical issue", s == 200 and x["data"]["code"].startswith("GIFT-"), str(x)); code = x["data"]["code"]
    s, x = call(d, "POST", "/api/v1/gifts/redeem", {"code": code}, dealer, {"Idempotency-Key": "m9-redeem-" + suffix})
    check("physical redeem", s == 200 and x["data"]["status"] == 1, str(x))
    after = products(a, admin)[1]["stock"]
    check("stock deducted", after == before - 1, f"{before}->{after}")

    s, x = call(a, "GET", "/api/v1/rank/overview", token=admin)
    check("rank overview", s == 200 and len(x["data"]["tiers"]) >= 5 and len(x["data"]["rankings"]) >= 3, str(x))
    s, x = call(d, "GET", "/api/v1/rank/overview", token=dealer)
    check("dealer rank overview", s == 200, str(x))
    s, x = call(d, "GET", "/api/v1/finance/reconciliation", token=dealer)
    check("dealer finance 403", s == 403, str(x))

    # 建立/开局/报名/结算，验证结算后段位权益自动入账
    s, x = call(d, "POST", "/api/v1/rooms", {"name": "M9 Room " + suffix, "seatCount": 9}, dealer)
    room = x["data"]["id"]
    s, x = call(d, "POST", "/api/v1/battles", {"templateId": 1, "roomIds": [room], "name": "M9 Smoke " + suffix, "openTime": "2026-12-09 19:00:00", "startTime": "2026-12-09 20:00:00"}, dealer)
    bid = x["data"]["battle"]["id"]; tid = x["data"]["tables"][0]["id"]
    call(d, "POST", f"/api/v1/battles/{bid}/open-seating", token=dealer)
    for sid in ("1005204", "1005205"):
        call(a, "POST", f"/api/v1/players/{sid}/item-adjustments",
             {"itemId": 1201, "direction": "CREDIT", "quantity": 2, "expireDays": 30, "reason": "M9 auto settle"},
             admin, {"Idempotency-Key": f"m9-card-{sid}-{suffix}"})
        s, x = call(d, "POST", f"/api/v1/battles/{bid}/players", {"sid": sid}, dealer)
    check("battle join", s == 200, str(x))
    call(d, "POST", f"/api/v1/battles/{bid}/players/1005204/seat", {"tableId": tid, "seatNo": 1}, dealer)
    call(d, "POST", f"/api/v1/battles/{bid}/players/1005205/seat", {"tableId": tid, "seatNo": 2}, dealer)
    call(d, "POST", f"/api/v1/battles/{bid}/start", token=dealer)
    release_assignments(a, admin)
    s, x = call(d, "POST", f"/api/v1/battles/{bid}/tables/{tid}/claim", token=dealer)
    check("battle table claim", s == 200, str(x))
    s, x = call(d, "POST", f"/api/v1/battles/{bid}/players/1005205/drop", {"tableId": tid}, dealer,
                {"Idempotency-Key": "m9-drop-" + suffix})
    check("auto settle drop", s == 200, str(x))
    s, x = call(d, "POST", f"/api/v1/battles/{bid}/settlement", {"players": [{"sid": "1005204", "rank": 1, "score": 10}]}, dealer, {"Idempotency-Key": "m9-settle-" + suffix})
    check("single-table manual settle rejected", s == 422, str(x))
    s, x = call(d, "POST", f"/api/v1/battles/{bid}/settlement/auto", None, dealer, {"Idempotency-Key": "m9-auto-settle-" + suffix})
    check("single-table auto settle", s == 200 and x["data"]["battle"]["status"] == 3, str(x))
    s, x = call(a, "GET", "/api/v1/rank/reward-logs?playerSid=1005204", token=admin)
    check("tier reward auto", s == 200 and len(x["data"]) >= 1, str(x))
    check("tier reward ticket", any(r["itemId"] == 1001 for r in x["data"]), str(x))

    # CSV
    req = urllib.request.Request(BASE + "/api/v1/finance/export?date=2026-12-09", method="GET")
    req.add_header("Authorization", "Bearer " + admin)
    with a.open(req, timeout=15) as r:
        body = r.read().decode("utf-8-sig")
        check("csv header", "paymentId,orderId" in body, body[:80])
        check("csv content type", r.headers.get("Content-Type", "").startswith("text/csv"), r.headers.get("Content-Type", ""))

    print(f"\nALL PASS: {passed} assertions")
    return 0
if __name__ == "__main__":
    try: sys.exit(main())
    except AssertionError as e:
        print("\nFAILED:", e); sys.exit(1)
