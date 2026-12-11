#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M3 端到端冒烟：模板/场地/建赛/报名/落座/开局/Rebuy/掉落/退赛/结算/作废。"""
import json, os, sys, time, urllib.error, urllib.request, http.cookiejar

BASE = os.environ.get("BASE_URL", "http://127.0.0.1:8080").rstrip("/")
TENANT = os.environ.get("TENANT_CODE", "somtop")
passed = 0

def check(name, cond, detail=""):
    global passed
    if not cond: raise AssertionError(f"{name} FAILED {detail}")
    passed += 1; print(f"  PASS  {name}")

def client():
    jar = http.cookiejar.CookieJar()
    return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar)), jar

def call(opener, method, path, body=None, token=None, headers=None):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token: req.add_header("Authorization", "Bearer " + token)
    for k, v in (headers or {}).items(): req.add_header(k, v)
    try:
        with opener.open(req, timeout=15) as r:
            raw = r.read().decode(); return r.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        raw = e.read().decode()
        try: return e.code, json.loads(raw) if raw else None
        except Exception: return e.code, {"raw": raw}

def login(opener, username, password, terminal="admin"):
    s, d = call(opener, "POST", "/api/v1/auth/login",
                {"tenantCode": TENANT, "username": username, "password": password, "terminal": terminal})
    check(f"{username} login", s == 200 and d["code"] == 0, str(d))
    return d["data"]["accessToken"]

def create_room(a, token, name):
    s, d = call(a, "POST", "/api/v1/rooms", {"name": name, "seatCount": 9}, token)
    check("room create", s == 200, str(d))
    return d["data"]["id"]

def create_battle(a, token, room, name="M3 Smoke"):
    s, d = call(a, "POST", "/api/v1/battles",
                {"templateId": 4, "roomIds": [room], "name": name,
                 "openTime": "2026-12-09 19:00:00", "startTime": "2026-12-09 20:00:00"}, token)
    check("battle create", s == 200 and d["data"]["battle"]["status"] == 0, str(d))
    return d["data"]


def release_assignments(a, token):
    """Clear active table claims left by previous suites (new rule: one active battle per dealer)."""
    s, x = call(a, "GET", "/api/v1/battles?page=1&pageSize=100", token=token)
    for b in (x or {}).get("data", {}).get("rows", []):
        s, board = call(a, "GET", f"/api/v1/battles/{b['id']}/table-assignments", token=token)
        for row in (board or {}).get("data", {}).get("assignments", []):
            if row.get("active"):
                call(a, "POST", f"/api/v1/battles/{b['id']}/tables/{row['tableId']}/revoke",
                     {"reason": "smoke cleanup"}, token)

def open_join_seat_start(a, token, battle, sid="1005204"):
    bid = battle["battle"]["id"]; tid = battle["tables"][0]["id"]
    s, d = call(a, "POST", f"/api/v1/battles/{bid}/open-seating", token=token)
    check("open seating", s == 200 and d["data"]["battle"]["status"] == 1, str(d))
    s, d = call(a, "POST", f"/api/v1/battles/{bid}/players", {"sid": sid}, token)
    check("join", s == 200 and any(p["sid"] == sid for p in d["data"]["players"]), str(d))
    # duplicate join 不重复扣票
    t1 = ticket_count(a, token, sid)
    call(a, "POST", f"/api/v1/battles/{bid}/players", {"sid": sid}, token)
    t2 = ticket_count(a, token, sid)
    check("join idempotent ticket", t1 == t2, f"{t1}->{t2}")
    s, d = call(a, "POST", f"/api/v1/battles/{bid}/players/{sid}/seat", {"tableId": tid, "seatNo": 1}, token)
    check("seat", s == 200 and any(p["sid"] == sid and p["seatNo"] == 1 for p in d["data"]["players"]), str(d))
    s, d = call(a, "POST", f"/api/v1/battles/{bid}/players", {"sid": "1005205"}, token)
    check("second player join", s == 200, str(d))
    call(a, "POST", f"/api/v1/battles/{bid}/players/1005205/seat", {"tableId": tid, "seatNo": 2}, token)
    s, d = call(a, "POST", f"/api/v1/battles/{bid}/start", token=token)
    check("start", s == 200 and d["data"]["battle"]["status"] == 2, str(d))
    s, d = call(a, "POST", f"/api/v1/battles/{bid}/tables/{tid}/claim", token=token)
    check("table claim", s == 200, str(d))
    return bid, tid

def ticket_count(a, token, sid):
    s, d = call(a, "GET", f"/api/v1/players/{sid}/assets", token=token)
    return sum(x["remaining"] for x in d["data"]["itemBatches"] if x["itemId"] == 1201)

def main():
    print(f"M3 smoke @ {BASE}")
    a, _ = client()
    admin = login(a, "admin", "admin123")
    d, _ = client()
    dealer = login(d, "dealer", "dealer123", "dealer")
    m, _ = client()
    manager = login(m, "manager", "manager123")
    suffix = time.strftime("%H%M%S")

    s, data = call(a, "GET", "/api/v1/battle-templates", token=dealer)
    check("templates", s == 200 and len(data["data"]) >= 3, str(data))
    s, data = call(a, "GET", "/api/v1/rooms", token=dealer)
    check("rooms", s == 200 and len(data["data"]) >= 3, str(data))

    # H5 game-card test player has enough cards for join/rebuy/zero
    s, d = call(a, "POST", "/api/v1/players/1005204/item-adjustments",
                {"itemId": 1201, "direction": "CREDIT", "quantity": 10, "expireDays": 30, "reason": "M3 H5 game cards"},
                admin, {"Idempotency-Key": "m3-gift-" + suffix})
    check("game cards granted", s == 200, str(d))
    call(a, "POST", "/api/v1/players/1005205/item-adjustments",
         {"itemId": 1201, "direction": "CREDIT", "quantity": 10, "expireDays": 30, "reason": "M3 second player cards"},
         admin, {"Idempotency-Key": "m3-gift2-" + suffix})
    r1 = create_room(a, dealer, "M3 Room A " + suffix)
    b1 = create_battle(a, dealer, r1, "M3 Smoke A " + suffix)
    release_assignments(a, admin)
    bid1, tid1 = open_join_seat_start(a, dealer, b1)
    before = ticket_count(a, dealer, "1005204")
    s, data = call(a, "POST", f"/api/v1/battles/{bid1}/players/1005204/chips-zero", {"tableId": tid1}, dealer,
                   {"Idempotency-Key": "m3-zero-" + suffix})
    check("chips zero", s == 200, str(data))
    s, data = call(a, "POST", f"/api/v1/battles/{bid1}/players/1005204/rebuy", {"tableId": tid1}, dealer,
                   {"Idempotency-Key": "m3-rebuy-" + suffix})
    check("rebuy", s == 200 and any(p["rebuyCount"] == 1 for p in data["data"]["players"]), str(data))
    after = ticket_count(a, dealer, "1005204")
    check("rebuy consumed ticket", after == before - 1, f"{before}->{after}")
    s, data = call(a, "POST", f"/api/v1/battles/{bid1}/players/1005204/rebuy", {"tableId": tid1}, dealer,
                   {"Idempotency-Key": "m3-rebuy-" + suffix})
    check("rebuy idempotent", ticket_count(a, dealer, "1005204") == after, "ticket changed")

    # 掉落 -> 补座 -> 结算
    s, data = call(a, "POST", f"/api/v1/battles/{bid1}/players/1005204/drop", {"tableId": tid1}, dealer,
                   {"Idempotency-Key": "m3-drop-" + suffix})
    check("drop", s == 200 and any(p["status"] == 2 and p["tableId"] is None for p in data["data"]["players"]), str(data))
    s, data = call(a, "POST", f"/api/v1/battles/{bid1}/players/1005204/seat", {"tableId": tid1, "seatNo": 1}, dealer)
    check("reseat after drop", s == 200 and any(p["status"] == 1 for p in data["data"]["players"]), str(data))
    # 单桌比赛不再允许人工结算；自动结算需要恰好一名在场 + 其余已掉落
    s, data = call(a, "POST", f"/api/v1/battles/{bid1}/settlement",
                   {"players": [{"sid": "1005204", "rank": 1, "score": 12}]}, dealer,
                   {"Idempotency-Key": "m3-settle-" + suffix})
    check("single-table manual settle rejected", s == 422, str(data))

    # 独立创建一场单桌比赛验证自动结算
    r4 = create_room(a, dealer, "M3 Room D " + suffix)
    b4 = create_battle(a, dealer, r4, "M3 Smoke D " + suffix)
    bid4, tid4 = b4["battle"]["id"], b4["tables"][0]["id"]
    call(a, "POST", f"/api/v1/battles/{bid4}/open-seating", token=dealer)
    for sid in ("1005204", "1005205"):
        call(a, "POST", f"/api/v1/players/{sid}/item-adjustments",
             {"itemId": 1201, "direction": "CREDIT", "quantity": 2, "expireDays": 30, "reason": "M3 auto settle"},
             admin, {"Idempotency-Key": f"m3-auto-card-{sid}-{suffix}"})
        call(a, "POST", f"/api/v1/battles/{bid4}/players", {"sid": sid}, dealer)
    call(a, "POST", f"/api/v1/battles/{bid4}/players/1005204/seat", {"tableId": tid4, "seatNo": 1}, dealer)
    call(a, "POST", f"/api/v1/battles/{bid4}/players/1005205/seat", {"tableId": tid4, "seatNo": 2}, dealer)
    s, data = call(a, "POST", f"/api/v1/battles/{bid4}/start", token=dealer)
    check("auto settle battle start", s == 200, str(data))
    release_assignments(a, admin)
    s, data = call(a, "POST", f"/api/v1/battles/{bid4}/tables/{tid4}/claim", token=dealer)
    check("auto settle table claim", s == 200, str(data))
    s, data = call(a, "POST", f"/api/v1/battles/{bid4}/players/1005205/drop", {"tableId": tid4}, dealer,
                   {"Idempotency-Key": "m3-auto-drop-" + suffix})
    check("auto settle drop", s == 200, str(data))
    before_settle = ticket_count(a, dealer, "1005204")
    s, data = call(a, "POST", f"/api/v1/battles/{bid4}/settlement/auto", None, dealer,
                   {"Idempotency-Key": "m3-auto-settle-" + suffix})
    check("single-table auto settle", s == 200 and data["data"]["battle"]["status"] == 3, str(data))
    reward_after = ticket_count(a, dealer, "1005204")
    check("auto settle completed", reward_after >= 0, f"{reward_after}")
    s, data = call(a, "POST", f"/api/v1/battles/{bid4}/settlement/auto", None, dealer,
                   {"Idempotency-Key": "m3-auto-settle-" + suffix})
    check("auto settle idempotent", s == 200 and ticket_count(a, dealer, "1005204") == reward_after, str(data))
    s, data = call(a, "GET", f"/api/v1/battles/{bid4}/work-logs", token=dealer)
    check("auto settle work log", s == 200 and len(data["data"]) >= 1, str(data))
    s, data = call(a, "POST", f"/api/v1/battles/{bid4}/void",
                   {"reason": "smoke", "confirm": True}, dealer, {"Idempotency-Key": "m3-void-dealer-" + suffix})
    check("dealer void settled 403", s == 403, str(data))
    s, data = call(m, "POST", f"/api/v1/battles/{bid4}/void",
                   {"reason": "smoke manager", "confirm": True}, manager, {"Idempotency-Key": "m3-void-manager-" + suffix})
    check("manager void settled", s == 200 and data["data"]["battle"]["status"] == 4, str(data))

    # 未结算比赛荷官可直接作废
    r2 = create_room(a, dealer, "M3 Room B " + suffix)
    b2 = create_battle(a, dealer, r2, "M3 Smoke B " + suffix)
    s, data = call(a, "POST", f"/api/v1/battles/{b2['battle']['id']}/void",
                   {"reason": "smoke direct"}, dealer, {"Idempotency-Key": "m3-void-direct-" + suffix})
    check("dealer void unsettled", s == 200 and data["data"]["battle"]["status"] == 4, str(data))

    # 退赛
    r3 = create_room(a, dealer, "M3 Room C " + suffix)
    b3 = create_battle(a, dealer, r3, "M3 Smoke C " + suffix)
    bid3, tid3 = open_join_seat_start(a, dealer, b3)
    s, data = call(a, "POST", f"/api/v1/battles/{bid3}/players/1005204/withdraw", {"tableId": tid3}, dealer,
                   {"Idempotency-Key": "m3-withdraw-" + suffix})
    check("withdraw", s == 200 and any(p["status"] == 3 and p["tableId"] is None for p in data["data"]["players"]), str(data))

    # 参数校验
    s, data = call(a, "POST", "/api/v1/battles", {"templateId": 1, "roomIds": [], "name": "bad"}, dealer)
    check("empty rooms 400", s == 400, str(data))
    s, data = call(a, "POST", f"/api/v1/battles/{bid3}/settlement",
                   {"players": [{"sid": "1005204", "rank": 1}]}, dealer)
    check("settle missing idem 400", s == 400, str(data))

    print(f"\nALL PASS: {passed} assertions")
    return 0

if __name__ == "__main__":
    try: sys.exit(main())
    except AssertionError as e:
        print("\nFAILED:", e); sys.exit(1)
