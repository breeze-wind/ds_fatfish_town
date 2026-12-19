"""Private Slack DM -> local Codex. No HTTP listener or automatic merge."""
import ctypes
import json
import tempfile
import hashlib
import getpass
import os
from pathlib import Path
import re
import shutil
import sqlite3
import subprocess
import sys
import threading
import time
import zipfile

ROOT = Path(__file__).resolve().parents[1]
DATA = Path(os.getenv("LOCALAPPDATA", str(Path.home()))) / "MoriSlack"
sys.path.insert(0, str(ROOT / "work/slack-lib"))


CHECK = "开发 只读检查 VoiceChat.java，回答内置中文识别使用哪个类。不要修改文件。"


def command(payload, team, owner):
    e = payload.get("event") or {}
    if (payload.get("type") != "event_callback" or payload.get("team_id") != team
            or e.get("type") != "message" or e.get("channel_type") != "im"
            or e.get("user") != owner or e.get("bot_id") or e.get("subtype")
            or e.get("edited") or e.get("files") or e.get("hidden")):
        return None
    channel, ts = e.get("channel", ""), e.get("ts", "")
    thread = e.get("thread_ts", ts)
    if not (re.fullmatch(r"D[A-Z0-9]+", channel)
            and all(re.fullmatch(r"\d{1,12}\.\d{1,9}", v) for v in (ts, thread))):
        return None
    text = e.get("text", "").strip()
    if e.get("app_id"):
        # Never execute app-authored instructions. Only accept the fixed diagnostic.
        if (e["app_id"] != "A097V82EGG2" or thread != ts or
                not re.fullmatch(r"语音自检(?:\s+\*发送工具\* <@U[A-Z0-9]+>)?", text)):
            return None
        text = CHECK
    return channel, thread, ts, text


def snapshot(folder):
    folder.mkdir(parents=True, exist_ok=False)
    rev = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip()
    bundle = folder.parent / "source.zip"
    subprocess.run(["git", "archive", "--format=zip", "-o", str(bundle), rev], cwd=ROOT, check=True)
    with zipfile.ZipFile(bundle) as archive:
        archive.extractall(folder)
    bundle.unlink()
    (folder.parent / "revision").write_text(rev, encoding="ascii")


def inventory(folder):
    entries = {}
    for path in folder.rglob("*"):
        if path.is_symlink() or not path.is_file():
            continue
        name = path.relative_to(folder)
        if any(part in {"__pycache__", ".gradle", "build", ".git", ".pytest_cache"} for part in name.parts):
            continue
        with path.open("rb") as stream:
            entries[name] = hashlib.file_digest(stream, "sha256").digest()
    return entries


def run_job(folder, prompt):
    exe = shutil.which("codex.exe") or shutil.which("codex.cmd")
    if not exe:
        raise RuntimeError("CLI missing")
    if not folder.exists():
        snapshot(folder)
    before = inventory(folder)
    output = folder.parent / "last.txt"
    output.unlink(missing_ok=True)
    env = {k:v for k,v in os.environ.items() if k.upper() in {
        "HOME","USERPROFILE","LOCALAPPDATA","APPDATA","TEMP","TMP","SYSTEMROOT","WINDIR",
        "COMSPEC","PATH","PATHEXT","PROGRAMFILES","PROGRAMFILES(X86)","PROGRAMDATA",
        "USERNAME","USERDOMAIN","NUMBER_OF_PROCESSORS","PROCESSOR_ARCHITECTURE","LANG"}}
    args = [exe,"exec","--ignore-user-config","--ephemeral","--skip-git-repo-check",
            "-s","read-only" if prompt==CHECK[3:] else "workspace-write","-o",str(output),"-"]
    if os.name=="nt":
        args[2:2]=["-c","windows.sandbox=elevated"]
    task = ("你在无 Git 元数据的临时项目副本中。仅修改此副本并做本地测试。"
            "不要提交、推送、联网、部署、读取凭据或访问其他目录。"
            "最终简述修改和真实测试结果，不含代码、日志、密钥和私人信息。\n" + prompt)
    with (folder.parent / "run.log").open("wb") as log:
        proc = subprocess.Popen(args, cwd=folder, env=env, stdin=subprocess.PIPE,
                                stdout=subprocess.DEVNULL, stderr=log)
        try:
            proc.communicate(task.encode(), timeout=1200)
        except subprocess.TimeoutExpired:
            if os.name == "nt":
                subprocess.run(["taskkill","/PID",str(proc.pid),"/T","/F"],capture_output=True)
            else:
                proc.kill()
            proc.wait()
            raise
    if proc.returncode or not output.is_file():
        raise RuntimeError("CLI failed")
    after = inventory(folder)
    count = sum(before.get(k)!=after.get(k) for k in before.keys() | after.keys())
    return f"本机核对 · {count} 个文件有变化。\n"+output.read_text(encoding="utf8").strip()


class Bridge:
    def __init__(self, root, team, owner, post, runner=run_job):
        self.root, self.team, self.owner = root, team, owner
        self.post, self.runner = post, runner
        root.mkdir(parents=True, exist_ok=True)
        self.db = sqlite3.connect(root / "jobs.sqlite3", check_same_thread=False)
        self.db.execute("CREATE TABLE IF NOT EXISTS jobs(k TEXT PRIMARY KEY,thread TEXT,status TEXT)")
        self.db.execute("UPDATE jobs SET status='上次运行中断，请检查副本' WHERE status='运行中'")
        self.db.commit()
        self.lock = threading.Lock()
        self.active = None

    def receive(self, payload):
        item = command(payload,self.team,self.owner)
        if not item:
            return
        channel, thread, ts, text = item
        key, group = channel+"-"+ts, channel+"-"+thread
        with self.lock, self.db:
            if self.db.execute("SELECT 1 FROM jobs WHERE k=?", (key,)).fetchone():
                return
            last = self.db.execute("SELECT thread,status FROM jobs WHERE thread=? ORDER BY rowid DESC LIMIT 1",
                                   (group,)).fetchone()
            if text == "进度":
                row = last or self.db.execute("SELECT thread,status FROM jobs ORDER BY rowid DESC LIMIT 1").fetchone()
                reply = "任务 "+row[0]+" · "+row[1] if row else "还没有任务。"
            elif not text.startswith("开发 ") or not 1 <= len(text[3:].strip()) <= 4000:
                reply = "发送「开发 具体要求」或「进度」。同一线程沿用代码副本。"
            elif self.active:
                reply = "正在执行另一项任务，本条未排队，请稍后重发。"
            elif abs(time.time()-float(ts)) > 600:
                reply = "消息超过十分钟，未执行，请重新发送。"
            else:
                self.db.execute("INSERT INTO jobs VALUES(?,?,?)",(key,group,"运行中"))
                self.db.commit()
                self.active = key
                threading.Thread(target=self.work,args=(item,key,group),daemon=False).start()
                return
        self.post(channel,thread,reply)

    def work(self, item, key, group):
        channel, thread, _, text = item
        status = "执行失败，请在电脑查看任务目录"
        try:
            self.post(channel,thread,"已接收 · "+group+"，正在本机副本中执行。")
            answer = self.runner(self.root/group/"source", text[3:].strip())
            status = "已返回结果，待本机检查"
            if re.search(r"(?i)(?:sk-|xox[baprs]-|xapp-|gh[pousr]_|github_pat_|bearer\s|password|token\s*[:=]|BEGIN .*PRIVATE KEY)",answer):
                answer = "结果可能包含敏感内容，仅保存在本机。"
            reply = status+"，主目录未合并。\n"+answer[:1500]
        except subprocess.TimeoutExpired:
            reply = status = "已达到 20 分钟限制，任务中止。"
        except Exception:
            reply = status
        finally:
            with self.lock, self.db:
                self.db.execute("UPDATE jobs SET status=? WHERE k=?", (status,key))
                self.active = None
        self.post(channel,thread,reply)


def protect(data, decrypt=False):
    """Windows DPAPI, current user scope, no interactive OS prompts."""
    from ctypes import wintypes
    class Blob(ctypes.Structure):
        _fields_ = [("size", wintypes.DWORD), ("ptr", ctypes.c_void_p)]
    buffer = ctypes.create_string_buffer(data)
    source = Blob(len(data), ctypes.addressof(buffer))
    dest = Blob()
    api = ctypes.WinDLL("crypt32", use_last_error=True)
    call = api.CryptUnprotectData if decrypt else api.CryptProtectData
    if not call(ctypes.byref(source), None, None, None, None, 1, ctypes.byref(dest)):
        raise ctypes.WinError(ctypes.get_last_error())
    try:
        return ctypes.string_at(dest.ptr, dest.size)
    finally:
        ctypes.memset(dest.ptr, 0, dest.size)
        ctypes.windll.kernel32.LocalFree(ctypes.c_void_p(dest.ptr))


def save_login(path, login):
    encrypted = protect(json.dumps(login).encode())
    path.parent.mkdir(exist_ok=True, parents=True)
    with tempfile.NamedTemporaryFile(dir=path.parent, delete=False) as tmp:
        tmp.write(encrypted)
    try:
        os.replace(tmp.name, path)
    finally:
        Path(tmp.name).unlink(missing_ok=True)


def load_login(path):
    return json.loads(protect(path.read_bytes(), decrypt=True))


def main():
    from slack_sdk import WebClient
    from slack_sdk.socket_mode import SocketModeClient
    from slack_sdk.socket_mode.response import SocketModeResponse
    owner = os.environ.pop("MORI_SLACK_OWNER","").strip()
    app = os.environ.pop("MORI_SLACK_APP","").strip()
    bot = os.environ.pop("MORI_SLACK_BOT","").strip()
    path = DATA / "login.dpapi"
    if "--forget" in sys.argv:
        path.unlink(missing_ok=True)
        print("已清除本机保存的登录信息。已运行的窗口需要单独关闭。")
        return
    remember = "--setup" in sys.argv or "--reset" in sys.argv
    if remember and path.exists() and "--reset" not in sys.argv:
        try:
            owner, app, bot = load_login(path)
        except Exception:
            sys.exit("无法解密，请用当前 Windows 账户运行 Start-Slack.cmd --reset 重新配置。")
        remember = False
        print("已读取本机加密配置，正在连接 Slack…", flush=True)
    elif remember:
        hint = ROOT / "work/slack-owner.txt"
        if not owner and hint.exists():
            owner = hint.read_text(encoding="utf-8-sig").strip()
        print("请核对 Slack 成员 ID。连接成功后会用当前 Windows 账户加密保存，输入时不显示。")
        owner = input(f"成员 ID [{owner}] > ").strip() or owner
        app = app or getpass.getpass("App Token (xapp-) > ").strip()
        bot = bot or getpass.getpass("Bot Token (xoxb-) > ").strip()
    if not (re.fullmatch("U[A-Z0-9]{5,}",owner) and app.startswith("xapp-") and bot.startswith("xoxb-")):
        sys.exit("缺少 Slack 配置，请运行 Start-Slack.cmd。")
    web = WebClient(token=bot,timeout=12)
    team = web.auth_test()["team_id"]
    def post(channel,thread,text):
        web.chat_postMessage(channel=channel,thread_ts=thread,text=text,mrkdwn=False,
                             unfurl_links=False,unfurl_media=False,parse="none")
    bridge = Bridge(DATA,team,owner,post)
    client = SocketModeClient(app_token=app,web_client=web)
    def listen(socket,req):
        socket.send_socket_mode_response(SocketModeResponse(envelope_id=req.envelope_id))
        if req.type=="events_api":
            bridge.receive(req.payload)
    client.socket_mode_request_listeners.append(listen)
    client.connect()
    if remember:
        try:
            save_login(path, [owner, app, bot])
            print("登录信息已加密保存，下次双击即可连接。", flush=True)
        except OSError:
            print("加密保存失败，本次仍可使用。", flush=True)
    print("Slack 已连接。保持窗口开启，按 Ctrl+C 结束。",flush=True)
    try:
        threading.Event().wait()
    finally:
        client.close()


if __name__=="__main__":
    import logging
    logging.disable(logging.CRITICAL)
    try:
        main()
    except KeyboardInterrupt:
        pass
    except Exception as exc:
        sys.exit("连接失败，请检查网络或运行 Start-Slack.cmd --reset 重新配置。"+type(exc).__name__)
