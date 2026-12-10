#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M2 端到端冒烟：玩家/钱包/赠金/券卡/欠费/充值/商品套餐/顾客资产。"""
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

def login(opener):
    s, d = call(opener, "POST", "/api/v1/auth/login",
                {"tenantCode": TENANT, "username": "admin", "password": "admin123"})
    check("admin login", s == 200 and d["code"] == 0, str(d))
    return d["data"]["accessToken"]

def main():
    print(f"M2 smoke @ {BASE}")
    a, _ = client(); c, _ = client()
    token = login(a)
    h = {"Authorization": "Bearer " + token}
    suffix = time.strftime("%H%M%S")
    idem = "m2-" + suffix

    s, d = call(a, "GET", "/api/v1/players?page=1&pageSize=20", token=token)
    check("player list", s == 200 and d["data"]["total"] >= 1, str(d))

    s, d = call(a, "POST", "/api/v1/players",
                {"name": "M2 Smoke " + suffix, "phone": "139" + suffix + "0"}, token=token)
    check("player create", s == 200 and d["data"]["sid"].startswith("P"), str(d))
    sid = d["data"]["sid"]

    s, d = call(a, "GET", f"/api/v1/players/{sid}/assets", token=token)
    check("new player zero wallet", s == 200 and d["data"]["wallet"]["principalCent"] == 0, str(d))

    # 钱包：credit / idempotent / debit / overdraw / missing key
    body = {"direction": "CREDIT", "amountCent": 10000, "principalCent": 8000, "bonusCent": 2000,
            "bonusDays": 30, "reason": "M2 smoke credit"}
    s, d = call(a, "POST", f"/api/v1/players/{sid}/wallet-adjustments", body, token, {"Idempotency-Key": idem + "-w1"})
    check("wallet credit", s == 200 and d["data"]["wallet"]["principalCent"] == 8000 and d["data"]["wallet"]["bonusCent"] == 2000, str(d))
    s, d = call(a, "POST", f"/api/v1/players/{sid}/wallet-adjustments",
                {"direction": "CREDIT", "amountCent": 10000, "principalCent": 1000, "bonusCent": 1000, "reason": "bad split"},
                token, {"Idempotency-Key": idem + "-wbad"})
    check("wallet split mismatch 400", s == 400, str(d))
    s, d = call(a, "POST", f"/api/v1/players/{sid}/wallet-adjustments", body, token, {"Idempotency-Key": idem + "-w1"})
    check("wallet idempotent", d["data"]["wallet"]["principalCent"] == 8000 and d["data"]["wallet"]["bonusCent"] == 2000, str(d))
    s, d = call(a, "POST", f"/api/v1/players/{sid}/wallet-adjustments",
                {"direction": "DEBIT", "amountCent": 3000, "reason": "M2 smoke debit"}, token, {"Idempotency-Key": idem + "-w2"})
    check("wallet debit", s == 200 and d["data"]["wallet"]["principalCent"] == 5000, str(d))
    s, d = call(a, "POST", f"/api/v1/players/{sid}/wallet-adjustments",
                {"direction": "DEBIT", "amountCent": 999999, "reason": "overdraw"}, token, {"Idempotency-Key": idem + "-w3"})
    check("wallet overdraw 422", s == 422, str(d))
    s, d = call(a, "POST", f"/api/v1/players/{sid}/wallet-adjustments",
                {"direction": "CREDIT", "amountCent": 100, "reason": "no idem"}, token)
    check("missing idem 400", s == 400, str(d))

    # 券卡
    s, d = call(a, "POST", f"/api/v1/players/{sid}/item-adjustments",
                {"itemId": 1001, "direction": "CREDIT", "quantity": 5, "expireDays": 30, "reason": "M2 smoke ticket"},
                token, {"Idempotency-Key": idem + "-i1"})
    check("item credit", s == 200 and any(x["itemId"] == 1001 and x["remaining"] == 5 for x in d["data"]["itemBatches"]), str(d))
    s, d = call(a, "POST", f"/api/v1/players/{sid}/item-adjustments",
                {"itemId": 1001, "direction": "CREDIT", "quantity": 5, "expireDays": 30, "reason": "dup"},
                token, {"Idempotency-Key": idem + "-i1"})
    check("item idempotent", sum(x["remaining"] for x in d["data"]["itemBatches"] if x["itemId"] == 1001) == 5, str(d))
    s, d = call(a, "POST", f"/api/v1/players/{sid}/item-adjustments",
                {"itemId": 1001, "direction": "DEBIT", "quantity": 2, "reason": "M2 smoke use"},
                token, {"Idempotency-Key": idem + "-i2"})
    check("item debit", s == 200 and sum(x["remaining"] for x in d["data"]["itemBatches"] if x["itemId"] == 1001) == 3, str(d))
    s, d = call(a, "POST", f"/api/v1/players/{sid}/item-adjustments",
                {"itemId": 1001, "direction": "DEBIT", "quantity": 999, "reason": "overdraw"},
                token, {"Idempotency-Key": idem + "-i3"})
    check("item overdraw 422", s == 422, str(d))

    # 欠费
    s, d = call(a, "POST", f"/api/v1/players/{sid}/debts",
                {"bizType": "REBUY", "amountCent": 3000, "remark": "M2 smoke debt"}, token)
    check("debt create", s == 200, str(d))
    s, d = call(a, "GET", f"/api/v1/players/{sid}/assets", token=token)
    debt = [x for x in d["data"]["debts"] if x["amountCent"] == 3000][0]
    s, d = call(a, "POST", f"/api/v1/players/{sid}/debts/{debt['id']}/clear",
                {"amountCent": 1000, "remark": "M2 smoke clear"}, token)
    check("debt partial clear", s == 200, str(d))
    s, d = call(a, "POST", f"/api/v1/players/{sid}/debts/{debt['id']}/clear",
                {"amountCent": 99999, "remark": "over clear"}, token)
    check("debt over clear 400", s == 400, str(d))
    s, d = call(a, "POST", f"/api/v1/players/{sid}/debts",
                {"bizType": "PACKAGE", "amountCent": 2000, "remark": "void"}, token)
    s, d = call(a, "GET", f"/api/v1/players/{sid}/assets", token=token)
    debt2 = [x for x in d["data"]["debts"] if x["amountCent"] == 2000][0]
    s, d = call(a, "POST", f"/api/v1/players/{sid}/debts/{debt2['id']}/void",
                {"reason": "M2 smoke void"}, token)
    check("debt void", s == 200, str(d))

    # 充值
    s, d = call(a, "POST", "/api/v1/recharges",
                {"playerSid": sid, "tierId": 1, "method": "POS_CARD", "remark": "M2 smoke recharge"},
                token, {"Idempotency-Key": idem + "-r1"})
    check("recharge", s == 200 and d["data"]["wallet"]["principalCent"] == 15000, str(d))
    s, d = call(a, "POST", "/api/v1/recharges",
                {"playerSid": sid, "tierId": 1, "method": "POS_CARD"},
                token, {"Idempotency-Key": idem + "-r1"})
    check("recharge idempotent", d["data"]["wallet"]["principalCent"] == 15000, str(d))
    s, d = call(a, "GET", f"/api/v1/players/{sid}/assets", token=token)
    bonus_sum = sum(x["remainingCent"] for x in d["data"]["bonusBatches"])
    check("bonus batch equals wallet", bonus_sum == d["data"]["wallet"]["bonusCent"], str(bonus_sum))

    # 商品/套餐
    s, d = call(a, "GET", "/api/v1/catalog", token=token)
    check("catalog list", s == 200 and len(d["data"]["items"]) >= 5, str(d))
    s, d = call(a, "POST", "/api/v1/catalog/items",
                {"itemType": "PACKAGE", "name": "M2 Smoke Package " + suffix, "unit": "份",
                 "description": "smoke", "sellStatus": 1, "isCore": 0,
                 "skus": [{"skuCode": "M2-SMOKE", "cashPriceCent": 9900}],
                 "components": [{"compItemId": 1201, "compType": "GAME_CARD", "quantity": 2, "expireDays": 30},
                                {"compItemId": 1003, "compType": "DRINK_CARD", "quantity": 1, "expireDays": 30}]},
                token)
    check("catalog item create", s == 200 and len(d["data"]["components"]) == 2, str(d))
    item_id = d["data"]["id"]
    s, d = call(a, "DELETE", f"/api/v1/catalog/items/{item_id}", token=token)
    check("catalog item disable", s == 200, str(d))
    s, d = call(a, "POST", "/api/v1/catalog/items",
                {"itemType": "INVALID", "name": "bad", "unit": "x"}, token)
    check("catalog invalid type 400", s == 400, str(d))

    # 顾客资产
    s, d = call(c, "POST", "/api/v1/customer/auth/sms", {"storeId": 11, "phone": "13800000000"})
    check("customer sms", s == 200, str(d))
    s, d = call(c, "POST", "/api/v1/customer/auth/login", {"storeId": 11, "phone": "13800000000", "code": "123456"})
    check("customer login", s == 200, str(d))
    ct = d["data"]["accessToken"]
    s, d = call(c, "GET", "/api/v1/customer/assets", token=ct)
    check("customer assets", s == 200 and d["data"]["player"]["sid"] == "1005204", str(d))
    s, d = call(c, "POST", f"/api/v1/players/{sid}/wallet-adjustments",
                {"direction": "CREDIT", "amountCent": 100, "reason": "customer"}, ct, {"Idempotency-Key": "cust"})
    check("customer cannot adjust 403", s == 403, str(d))

    print(f"\nALL PASS: {passed} assertions")
    return 0

if __name__ == "__main__":
    try: sys.exit(main())
    except AssertionError as e:
        print("\nFAILED:", e); sys.exit(1)
