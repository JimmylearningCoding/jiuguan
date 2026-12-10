#!/usr/bin/env python3
"""P07 本地只读冒烟：权限、统计周期、本人资产/征程和榜单。"""
import http.cookiejar
import json
import urllib.error
import urllib.request

BASE = "http://127.0.0.1:8080"


def client():
    return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))


def call(opener, method, path, body=None, token=None, headers=None):
    request = urllib.request.Request(BASE + path, data=None if body is None else json.dumps(body).encode(), method=method)
    request.add_header("Content-Type", "application/json")
    if token:
        request.add_header("Authorization", "Bearer " + token)
    for key, value in (headers or {}).items():
        request.add_header(key, value)
    try:
        with opener.open(request, timeout=10) as response:
            return response.status, json.load(response)
    except urllib.error.HTTPError as error:
        try:
            return error.code, json.load(error)
        except ValueError:
            return error.code, {}


def require(name, status, result, expected=200):
    assert status == expected and (expected != 200 or result.get("code") == 0), (name, status, result.get("message"))
    print("PASS", name)
    return result.get("data")


def main():
    dealer = client()
    status, result = call(dealer, "POST", "/api/v1/auth/login", {
        "tenantCode": "somtop", "username": "dealer", "password": "dealer123", "terminal": "dealer"})
    token = require("dealer login", status, result)["accessToken"]
    status, result = call(dealer, "GET", "/api/v1/dealer/work-logs?period=week", token=token)
    require("dealer own week work logs", status, result)
    status, result = call(dealer, "GET", "/api/v1/dealer/overview?period=today", token=token)
    require("dealer cannot see merchant overview", status, result, 403)
    status, result = call(dealer, "GET", "/api/v1/dealer/consumption-ranking?period=week", token=token)
    require("dealer cannot see consumption ranking", status, result, 403)

    manager = client()
    status, result = call(manager, "POST", "/api/v1/auth/login", {
        "tenantCode": "somtop", "username": "admin", "password": "admin123", "terminal": "dealer"})
    manager_token = require("manager login", status, result)["accessToken"]
    for period in ("today", "yesterday", "seven"):
        status, result = call(manager, "GET", "/api/v1/dealer/overview?period=" + period, token=manager_token)
        data = require("overview " + period, status, result)
        assert all(isinstance(data[key], int) and data[key] >= 0 for key in
                   ("packageSalesCent", "packageOrders", "gameCardsConsumed", "drinkCardUnitsConsumed")), data
    for period in ("week", "month"):
        status, result = call(manager, "GET", "/api/v1/dealer/consumption-ranking?period=" + period, token=manager_token)
        data = require("consumption " + period, status, result)
        assert isinstance(data["rows"], list)
    status, result = call(manager, "GET", "/api/v1/dealer/overview?period=invalid", token=manager_token)
    require("invalid period rejected", status, result, 400)
    status, result = call(manager, "GET", "/api/v1/gifts/vouchers/lookup?code=missing", token=manager_token)
    require("missing voucher rejected", status, result, 404)
    status, result = call(manager, "GET", "/api/v1/rank/overview", token=manager_token)
    admin_rank = require("admin ranking keeps SID", status, result)
    assert all("sid" in row for row in admin_rank["rankings"])

    customer = client()
    status, result = call(customer, "POST", "/api/v1/customer/auth/sms", {"storeId": 11, "phone": "13800000000"})
    require("customer SMS (retry after 60s if rate limited)", status, result)
    status, result = call(customer, "POST", "/api/v1/customer/auth/login", {
        "storeId": 11, "phone": "13800000000", "code": "123456"})
    customer_token = require("customer login", status, result)["accessToken"]
    for path in ("/api/v1/customer/rank", "/api/v1/customer/journey", "/api/v1/customer/assets/logs?type=item",
                 "/api/v1/customer/assets/logs?type=wallet", "/api/v1/customer/profile"):
        status, result = call(customer, "GET", path, token=customer_token)
        require(path, status, result)
    for kind in ("rank", "card"):
        for period in ("week", "month", "all"):
            status, result = call(customer, "GET", f"/api/v1/customer/rankings?type={kind}&period={period}", token=customer_token)
            rows = require(f"ranking {kind}/{period}", status, result)
            assert all("sid" not in row and "position" in row for row in rows)
            if period == "all":
                assert sum(row["isMe"] for row in rows) == 1, (kind, "own position missing")
    status, result = call(customer, "GET", "/api/v1/dealer/work-logs?period=week", token=customer_token)
    require("customer cannot see work logs", status, result, 403)


if __name__ == "__main__":
    main()
