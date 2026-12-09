#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M8 端到端冒烟：礼包发放/核销/幂等、周月榜、段位权益、财务日结、图片上传。"""
import base64, json, os, sys, time, uuid, urllib.error, urllib.request, http.cookiejar
from datetime import date, timedelta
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
def total_item(o, token, item_id):
    s, x = call(o, "GET", "/api/v1/players/1005204/assets", token=token)
    return sum(b["remaining"] for b in x["data"]["itemBatches"] if b["itemId"] == item_id)
def upload(o, token):
    boundary = "----somtop" + uuid.uuid4().hex
    png = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=")
    body = (f"--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"m8.png\"\r\nContent-Type: image/png\r\n\r\n").encode() + png + f"\r\n--{boundary}--\r\n".encode()
    req = urllib.request.Request(BASE + "/api/v1/files", data=body, method="POST")
    req.add_header("Content-Type", f"multipart/form-data; boundary={boundary}")
    req.add_header("Authorization", "Bearer " + token)
    with o.open(req, timeout=20) as r:
        return r.status, json.loads(r.read().decode())

def main():
    print(f"M8 smoke @ {BASE}")
    a, _ = client(); d, _ = client(); c, _ = client()
    admin = login(a, "admin", "admin123"); dealer = login(d, "dealer", "dealer123", "dealer")
    suffix = time.strftime("%H%M%S")
    s, x = call(a, "GET", "/api/v1/gifts", token=admin)
    check("gift list", s == 200 and len(x["data"]) >= 2, str(x))
    s, x = call(d, "GET", "/api/v1/gifts", token=dealer)
    check("dealer gift list", s == 200, str(x))
    before_ticket, before_card = total_item(d, dealer, 1001), total_item(d, dealer, 1003)
    s, x = call(a, "POST", "/api/v1/gifts/1/issue", {"playerSid": "1005204", "expireDays": 30, "remark": "M8 smoke"}, admin,
                {"Idempotency-Key": "m8-issue-" + suffix})
    check("gift issue", s == 200 and x["data"]["code"].startswith("GIFT-"), str(x))
    code = x["data"]["code"]
    s, x = call(a, "POST", "/api/v1/gifts/1/issue", {"playerSid": "1005204", "expireDays": 30, "remark": "M8 smoke"}, admin,
                {"Idempotency-Key": "m8-issue-" + suffix})
    check("gift issue idem", s == 200 and x["data"]["code"] == code, str(x))
    s, x = call(d, "POST", "/api/v1/gifts/redeem", {"code": code}, dealer, {"Idempotency-Key": "m8-redeem-" + suffix})
    check("gift redeem", s == 200 and x["data"]["status"] == 1, str(x))
    check("ticket granted", total_item(d, dealer, 1001) == before_ticket + 1, f"{before_ticket}->{total_item(d, dealer, 1001)}")
    check("card granted", total_item(d, dealer, 1003) == before_card + 500, f"{before_card}->{total_item(d, dealer, 1003)}")
    s, x = call(d, "POST", "/api/v1/gifts/redeem", {"code": code}, dealer, {"Idempotency-Key": "m8-redeem-" + suffix})
    check("gift redeem idem", s == 200 and x["data"]["status"] == 1, str(x))
    s, x = call(d, "POST", "/api/v1/gifts/redeem", {"code": code}, dealer, {"Idempotency-Key": "m8-redeem-dup-" + suffix})
    check("gift double 422", s == 422, str(x))

    # 顾客礼包
    call(c, "POST", "/api/v1/customer/auth/sms", {"storeId": 11, "phone": "13800000000"})
    s, x = call(c, "POST", "/api/v1/customer/auth/login", {"storeId": 11, "phone": "13800000000", "code": "123456"})
    ct = x["data"]["accessToken"]
    s, x = call(c, "GET", "/api/v1/customer/gifts", token=ct)
    check("customer gifts", s == 200 and any(g["code"] == code and g["status"] == 1 for g in x["data"]), str(x))
    s, x = call(c, "POST", "/api/v1/gifts/redeem", {"code": code}, ct, {"Idempotency-Key": "m8-cust-redeem"})
    check("customer redeem 403", s == 403, str(x))

    # 周/月榜 + 段位权益
    s, x = call(c, "GET", "/api/v1/customer/rankings?type=rank&period=week", token=ct)
    check("week rank", s == 200 and len(x["data"]) >= 1, str(x))
    s, x = call(c, "GET", "/api/v1/customer/rankings?type=card&period=month", token=ct)
    check("month card", s == 200 and len(x["data"]) >= 1, str(x))
    s, x = call(c, "GET", "/api/v1/customer/rank", token=ct)
    check("rank rewards", s == 200 and len(x["data"]["rewards"]) >= 1, str(x))

    # 财务日结（使用未来空账期，避免与现场日结冲突）
    s, x = call(a, "GET", "/api/v1/finance/reconciliation", token=admin)
    check("reconciliation", s == 200 and "grossCent" in x["data"], str(x))
    finance_date = (date(2035, 1, 1) + timedelta(days=int(suffix[-4:]) % 3000)).isoformat()
    s, x = call(a, "POST", "/api/v1/finance/closes", {"date": finance_date, "remark": "M8 smoke"}, admin)
    check("finance close", s == 200 and x["data"]["status"] == 1, str(x))
    s, x = call(a, "POST", "/api/v1/finance/closes", {"date": finance_date, "remark": "dup"}, admin)
    check("finance close duplicate 422", s == 422, str(x))
    s, x = call(d, "GET", "/api/v1/finance/reconciliation", token=dealer)
    check("dealer finance 403", s == 403, str(x))

    # 图片上传/静态访问
    s, x = upload(a, admin)
    check("upload", s == 200 and x["data"]["url"].startswith("/uploads/"), str(x))
    url = x["data"]["url"]
    req = urllib.request.Request(BASE + url, method="GET")
    with a.open(req, timeout=10) as r:
        check("static image", r.status == 200 and r.headers.get("Content-Type", "").startswith("image/"), str(r.status))

    print(f"\nALL PASS: {passed} assertions")
    return 0
if __name__ == "__main__":
    try: sys.exit(main())
    except AssertionError as e:
        print("\nFAILED:", e); sys.exit(1)
