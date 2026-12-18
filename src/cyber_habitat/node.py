"""Private developer queue. Only the SSH-side process can lease or finish jobs."""
from contextlib import closing
from pathlib import Path
import hashlib
import hmac
import json
import os
import re
import secrets
import sqlite3
import sys
import time

COMMANDS = ("持续监控","停止监控","监控状态","电脑开发", "开发进度", "追加要求", "批准交付", "取消开发", "重试开发")


def filename(job):
    suffix = ".patch" if re.match(r"[a-z_]+\.py\s+",job["task"]) else ".py"
    return f"task-{job['id']}{suffix}"


def owner(root, header):
    path = root / ".node" / "owner.sha256"
    if not path.is_file() or not header.startswith("Bearer "):
        return False
    token = header[7:]
    return len(token) >= 32 and hmac.compare_digest(
        path.read_text().strip(), hashlib.sha256(token.encode()).hexdigest())


def monitor_command(message):
    if re.fullmatch(r"(?:大肥鱼[，, ]*)?(?:你在干啥|你在忙什么|你在想什么|你在干什么|监控状态|看看监控)[呀呢？?。]*",message):
        return "监控状态"
    m = re.fullmatch(r"(?:请|帮我|你帮我)?(盯着|盯一下|盯住|持续监控|监控|跟踪|停止监控|别盯了|不用盯了) *(?:电脑)?(?:任务)? *#?([0-9]{1,9})?号?(?:任务)?(?:[，, ]*(?:完成|做完|好了|结束)(?:后|了)?(?:提醒我|告诉我|通知我))?[。！!]*",message)
    if m:
        action = "停止监控" if m[1] in ("停止监控","别盯了","不用盯了") else "持续监控"
        return action + (" "+m[2] if m[2] else "")


def snapshot(db, now):
    ping = db.execute("SELECT last FROM heartbeat").fetchone()
    age = int(max(0,now-ping[0])) if ping else None
    items = []
    for row in db.execute("""SELECT j.id,j.state,j.until,j.task,w.active,w.changed
            FROM jobs j LEFT JOIN watch w ON j.id=w.job
            WHERE w.job IS NOT NULL OR j.state IN ('排队','开发中','待审批')
            ORDER BY w.active DESC, j.id DESC LIMIT 32"""):
        state = row["state"]
        detail = {"待审批":"成果已返回，等你检查后批准交付。","已交付":"文件已交付。","已取消":"任务已经取消。",
                  "失败":"节点报告失败，可查看原因并重试。","排队":"等待电脑领取。","开发中":"电脑已领取，等待结果。"}[state]
        if state=="开发中" and row["until"]<=now:
            detail = "领取超时，等待电脑重新领取。"
        elif state=="排队" and (age is None or age>90):
            detail = "近期没有节点签到，电脑可能离线或忙碌。"
        events = [dict(at=int(e["at"]), state=e["state"]) for e in db.execute(
            "SELECT at,state FROM log WHERE job=? ORDER BY rowid DESC LIMIT 5", (row["id"],))]
        items.append(dict(events=events,id=row["id"],title=row["task"][:60],state=state,active=bool(row["active"]),
                          detail=detail,changed=int(row["changed"] or 0)))
    return dict(age=age,items=items)


def run(root, op, text="", ticket="", now=None):
    folder = root / ".node"
    folder.mkdir(parents=True, exist_ok=True)
    now = time.time() if now is None else now
    with closing(sqlite3.connect(folder / "queue.db")) as db, db:
        db.row_factory = sqlite3.Row
        db.execute("CREATE TABLE IF NOT EXISTS jobs(id INTEGER PRIMARY KEY, task TEXT, state TEXT, lease TEXT, until REAL, result TEXT)")
        db.execute("CREATE TABLE IF NOT EXISTS log(job INTEGER, at REAL, state TEXT)")
        db.execute("BEGIN IMMEDIATE")
        db.execute("CREATE TABLE IF NOT EXISTS heartbeat(last REAL)")
        db.execute("CREATE TABLE IF NOT EXISTS watch(job INTEGER PRIMARY KEY,active INTEGER,changed REAL)")
        db.execute("CREATE INDEX IF NOT EXISTS log_by_job ON log(job)")
        db.execute("""CREATE TRIGGER IF NOT EXISTS watch_event AFTER INSERT ON log
            BEGIN UPDATE watch SET changed=NEW.at,
              active=CASE WHEN NEW.state IN ('失败','已交付','已取消') THEN 0 ELSE 1 END
              WHERE job=NEW.job AND active=1; END""")
        if op=="status":
            return snapshot(db,now)
        if op == "claim":
            db.execute("DELETE FROM heartbeat")
            db.execute("INSERT INTO heartbeat VALUES(?)",(now,))
            job = db.execute("SELECT * FROM jobs WHERE state='排队' OR (state='开发中' AND until<=?) ORDER BY id LIMIT 1", (now,)).fetchone()
            if not job:
                return {}
            key = secrets.token_hex(16)
            db.execute("UPDATE jobs SET state='开发中', lease=?, until=? WHERE id=?", (key,now+600,job["id"]))
            db.execute("INSERT INTO log VALUES(?,?,?)",(job["id"],now,"开发中"))
            return dict(id=job["id"],task=job["task"],ticket=key)
        if op in ("done","fail"):
            job = db.execute("SELECT * FROM jobs WHERE lease=? AND state='开发中' AND until>?",(ticket,now)).fetchone()
            if not job or not ticket:
                return False
            state = "待审批" if op=="done" else "失败"
            if op == "done":
                files = folder / "files"
                files.mkdir(exist_ok=True)
                if not text.strip() or len(text)>60000:
                    raise ValueError("invalid artifact")
                (files / filename(job)).write_text(text,encoding="utf8")
            db.execute("UPDATE jobs SET state=?,result=?,lease='' WHERE id=?", (state,text,job["id"]))
            db.execute("INSERT INTO log VALUES(?,?,?)",(job["id"],now,state))
            return True
        if op != "phone":
            raise ValueError("unknown operation")
        if text.startswith(("持续监控","停止监控")):
            action, _, ident = text.partition(" ")
            enable = action=="持续监控"
            if ident and not re.fullmatch("[0-9]{1,9}",ident):
                raise ValueError("请指定任务编号。")
            if not ident:
                candidates = db.execute("SELECT id FROM jobs WHERE state IN ('排队','开发中','待审批')" if enable
                                        else "SELECT job FROM watch WHERE active=1").fetchall()
                if len(candidates)!=1:
                    raise ValueError("请在开发进度中选择一个任务。")
                ident = candidates[0][0]
            job = db.execute("SELECT state FROM jobs WHERE id=?",(ident,)).fetchone()
            if not job or job[0] not in ("排队","开发中","待审批"):
                raise ValueError("没有可监控的进行中任务。")
            if enable:
                db.execute("INSERT OR REPLACE INTO watch VALUES(?,1,?)",(ident,now))
            else:
                db.execute("DELETE FROM watch WHERE job=?",(ident,))
        elif text.startswith("电脑开发 "):
            task = text[5:].strip()
            if not task or db.execute("SELECT count(*) FROM jobs WHERE state IN ('排队','开发中')").fetchone()[0] >= 5:
                raise ValueError("请填写需求，最多同时排队五项。")
            ident = db.execute("INSERT INTO jobs(task,state) VALUES(?,'排队')",(task,)).lastrowid
            db.execute("INSERT INTO log VALUES(?,?,?)",(ident,now,"排队"))
        elif text not in ("开发进度","监控状态"):
            m = re.fullmatch(r"(追加要求|批准交付|取消开发|重试开发) (\d{1,9})(?: (.+))?", text,re.S)
            if not m:
                raise ValueError("格式：电脑开发 需求 / 开发进度 / 追加要求 编号 内容 / 批准交付 编号")
            action, ident, extra = m.groups()
            job = db.execute("SELECT * FROM jobs WHERE id=?", (ident,)).fetchone()
            if not job or job["state"] in ("已交付","已取消"):
                raise ValueError("任务不存在或已结束。")
            task = job["task"]
            result = ""
            if action == "追加要求" and extra and len(task)+len(extra)<3500:
                task += "\n补充：" + extra
                state = "排队"
            elif action == "批准交付" and job["state"]=="待审批":
                state, result = "已交付",job["result"]
            elif action == "取消开发":
                state = "已取消"
            elif action == "重试开发" and job["state"]=="失败":
                state = "排队"
            else:
                raise ValueError("当前状态不支持此操作。")
            if action == "重试开发":
                db.execute("DELETE FROM watch WHERE job=?",(ident,))
            db.execute("UPDATE jobs SET task=?,state=?,lease='',result=? WHERE id=?", (task,state,result,ident))
            db.execute("INSERT INTO log VALUES(?,?,?)",(ident,now,state))
        return [dict(row) for row in db.execute("SELECT id,task,state,result FROM jobs ORDER BY id DESC LIMIT 10")]


def board(root, text):
    jobs = run(root,"phone",text)
    messages = []
    for job in reversed(jobs):
        i, state = job["id"],job["state"]
        label = f'#{i} · {state}\n{job["task"][:180]}'
        if state == "待审批":
            label += f'\n{job["result"][:700]}\n发送「批准交付 {i}」获取文件，或「追加要求 {i} 内容」。'
        elif state == "失败":
            label += f'\n{job["result"][:120]}。发送「重试开发 {i}」。'
        messages.append(dict(role="assistant",content=label,attachments=[]))
        if state=="已交付":
            messages[-1]["artifact"] = filename(job)
    if any(j["state"] in ("排队","开发中") for j in jobs):
        messages.append(dict(role="assistant",content="电脑任务未结束，可以退出，稍后刷新聊天查看。",attachments=[]))
    if text.startswith(("持续监控","停止监控","监控状态")):
        view = run(root,"status")
        lines = [f"#{j['id']} · {j['state']}  {j['detail']}" for j in view["items"] if j["active"]]
        messages.insert(0,dict(role="assistant",content="我在跟进这些任务：\n"+"\n".join(lines) if lines else "目前没有持续监控的任务。",attachments=[]))
    return messages or [dict(role="assistant",content="暂无任务。发送「电脑开发 需求」。",attachments=[])]


if __name__ == "__main__":
    root = Path(os.environ["HABITAT_MOBILE_OUTBOX"])
    print(json.dumps(run(root,**json.load(sys.stdin))))
