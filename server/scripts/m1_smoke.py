#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
M1 端到端冒烟测试：账号/租户/门店/角色/权限/协议/审计/平台 impersonate。
用法：BASE_URL=http://127.0.0.1:8080 python3 scripts/m1_smoke.py
依赖：仅 Python 标准库。
"""
import json
import os
import sys
import time
import urllib.error
import urllib.request
import http.cookiejar

BASE = os.environ.get("BASE_URL", "http://127.0.0.1:8080").rstrip("/")
TENANT = os.environ.get("TENANT_CODE", "somtop")
ADMIN = (os.environ.get("ADMIN_USER", "admin"), os.environ.get("ADMIN_PASS", "admin123"))
MANAGER = ("manager", "manager123")
DEALER = ("dealer", "dealer123")
PLATFORM = ("platform", "platform123")
MFA = os.environ.get("MFA_CODE", "123456")

passed = 0

def check(name, cond, detail=""):
    global passed
    if not cond:
        raise AssertionError(f"{name} FAILED {detail}")
    passed += 1
    print(f"  PASS  {name}")

def client():
    jar = http.cookiejar.CookieJar()
    return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar)), jar

def call(opener, method, path, body=None, token=None, store_id=None, extra=None):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    if store_id:
        req.add_header("X-Store-Id", str(store_id))
    for k, v in (extra or {}).items():
        req.add_header(k, v)
    try:
        with opener.open(req, timeout=15) as r:
            raw = r.read().decode()
            return r.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        raw = e.read().decode()
        try:
            return e.code, json.loads(raw) if raw else None
        except Exception:
            return e.code, {"raw": raw}

def staff_login(opener, username, password, terminal="admin", store_id=None):
    body = {"tenantCode": TENANT, "username": username, "password": password, "terminal": terminal}
    if store_id:
        body["storeId"] = store_id
    status, data = call(opener, "POST", "/api/v1/auth/login", body)
    return status, data

def token_of(data):
    return data["data"]["accessToken"]

def main():
    print(f"M1 smoke @ {BASE}")
    a, _ = client()
    d, _ = client()
    m, _ = client()
    p, _ = client()
    c, _ = client()

    status, data = call(a, "GET", "/actuator/health")
    check("health UP", status == 200 and data.get("status") == "UP", str(data))

    status, data = staff_login(a, ADMIN[0], "wrong-password")
    check("wrong password 401", status == 401 and data["code"] == 40101, str(data))

    status, data = staff_login(a, ADMIN[0], ADMIN[1])
    check("admin login", status == 200 and data["code"] == 0, str(data))
    admin_token = token_of(data)
    check("admin role OWNER", data["data"]["user"]["role"] == "OWNER")
    check("admin audience admin", data["data"]["user"]["audience"] == "admin")
    check("admin store 11", any(s["id"] == 11 for s in data["data"]["stores"]))
    check("admin has system:ping", "system:ping" in data["data"]["permissions"])

    status, data = call(a, "GET", "/api/v1/auth/me", token=admin_token)
    check("me 200", status == 200 and data["data"]["user"]["id"] == 1, str(data))
    status, data = call(a, "GET", "/api/v1/stores", token=admin_token)
    check("stores 200", status == 200 and len(data["data"]) >= 1)
    status, data = call(a, "GET", "/api/v1/users", token=admin_token)
    check("users 200", status == 200 and any(u["username"] == "admin" for u in data["data"]))
    status, data = call(a, "GET", "/api/v1/roles", token=admin_token)
    check("roles 200", status == 200 and any(r["roleKey"] == "OWNER" for r in data["data"]))
    status, data = call(a, "GET", "/api/v1/system/ping", token=admin_token)
    check("ping 200", status == 200 and data["data"]["ok"] is True, str(data))
    status, data = call(a, "GET", "/api/v1/stores", token=admin_token, store_id=999)
    check("cross-store 403", status == 403, str(data))
    status, data = call(a, "GET", "/api/v1/stores", token=admin_token, store_id="abc")
    check("invalid store header 400", status == 400, str(data))

    # 荷官 audience / 权限
    status, data = staff_login(d, DEALER[0], DEALER[1], terminal="dealer")
    check("dealer login", status == 200 and data["data"]["user"]["role"] == "DEALER", str(data))
    dealer_token = token_of(data)
    check("dealer audience", data["data"]["user"]["audience"] == "dealer")
    status, data = call(d, "GET", "/api/v1/system/ping", token=dealer_token)
    check("dealer ping 403", status == 403 and data["code"] == 40301, str(data))
    status, data = call(d, "GET", "/api/v1/stores", token=dealer_token)
    check("dealer stores 200", status == 200)

    # 店长不能建店
    status, data = staff_login(m, MANAGER[0], MANAGER[1])
    check("manager login", status == 200, str(data))
    manager_token = token_of(data)
    status, data = call(m, "POST", "/api/v1/stores", {"name": "M1-smoke-forbidden"}, token=manager_token)
    check("manager create store 403", status == 403, str(data))

    # 协议
    status, data = call(a, "GET", "/api/v1/auth/agreement", token=admin_token)
    check("agreement 200", status == 200 and data["data"]["version"] >= 1)
    status, data = call(a, "POST", "/api/v1/auth/agreement/accept", token=admin_token)
    check("agreement accept", status == 200 and data["code"] == 0, str(data))
    status, data = call(a, "GET", "/api/v1/auth/me", token=admin_token)
    check("agreement signed", data["data"]["agreementSigned"] is True)

    # 刷新 / 退出 / 黑名单
    status, data = call(a, "POST", "/api/v1/auth/refresh", {})
    check("refresh 200", status == 200 and data["code"] == 0, str(data))
    refreshed = token_of(data)
    status, data = call(a, "POST", "/api/v1/auth/logout", {}, token=refreshed)
    check("logout 200", status == 200 and data["code"] == 0, str(data))
    status, data = call(a, "GET", "/api/v1/auth/me", token=refreshed)
    check("revoked access 401", status == 401, str(data))
    status, data = call(a, "POST", "/api/v1/auth/refresh", {})
    check("revoked refresh 401", status == 401, str(data))

    # 平台：MFA / 越权 / 进店 / 审计
    status, data = call(p, "POST", "/api/platform/v1/auth/login",
                        {"username": PLATFORM[0], "password": PLATFORM[1], "mfaCode": "000000"})
    check("platform wrong MFA 401", status == 401, str(data))
    status, data = call(p, "POST", "/api/platform/v1/auth/login",
                        {"username": PLATFORM[0], "password": PLATFORM[1], "mfaCode": MFA})
    check("platform login", status == 200 and data["data"]["user"]["role"] == "SUPER_ADMIN", str(data))
    platform_token = token_of(data)
    status, data = call(p, "GET", "/api/platform/v1/tenants", token=platform_token)
    check("platform tenants", status == 200 and any(t["code"] == TENANT for t in data["data"]))
    status, data = call(p, "GET", "/api/v1/stores", token=platform_token)
    check("platform direct store 403", status == 403, str(data))
    status, data = call(p, "POST", "/api/platform/v1/stores/11/impersonate", {"reason": "smoke"}, token=platform_token)
    check("impersonate 200", status == 200 and data["data"]["expiresIn"] == 900, str(data))
    imp_token = data["data"]["accessToken"]
    status, data = call(p, "GET", "/api/v1/system/ping", token=imp_token, store_id=11)
    check("impersonated ping", status == 200 and data["data"]["actorId"] == 1, str(data))
    status, data = call(p, "GET", "/api/platform/v1/tenants", token=imp_token)
    check("impersonated platform 403", status == 403, str(data))
    status, data = call(p, "GET", "/api/platform/v1/audit", token=platform_token)
    audit_rows = data["data"]["rows"] if isinstance(data["data"], dict) else data["data"]
    check("platform audit IMPERSONATE", status == 200 and any(x["action"] == "IMPERSONATE" for x in audit_rows), str(data))

    # 顾客短信登录
    status, data = call(c, "POST", "/api/v1/customer/auth/sms", {"storeId": 11, "phone": "13800000000"})
    check("customer sms", status == 200 and data["code"] == 0, str(data))
    status, data = call(c, "POST", "/api/v1/customer/auth/login",
                        {"storeId": 11, "phone": "13800000000", "code": "123456"})
    check("customer login", status == 200 and data["data"]["customer"]["id"] == 1, str(data))
    customer_token = data["data"]["accessToken"]
    status, data = call(c, "GET", "/api/v1/customer/me", token=customer_token)
    check("customer me", status == 200 and data["data"]["audience"] == "customer", str(data))
    status, data = call(c, "GET", "/api/v1/stores", token=customer_token)
    check("customer stores 403", status == 403, str(data))
    status, data = call(c, "GET", "/api/v1/customer/me", token=customer_token, store_id=12)
    check("customer cannot switch store", status == 403, str(data))

    # 新店 + 角色复制 + 新员工
    suffix = time.strftime("%H%M%S")
    store_name = f"M1-smoke-{suffix}"
    status, data = call(a, "POST", "/api/v1/stores", {"name": store_name, "address": "smoke"}, token=admin_token)
    check("owner create store", status == 200 and data["data"]["status"] == 2, str(data))
    new_store = data["data"]["id"]
    status, data = call(a, "GET", "/api/v1/roles", token=admin_token, store_id=new_store)
    roles = {r["roleKey"]: r for r in data["data"]}
    check("new store roles cloned", all(k in roles for k in ("OWNER", "MANAGER", "DEALER")))
    manager_role = roles["MANAGER"]["id"]
    username = "m1smoke" + suffix
    status, data = call(a, "POST", "/api/v1/users",
                        {"username": username, "password": "Smoke1234", "nickname": "M1 Smoke", "roleId": manager_role},
                        token=admin_token, store_id=new_store)
    check("owner create user", status == 200 and data["data"]["roleKey"] == "MANAGER", str(data))
    status, data = call(a, "GET", "/api/v1/users", token=admin_token, store_id=new_store)
    check("new store user list", status == 200 and any(u["username"] == username for u in data["data"]))
    status, data = staff_login(a, username, "Smoke1234", store_id=new_store)
    check("new user login", status == 200 and data["data"]["user"]["role"] == "MANAGER", str(data))
    new_token = token_of(data)
    status, data = call(a, "POST", "/api/v1/stores", {"name": "should-fail"}, token=new_token, store_id=new_store)
    check("new manager create store 403", status == 403, str(data))

    print(f"\nALL PASS: {passed} assertions")
    return 0

if __name__ == "__main__":
    try:
        sys.exit(main())
    except AssertionError as e:
        print("\nFAILED:", e)
        sys.exit(1)
