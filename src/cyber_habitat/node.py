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

COMMANDS = ("电脑开发", "开发进度", "追加要求", "批准交付", "取消开发", "重试开发")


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


def run(root, op, text="", ticket="", now=None):
    folder = root / ".node"
    folder.mkdir(parents=True, exist_ok=True)
    now = time.time() if now is None else now
    with closing(sqlite3.connect(folder / "queue.db")) as db, db:
        db.row_factory = sqlite3.Row
        db.execute("CREATE TABLE IF NOT EXISTS jobs(id INTEGER PRIMARY KEY, task TEXT, state TEXT, lease TEXT, until REAL, result TEXT)")
        db.execute("CREATE TABLE IF NOT EXISTS log(job INTEGER, at REAL, state TEXT)")
        db.execute("BEGIN IMMEDIATE")
        if op == "claim":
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
        if text.startswith("电脑开发 "):
            task = text[5:].strip()
            if not task or db.execute("SELECT count(*) FROM jobs WHERE state IN ('排队','开发中')").fetchone()[0] >= 5:
                raise ValueError("请填写需求，最多同时排队五项。")
            ident = db.execute("INSERT INTO jobs(task,state) VALUES(?,'排队')",(task,)).lastrowid
            db.execute("INSERT INTO log VALUES(?,?,?)",(ident,now,"排队"))
        elif text != "开发进度":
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
    return messages or [dict(role="assistant",content="暂无任务。发送「电脑开发 需求」。",attachments=[])]


if __name__ == "__main__":
    root = Path(os.environ["HABITAT_MOBILE_OUTBOX"])
    print(json.dumps(run(root,**json.load(sys.stdin))))
