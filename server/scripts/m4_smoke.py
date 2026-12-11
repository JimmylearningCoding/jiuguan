#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M4 端到端冒烟：订单/线下收款/退款/取消/顾客自提单/对账。"""
import json, os, sys, time, urllib.error, urllib.request, http.cookiejar

BASE = os.environ.get("BASE_URL", "http://127.0.0.1:8080").rstrip("/")
TENANT = "somtop"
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

def wallet(a, token):
    s, d = call(a, "GET", "/api/v1/players/1005204/assets", token=token)
    return d["data"]["wallet"]["principalCent"], d["data"]["wallet"]["bonusCent"]

def tickets(a, token):
    s, d = call(a, "GET", "/api/v1/players/1005204/assets", token=token)
    return sum(x["remaining"] for x in d["data"]["itemBatches"] if x["itemId"] == 1001)

def create_staff_order(a, token, items, key, delivery="SEAT"):
    s, d = call(a, "POST", "/api/v1/orders",
                {"playerSid": "1005204", "items": items, "deliveryType": delivery,
                 "deliveryPosition": "M4 smoke", "remark": "M4 smoke"}, token, {"Idempotency-Key": key})
    check("staff order create", s == 200 and d["data"]["order"]["status"] == 0, str(d))
    return d["data"]

def main():
    print(f"M4 smoke @ {BASE}")
    a, _ = client(); d, _ = client(); c, _ = client()
    admin = login(a, "admin", "admin123")
    dealer = login(d, "dealer", "dealer123", "dealer")
    suffix = time.strftime("%H%M%S")

    w0 = wallet(a, admin)
    order = create_staff_order(a, admin, [{"itemId": 1001, "skuId": 2001, "quantity": 2}], "m4-order-" + suffix)
    oid = order["order"]["id"]
    check("order total", order["order"]["totalCent"] == 7600, str(order))

    # 未收款不能交付
    s, data = call(a, "POST", f"/api/v1/orders/{oid}/deliver", token=dealer)
    check("dealer table scope 403", s == 403, str(data))
    s, data = call(a, "POST", f"/api/v1/orders/{oid}/deliver", token=admin)
    check("deliver unpaid 422", s == 422, str(data))

    # BALANCE 支付
    s, data = call(a, "POST", f"/api/v1/orders/{oid}/pay", {"method": "BALANCE"}, admin,
                   {"Idempotency-Key": "m4-pay-" + suffix})
    check("balance pay", s == 200 and data["data"]["order"]["paidCent"] == 7600, str(data))
    w1 = wallet(a, admin)
    check("wallet debited", w1[0] == w0[0] - 7600, f"{w0}->{w1}")
    s, data = call(a, "POST", f"/api/v1/orders/{oid}/pay", {"method": "BALANCE"}, admin,
                   {"Idempotency-Key": "m4-pay-" + suffix})
    check("pay idempotent", wallet(a, admin)[0] == w1[0], "wallet changed")

    s, data = call(a, "POST", f"/api/v1/orders/{oid}/deliver", token=admin)
    check("deliver", s == 200 and data["data"]["order"]["status"] == 2, str(data))

    # 部分退款 + 剩余退款
    s, data = call(a, "POST", f"/api/v1/orders/{oid}/refund",
                   {"amountCent": 2000, "reason": "partial", "method": "BALANCE"}, admin,
                   {"Idempotency-Key": "m4-refund-1-" + suffix})
    check("partial refund", s == 200 and data["data"]["order"]["refundedCent"] == 2000, str(data))
    check("partial wallet credit", wallet(a, admin)[0] == w0[0] - 5600, str(wallet(a, admin)))
    s, data = call(a, "POST", f"/api/v1/orders/{oid}/refund",
                   {"amountCent": 5600, "reason": "rest", "method": "BALANCE"}, admin,
                   {"Idempotency-Key": "m4-refund-2-" + suffix})
    check("full refund", s == 200 and data["data"]["order"]["status"] == 4 and data["data"]["order"]["refundedCent"] == 7600, str(data))
    check("wallet restored", wallet(a, admin)[0] == w0[0], f"{wallet(a, admin)} vs {w0}")
    s, data = call(a, "POST", f"/api/v1/orders/{oid}/refund",
                   {"amountCent": 1, "reason": "over"}, admin, {"Idempotency-Key": "m4-refund-3-" + suffix})
    check("over refund 400", s == 400, str(data))

    # H5 顾客饮品只扣酒卡；旧的现金饮品路径必须被拒绝
    s, data = call(a, "POST", "/api/v1/players/1005204/item-adjustments",
                   {"itemId": 1003, "direction": "CREDIT", "quantity": 20000, "reason": "M4 smoke drink card"},
                   admin, {"Idempotency-Key": "m4-drink-" + suffix})
    check("drink card grant", s == 200, str(data))
    s, data = call(c, "POST", "/api/v1/customer/auth/sms", {"storeId": 11, "phone": "13800000000"})
    check("customer sms", s == 200, str(data))
    s, data = call(c, "POST", "/api/v1/customer/auth/login", {"storeId": 11, "phone": "13800000000", "code": "123456"})
    check("customer login", s == 200, str(data))
    ct = data["data"]["accessToken"]
    s, data = call(c, "POST", "/api/v1/customer/orders",
                   {"items": [{"itemId": 1004, "skuId": 2004, "quantity": 2}],
                    "deliveryType": "SEAT", "deliveryPosition": "M4 smoke", "remark": "customer"},
                   ct, {"Idempotency-Key": "m4-cust-" + suffix})
    check("customer drink order", s == 200 and data["data"]["order"]["status"] == 1 and data["data"]["order"]["paidCent"] == 0, str(data))
    coid = data["data"]["order"]["id"]
    s, data = call(a, "POST", f"/api/v1/orders/{coid}/pay", {"method": "CASH"}, admin,
                   {"Idempotency-Key": "m4-cash-" + suffix})
    check("drink cash pay rejected", s == 422, str(data))
    s, data = call(a, "POST", f"/api/v1/orders/{coid}/deliver", token=admin)
    check("drink order deliver", s == 200 and data["data"]["order"]["status"] == 2, str(data))
    s, data = call(a, "POST", f"/api/v1/orders/{coid}/refund",
                   {"amountCent": 1000, "reason": "must reject", "method": "CASH"}, admin,
                   {"Idempotency-Key": "m4-drink-refund-" + suffix})
    check("drink cash refund rejected", s == 422, str(data))

    # TICKET 支付
    before_ticket = tickets(a, admin)
    order2 = create_staff_order(a, admin, [{"itemId": 1001, "skuId": 2001, "quantity": 1}], "m4-ticket-order-" + suffix)
    s, data = call(a, "POST", f"/api/v1/orders/{order2['order']['id']}/pay",
                   {"method": "TICKET", "ticketItemId": 1001, "ticketQty": 1}, admin,
                   {"Idempotency-Key": "m4-ticket-pay-" + suffix})
    check("ticket pay", s == 200 and data["data"]["order"]["paidCent"] == 3800, str(data))
    check("ticket consumed", tickets(a, admin) == before_ticket - 1, f"{before_ticket}->{tickets(a, admin)}")

    # 未收款取消
    order3 = create_staff_order(a, admin, [{"itemId": 1001, "skuId": 2001, "quantity": 1}], "m4-cancel-order-" + suffix)
    s, data = call(a, "POST", f"/api/v1/orders/{order3['order']['id']}/cancel", {"reason": "cancel"}, admin,
                   {"Idempotency-Key": "m4-cancel-" + suffix})
    check("cancel unpaid", s == 200 and data["data"]["order"]["status"] == 3, str(data))

    # 参数/幂等
    s, data = call(a, "POST", "/api/v1/orders",
                   {"playerSid": "1005204", "items": [{"itemId": 1001, "skuId": 2001, "quantity": 1}]}, dealer)
    check("order missing idem 400", s == 400, str(data))
    bad = create_staff_order(a, admin, [{"itemId": 1001, "skuId": 2001, "quantity": 1}], "m4-bad-order-" + suffix)
    s, data = call(a, "POST", f"/api/v1/orders/{bad['order']['id']}/pay", {"method": "BAD"}, admin,
                   {"Idempotency-Key": "m4-bad-method-" + suffix})
    check("invalid method 400", s == 400, str(data))

    # 顾客只能看自己的订单
    s, data = call(c, "GET", "/api/v1/customer/orders", token=ct)
    check("customer order list", s == 200 and any(x["id"] == coid for x in data["data"]["rows"]), str(data))
    s, data = call(c, "GET", "/api/v1/customer/orders/999999", token=ct)
    check("customer unknown order 404", s == 404, str(data))

    # 对账
    s, data = call(a, "GET", "/api/v1/payments/ledger?page=1&pageSize=20", token=admin)
    check("ledger", s == 200 and data["data"]["total"] >= 2, str(data))
    s, data = call(a, "GET", "/api/v1/payments/summary", token=admin)
    check("summary", s == 200 and data["data"]["totalCent"] >= 0 and "methods" in data["data"], str(data))

    print(f"\nALL PASS: {passed} assertions")
    return 0

if __name__ == "__main__":
    try: sys.exit(main())
    except AssertionError as e:
        print("\nFAILED:", e); sys.exit(1)
