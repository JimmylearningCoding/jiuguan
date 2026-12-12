#!/usr/bin/env python3
"""Local-only MTT fixture tool. Run by dev-up; never deploy with the backend."""
import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

import pymysql


PORT = int(os.environ.get("MTT_TEST_PORT", "5277"))
DB_NAME = os.environ.get("DB_NAME", "somtop")
PAGE = (Path(__file__).parent / "mtt-test-tool.html").read_bytes()


def connect():
    return pymysql.connect(host="127.0.0.1", port=int(os.environ.get("MYSQL_PORT", "3307")),
                           user="root", password=os.environ.get("DB_PASSWORD", "test"),
                           database=DB_NAME, charset="utf8mb4",
                           cursorclass=pymysql.cursors.DictCursor, autocommit=False)


def battle_and_tables(cur, name, lock=False):
    if not isinstance(name, str) or not name.strip() or len(name) > 80:
        raise ValueError("请输入完整的比赛名称")
    cur.execute("SELECT id,tenant_id,store_id,name,status,snapshot_json FROM bt_battle "
                "WHERE name=%s AND status IN (0,1,2) AND deleted_at IS NULL" + (" FOR UPDATE" if lock else ""),
                (name.strip(),))
    rows = cur.fetchall()
    if len(rows) != 1:
        raise ValueError("未找到唯一的未结算比赛；请使用完整且唯一的比赛名称")
    battle = rows[0]
    snapshot = json.loads(battle["snapshot_json"])
    if snapshot.get("config", {}).get("tableMode", "").lower() != "multi":
        raise ValueError("该比赛不是 MTT 多桌比赛")
    cur.execute("SELECT id,room_id,table_name,seat_count,closed_at FROM bt_battle_table "
                "WHERE battle_id=%s AND tenant_id=%s AND store_id=%s AND deleted_at IS NULL ORDER BY room_id,id",
                (battle["id"], battle["tenant_id"], battle["store_id"]))
    tables = cur.fetchall()
    if len(tables) != 3 or any(t["seat_count"] < 6 for t in tables):
        raise ValueError("测试工具要求该场恰好有三张至少 6 座的桌子")
    return battle, tables


def players(cur, battle, lock=False):
    cur.execute("SELECT bp.id,bp.player_id,bp.table_id,bp.seat_no,bp.status,p.name,p.sid "
                "FROM bt_battle_player bp JOIN as_player p ON p.id=bp.player_id "
                "WHERE bp.battle_id=%s AND bp.tenant_id=%s AND bp.store_id=%s AND bp.deleted_at IS NULL "
                "ORDER BY bp.id" + (" FOR UPDATE" if lock else ""),
                (battle["id"], battle["tenant_id"], battle["store_id"]))
    return cur.fetchall()


def synthetic(row, battle):
    return row["sid"] == f"MTT{battle['id']}-{row['name'].removeprefix('mtt-test-')}" \
        and row["name"].startswith("mtt-test-")


def active_by_table(rows, tables):
    return [[p for p in rows if p["status"] == 1 and p["table_id"] == t["id"]] for t in tables]


def state(cur, battle, tables):
    rows = players(cur, battle)
    groups = active_by_table(rows, tables)
    cur.execute("SELECT a.table_id,u.username FROM bt_dealer_table_assignment a JOIN id_user u ON u.id=a.dealer_id "
                "WHERE a.tenant_id=%s AND a.store_id=%s AND a.battle_id=%s AND a.ended_at IS NULL",
                (battle["tenant_id"], battle["store_id"], battle["id"]))
    claims = {row["table_id"]: row["username"] for row in cur.fetchall()}
    return {"battleId": battle["id"], "name": battle["name"], "status": battle["status"],
            "tables": [{"name": t["table_name"], "seatCount": t["seat_count"],
                        "closed": t["closed_at"] is not None,
                        "dealer": claims.get(t["id"]),
                        "players": [{"name": p["name"], "seat": p["seat_no"],
                                     "synthetic": synthetic(p, battle)} for p in g]}
                       for t, g in zip(tables, groups)]}


def claim_test_dealers(cur, battle, tables):
    if battle["status"] >= 3:
        raise ValueError("已结束比赛不能认领牌桌")
    if any(table["closed_at"] is not None for table in tables):
        raise ValueError("已关闭的来源桌不能重新认领")
    cur.execute("SELECT password_hash FROM id_user WHERE tenant_id=%s AND username='dealer' AND status=1",
                (battle["tenant_id"],))
    base = cur.fetchone()
    if not base:
        raise ValueError("本地基础荷官账号不存在")
    cur.execute("SELECT id FROM id_role WHERE tenant_id=%s AND store_id=%s AND role_key='DEALER' AND status=1",
                (battle["tenant_id"], battle["store_id"]))
    role = cur.fetchone()
    if not role:
        raise ValueError("本店缺少荷官角色")
    for n, table in enumerate(tables, 1):
        username = f"mtt-dealer-{n}"
        cur.execute("SELECT id,status FROM id_user WHERE tenant_id=%s AND username=%s",
                    (battle["tenant_id"], username))
        user = cur.fetchone()
        if not user:
            cur.execute("INSERT INTO id_user(tenant_id,username,password_hash,nickname,status) "
                        "VALUES(%s,%s,%s,%s,1)",
                        (battle["tenant_id"], username, base["password_hash"], f"MTT测试荷官{n}"))
            user_id = cur.lastrowid
        else:
            user_id = user["id"]
            if user["status"] != 1:
                raise ValueError(f"{username} 已停用，不能认领")
        cur.execute("INSERT IGNORE INTO id_membership(tenant_id,store_id,user_id,role_id,display_name,status) "
                    "VALUES(%s,%s,%s,%s,%s,1)",
                    (battle["tenant_id"], battle["store_id"], user_id, role["id"], f"MTT测试荷官{n}"))
        cur.execute("SELECT dealer_id FROM bt_dealer_table_assignment WHERE tenant_id=%s AND store_id=%s "
                    "AND table_id=%s AND ended_at IS NULL FOR UPDATE",
                    (battle["tenant_id"], battle["store_id"], table["id"]))
        active = cur.fetchone()
        if active:
            if active["dealer_id"] != user_id:
                raise ValueError(f"{table['table_name']} 已由其他荷官认领，请先在店长端交接")
            continue
        cur.execute("SELECT COUNT(*) AS n FROM bt_dealer_table_assignment a JOIN bt_battle b ON b.id=a.battle_id "
                    "WHERE a.tenant_id=%s AND a.store_id=%s AND a.dealer_id=%s AND a.ended_at IS NULL "
                    "AND b.status IN (0,1,2)", (battle["tenant_id"], battle["store_id"], user_id))
        if cur.fetchone()["n"]:
            raise ValueError(f"{username} 已认领另一场比赛")
        cur.execute("INSERT INTO bt_dealer_table_assignment(tenant_id,store_id,battle_id,table_id,dealer_id,assigned_by,source) "
                    "VALUES(%s,%s,%s,%s,%s,%s,'SELF_CLAIM')",
                    (battle["tenant_id"], battle["store_id"], battle["id"], table["id"], user_id, user_id))


def seed(cur, battle, tables):
    if battle["status"] not in (0, 1):
        raise ValueError("只能在开赛前填充虚拟玩家")
    if players(cur, battle, True):
        raise ValueError("该场已有参赛记录；请使用一场空的 MTT 比赛")
    numbers = ((1, 2, 3, 4), (5, 6, 7, 8), (9, 10))
    for table, group in zip(tables, numbers):
        for seat, n in enumerate(group, 1):
            name, sid = f"mtt-test-{n}", f"MTT{battle['id']}-{n}"
            cur.execute("INSERT INTO as_player(tenant_id,store_id,sid,name,status) VALUES(%s,%s,%s,%s,1)",
                        (battle["tenant_id"], battle["store_id"], sid, name))
            player_id = cur.lastrowid
            cur.execute("INSERT INTO bt_battle_player(tenant_id,store_id,battle_id,player_id,table_id,seat_no,"
                        "status,chips,rebuy_count,add_on_count,score,ticket_status,joined_at,seated_at) "
                        "VALUES(%s,%s,%s,%s,%s,%s,1,20000,0,0,0,'PAID',NOW(3),NOW(3))",
                        (battle["tenant_id"], battle["store_id"], battle["id"], player_id, table["id"], seat))
            action(cur, battle, player_id, "JOIN", {"sid": sid, "ticketStatus": "PAID", "testFixture": True})
            action(cur, battle, player_id, "TEST_SEED", {"tableId": table["id"], "seatNo": seat})


def action(cur, battle, player_id, action_type, payload):
    cur.execute("INSERT INTO bt_battle_action(tenant_id,store_id,battle_id,player_id,action_type,payload_json) "
                "VALUES(%s,%s,%s,%s,%s,%s)",
                (battle["tenant_id"], battle["store_id"], battle["id"], player_id, action_type,
                 json.dumps(payload, ensure_ascii=False)))


def move(cur, battle, tables, targets):
    if battle["status"] != 2:
        raise ValueError("请先在店长端开赛，再执行虚拟玩家迁座")
    rows = players(cur, battle, True)
    groups = active_by_table(rows, tables)
    counts = [len(g) for g in groups]
    if counts not in ([4, 4, 4], [5, 5, 2]):
        raise ValueError("需要 4/4/4，或手操玩家已迁走后的 5/5/2；请刷新核对桌位")
    source = [p for p in groups[2] if synthetic(p, battle)]
    if len(source) != 2:
        raise ValueError("三号桌需要保留 mtt-test-9 和 mtt-test-10 两名虚拟玩家")
    real = [p for p in groups[2] if not synthetic(p, battle)]
    if counts == [4, 4, 4]:
        if len(real) != 2 or not isinstance(targets, dict) \
                or {str(p["seat_no"]) for p in real} != set(targets) \
                or sorted(targets.values()) != [1, 2]:
            raise ValueError("请分别为两名手操玩家选择一号桌和二号桌")
    elif real:
        raise ValueError("手操玩家尚未全部迁走，请先完成扫码")
    if any(t["closed_at"] is not None for t in tables):
        raise ValueError("有牌桌已关闭，不能继续迁座")

    cur.execute("SELECT id,player_id,from_table_id,from_seat_no,to_table_id,status FROM bt_mtt_move_plan "
                "WHERE tenant_id=%s AND store_id=%s AND battle_id=%s AND player_id IN (%s,%s) "
                "ORDER BY id DESC FOR UPDATE",
                (battle["tenant_id"], battle["store_id"], battle["id"],
                 source[0]["player_id"], source[1]["player_id"]))
    plans = {}
    for plan in cur.fetchall():
        plans.setdefault(plan["player_id"], plan)
    source.sort(key=lambda p: int(p["name"].removeprefix("mtt-test-")))
    planned_targets = []
    for player, default_target in zip(source, tables[:2]):
        plan = plans.get(player["player_id"])
        if plan:
            if plan["status"] != "PENDING" or plan["from_table_id"] != tables[2]["id"] \
                    or plan["from_seat_no"] != player["seat_no"]:
                raise ValueError(f"{player['name']} 的迁座计划与当前座位不一致")
            target = next((t for t in tables[:2] if t["id"] == plan["to_table_id"]), None)
            if target is None:
                raise ValueError(f"{player['name']} 的目标桌不是一号桌或二号桌")
        else:
            target = default_target
        planned_targets.append(target)
    if planned_targets[0]["id"] == planned_targets[1]["id"]:
        raise ValueError("两名虚拟玩家必须分别迁到一号桌和二号桌")

    for player, target in zip(source, planned_targets):
        occupied = {p["seat_no"] for p in groups[tables.index(target)]}
        seat = next((n for n in range(1, target["seat_count"] + 1) if n not in occupied), None)
        if seat is None:
            raise ValueError(f"{target['table_name']} 已无空座")
        plan = plans.get(player["player_id"])
        if not plan:
            cur.execute("INSERT INTO bt_mtt_move_plan(tenant_id,store_id,battle_id,player_id,from_table_id,"
                        "from_seat_no,to_table_id,status) VALUES(%s,%s,%s,%s,%s,%s,%s,'PENDING')",
                        (battle["tenant_id"], battle["store_id"], battle["id"], player["player_id"],
                         tables[2]["id"], player["seat_no"], target["id"]))
            plan = {"id": cur.lastrowid}
            action(cur, battle, player["player_id"], "MTT_MOVE_PLANNED",
                   {"fromTableId": tables[2]["id"], "fromSeatNo": player["seat_no"],
                    "toTableId": target["id"], "testFixture": True})
        cur.execute("UPDATE bt_battle_player SET table_id=%s,seat_no=%s,seated_at=NOW(3),"
                    "updated_at=NOW(3),version=version+1 WHERE id=%s AND status=1 AND table_id=%s",
                    (target["id"], seat, player["id"], tables[2]["id"]))
        if cur.rowcount != 1:
            raise ValueError(f"{player['name']} 的来源座位已变化，请刷新后重试")
        cur.execute("UPDATE bt_mtt_move_plan SET status='COMPLETED',completed_at=NOW(3) "
                    "WHERE id=%s AND status='PENDING'", (plan["id"],))
        if cur.rowcount != 1:
            raise ValueError(f"{player['name']} 的迁座计划已变化，请刷新后重试")
        action(cur, battle, player["player_id"], "MTT_MOVE",
               {"fromTableId": tables[2]["id"], "fromSeatNo": player["seat_no"],
                "toTableId": target["id"], "toSeatNo": seat, "testFixture": True})
        groups[tables.index(target)].append({**player, "table_id": target["id"], "seat_no": seat})

    if counts == [4, 4, 4]:
        for player in real:
            target = tables[targets[str(player["seat_no"])] - 1]
            cur.execute("SELECT id,to_table_id,status FROM bt_mtt_move_plan WHERE tenant_id=%s AND store_id=%s "
                        "AND battle_id=%s AND player_id=%s ORDER BY id DESC LIMIT 1 FOR UPDATE",
                        (battle["tenant_id"], battle["store_id"], battle["id"], player["player_id"]))
            existing = cur.fetchone()
            if existing:
                if existing["status"] != "PENDING" or existing["to_table_id"] != target["id"]:
                    raise ValueError(f"{player['name']} 已有不同的迁座计划")
                continue
            cur.execute("INSERT INTO bt_mtt_move_plan(tenant_id,store_id,battle_id,player_id,from_table_id,"
                        "from_seat_no,to_table_id,status) VALUES(%s,%s,%s,%s,%s,%s,%s,'PENDING')",
                        (battle["tenant_id"], battle["store_id"], battle["id"], player["player_id"],
                         tables[2]["id"], player["seat_no"], target["id"]))
            action(cur, battle, player["player_id"], "MTT_MOVE_PLANNED",
                   {"fromTableId": tables[2]["id"], "fromSeatNo": player["seat_no"],
                    "toTableId": target["id"], "testFixture": True})


def prepare_settlement(cur, battle, tables):
    if battle["status"] != 2:
        raise ValueError("只有进行中的比赛可准备结算")
    rows = players(cur, battle, True)
    groups = active_by_table(rows, tables)
    if [len(g) for g in groups] != [6, 6, 0]:
        raise ValueError("结算准备前应为 6/6/0；先完成两名手操玩家的迁座")
    first = groups[0]
    keep = [p for p in first if p["name"] == "mtt-test-1" and synthetic(p, battle)]
    real = [p for p in first if not synthetic(p, battle)]
    if len(keep) != 1 or len(real) != 1 or len([p for p in groups[1] if not synthetic(p, battle)]) != 1:
        raise ValueError("一号桌需保留 mtt-test-1 和一名手操玩家，二号桌需有一名手操玩家")
    doomed = sorted(groups[1], key=lambda p: p["seat_no"]) + \
        sorted([p for p in first if p not in keep and p not in real], key=lambda p: p["seat_no"])
    for index, player in enumerate(doomed):
        cur.execute("UPDATE bt_battle_player SET table_id=NULL,seat_no=NULL,status=2,updated_at=DATE_ADD(NOW(3), "
                    "INTERVAL %s SECOND),version=version+1 WHERE id=%s AND status=1", (index, player["id"]))
        action(cur, battle, player["player_id"], "DROP",
               {"reason": "本地 MTT 测试按序掉落", "tableId": player["table_id"],
                "seatNo": player["seat_no"], "testSequence": index + 1})


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path != "/":
            return self.respond(404, {"error": "未找到页面"})
        self.send_response(200)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(PAGE)))
        self.end_headers()
        self.wfile.write(PAGE)

    def do_POST(self):
        if self.path not in ("/api/status", "/api/claim", "/api/seed", "/api/move", "/api/prepare"):
            return self.respond(404, {"error": "未知操作"})
        try:
            length = int(self.headers.get("Content-Length", "0"))
            if length < 1 or length > 1024:
                raise ValueError("请求内容无效")
            request = json.loads(self.rfile.read(length))
            name = request.get("name")
            with connect() as db:
                with db.cursor() as cur:
                    battle, tables = battle_and_tables(cur, name, self.path != "/api/status")
                    if self.path == "/api/claim": claim_test_dealers(cur, battle, tables)
                    elif self.path == "/api/seed": seed(cur, battle, tables)
                    elif self.path == "/api/move": move(cur, battle, tables, request.get("targets"))
                    elif self.path == "/api/prepare": prepare_settlement(cur, battle, tables)
                    result = state(cur, battle, tables)
                db.commit()
            self.respond(200, result)
        except (ValueError, pymysql.MySQLError) as exc:
            self.respond(400, {"error": str(exc)})
        except Exception:
            self.respond(500, {"error": "工具执行失败，请查看终端日志"})
            raise

    def respond(self, code, data):
        payload = json.dumps(data, ensure_ascii=False).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)


if __name__ == "__main__":
    print(f"MTT test tool: http://localhost:{PORT}/ (local only, DB={DB_NAME})", flush=True)
    ThreadingHTTPServer(("127.0.0.1", PORT), Handler).serve_forever()
