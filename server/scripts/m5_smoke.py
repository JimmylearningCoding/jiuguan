#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M5 端到端冒烟：平台看板/开店向导/租户门店/套餐账单/授权/模板/审计/impersonate。"""
import json, os, sys, time, urllib.error, urllib.request, http.cookiejar

BASE = os.environ.get("BASE_URL", "http://127.0.0.1:8080").rstrip("/")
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
        with opener.open(req, timeout=20) as r:
            raw = r.read().decode(); return r.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        raw = e.read().decode()
        try: return e.code, json.loads(raw) if raw else None
        except Exception: return e.code, {"raw": raw}

def platform_login(opener):
    s, d = call(opener, "POST", "/api/platform/v1/auth/login",
                {"username": "platform", "password": "platform123", "mfaCode": "123456"})
    check("platform login", s == 200 and d["code"] == 0, str(d))
    return d["data"]["accessToken"]

def main():
    print(f"M5 smoke @ {BASE}")
    p, _ = client(); o, _ = client()
    token = platform_login(p)
    suffix = time.strftime("%H%M%S")
    code = "m5" + suffix
    owner = "owner" + suffix
    tenant_name = "M5租户" + suffix
    store_name = "M5门店" + suffix

    s, d = call(p, "GET", "/api/platform/v1/dashboard", token=token)
    check("dashboard", s == 200 and d["data"]["tenantCount"] >= 1, str(d))
    s, d = call(p, "GET", "/api/platform/v1/plans", token=token)
    check("plans", s == 200 and len(d["data"]) >= 3, str(d))
    s, d = call(p, "GET", "/api/platform/v1/templates", token=token)
    check("templates", s == 200 and len(d["data"]) >= 4, str(d))

    body = {"tenantCode": code, "tenantName": tenant_name, "planId": 1,
            "storeName": store_name, "storeAddress": "M5 smoke",
            "ownerUsername": owner, "ownerPassword": "m5pass123", "ownerName": "M5老板",
            "ownerPhone": "13900000000", "featureKeys": ["RANK", "GIFT"], "templateIds": [1, 2]}
    s, d = call(p, "POST", "/api/platform/v1/onboarding/validate", body, token)
    check("onboarding validate", s == 200 and d["data"]["valid"] is True, str(d))
    s, d = call(p, "POST", "/api/platform/v1/onboarding/validate", dict(body, tenantCode="BAD CODE"), token)
    check("onboarding invalid code", s == 200 and d["data"]["valid"] is False, str(d))

    key = "m5-onboard-" + suffix
    s, d = call(p, "POST", "/api/platform/v1/onboarding/commit", body, token, {"Idempotency-Key": key})
    check("onboarding commit", s == 200, str(d))
    tenant_id = d["data"]["tenantId"]; store_id = d["data"]["storeId"]; owner_id = d["data"]["ownerUserId"]
    check("onboarding owner id", owner_id > 0, str(d))
    s, d2 = call(p, "POST", "/api/platform/v1/onboarding/commit", body, token, {"Idempotency-Key": key})
    check("onboarding idempotent", s == 200 and d2["data"]["tenantId"] == tenant_id and d2["data"]["storeId"] == store_id, str(d2))

    # 老板登录 + 门店/用户
    s, d = call(o, "POST", "/api/v1/auth/login",
                {"tenantCode": code, "username": owner, "password": "m5pass123"})
    check("owner login", s == 200 and d["data"]["user"]["role"] == "OWNER", str(d))
    ot = d["data"]["accessToken"]
    s, d = call(o, "GET", "/api/v1/stores", token=ot)
    check("owner store", s == 200 and any(x["id"] == store_id for x in d["data"]), str(d))
    s, d = call(o, "GET", "/api/v1/users", token=ot, headers={"X-Store-Id": str(store_id)})
    check("owner member", s == 200 and any(x["username"] == owner for x in d["data"]), str(d))

    # 平台租户/门店/授权/账单
    s, d = call(p, "GET", "/api/platform/v1/stores", token=token)
    check("platform store list", s == 200 and any(x["id"] == store_id for x in d["data"]), str(d))
    s, d = call(p, "POST", "/api/platform/v1/features",
                {"tenantId": tenant_id, "storeId": store_id, "featureKey": "RANK", "enabled": True}, token)
    check("feature grant", s == 200, str(d))
    s, d = call(p, "GET", f"/api/platform/v1/features?storeId={store_id}", token=token)
    check("feature list", s == 200 and any(x["featureKey"] == "RANK" and x["enabled"] == 1 for x in d["data"]), str(d))
    s, d = call(p, "GET", "/api/platform/v1/bills", token=token)
    bill = [x for x in d["data"] if x["tenantId"] == tenant_id][0]
    s, d = call(p, "POST", f"/api/platform/v1/bills/{bill['id']}/pay", {"method": "TRANSFER"}, token)
    check("bill pay", s == 200, str(d))
    s, d = call(p, "GET", "/api/platform/v1/subscriptions", token=token)
    check("subscription", s == 200 and any(x["tenantId"] == tenant_id for x in d["data"]), str(d))

    # 模板 CRUD
    s, d = call(p, "POST", "/api/platform/v1/templates",
                {"type": "ITEM", "name": "M5模板" + suffix, "payload": {"items": []}}, token)
    check("template create", s == 200 and d["data"]["id"] > 0, str(d))
    tid = d["data"]["id"]
    s, d = call(p, "PATCH", f"/api/platform/v1/templates/{tid}",
                {"type": "ITEM", "name": "M5模板改" + suffix, "payload": {"items": [1]}}, token)
    check("template update", s == 200, str(d))

    # impersonate
    s, d = call(p, "POST", f"/api/platform/v1/stores/{store_id}/impersonate", {"reason": "M5 smoke"}, token)
    check("impersonate", s == 200 and d["data"]["store"]["id"] == store_id, str(d))
    it = d["data"]["accessToken"]
    s, d = call(p, "GET", "/api/v1/stores", token=it, headers={"X-Store-Id": str(store_id)})
    check("impersonated store", s == 200 and any(x["id"] == store_id for x in d["data"]), str(d))
    s, d = call(p, "GET", "/api/platform/v1/tenants", token=it)
    check("impersonated platform blocked", s == 403, str(d))

    # 停用/恢复租户
    s, d = call(p, "PATCH", f"/api/platform/v1/tenants/{tenant_id}/status", {"status": 0}, token)
    check("tenant disable", s == 200, str(d))
    s, d = call(o, "POST", "/api/v1/auth/login", {"tenantCode": code, "username": owner, "password": "m5pass123"})
    check("disabled tenant login 401", s == 401, str(d))
    s, d = call(p, "PATCH", f"/api/platform/v1/tenants/{tenant_id}/status", {"status": 1}, token)
    check("tenant enable", s == 200, str(d))

    # 审计
    s, d = call(p, "GET", "/api/platform/v1/audit?page=1&pageSize=20", token=token)
    check("audit", s == 200 and any(x["action"] == "ONBOARDING_COMMIT" for x in d["data"]["rows"]), str(d))

    print(f"\nALL PASS: {passed} assertions")
    return 0

if __name__ == "__main__":
    try: sys.exit(main())
    except AssertionError as e:
        print("\nFAILED:", e); sys.exit(1)
