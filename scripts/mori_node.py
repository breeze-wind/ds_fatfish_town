"""Personal Windows worker. SSH carries queue data only, never Codex credentials."""
import argparse
import difflib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import time

ROOT = Path(__file__).resolve().parents[1]
WORK = ROOT / "work" / "node"
REMOTE = "docker exec -i mori-mobile-917bc27 python -m cyber_habitat.node"


def rpc(**payload):
    target = os.environ["MORI_NODE_SSH"]
    cmd = ["ssh.exe", "-o", "BatchMode=yes", "-o", "StrictHostKeyChecking=yes",
           "-o", "ConnectTimeout=8", "-p", os.getenv("MORI_NODE_PORT", "22"), target, REMOTE]
    raw = subprocess.run(cmd, input=json.dumps(payload).encode(), stdout=subprocess.PIPE,
                         timeout=30, check=True).stdout
    return json.loads(raw)


def generate(task, directory):
    output = directory / "answer.txt"
    exe = shutil.which("codex.cmd") or shutil.which("codex.exe")
    if not exe:
        raise RuntimeError("Codex CLI unavailable")
    args = [exe,"exec","--ignore-user-config","--ephemeral","-s","read-only",
            "--skip-git-repo-check","-o",str(output),"-"]
    subprocess.run(args, cwd=directory, input=task.encode(), timeout=450, check=True,
                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    return re.sub(r"^\x60\x60\x60(?:python|json)?\s*|\s*\x60\x60\x60$", "", output.read_text(encoding="utf8").strip())


def build(job):
    WORK.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(dir=WORK) as tmp:
        folder = Path(tmp)
        task = job["task"]
        match = re.match(r"([a-z_]+\.py)\s+(.+)",task,re.S)
        prompt = "仅根据下面的材料作答，不调用工具，不访问任何文件。不输出密钥。"
        if match:
            name, goal = match.groups()
            path = "src/cyber_habitat/" + name
            original = subprocess.check_output(["git","show","HEAD:"+path],cwd=ROOT).decode()
            edit = json.loads(generate(prompt+"只输出 JSON，old 为唯一的原文片段，new 为替换片段。需求："+goal+"\n源码："+original,folder))
            old,new = edit["old"],edit["new"]
            if not old.strip() or original.count(old)!=1 or old==new:
                raise ValueError("ambiguous patch")
            changed = original.replace(old,new)
            compile(changed,name,"exec")
            artifact = "".join(difflib.unified_diff(original.splitlines(True),changed.splitlines(True),"a/"+path,"b/"+path))
            source = folder / path
            source.parent.mkdir(parents=True)
            source.write_text(original,encoding="utf8",newline="\n")
            subprocess.run(["git","init","-q"],cwd=folder,check=True)
            subprocess.run(["git","apply","--check","-"],cwd=folder,input=artifact.encode(),check=True)
        else:
            artifact = generate(prompt+"只输出完整可用的 Python 3 源码，使用标准库。需求："+task,folder)
            compile(artifact,"main.py","exec")
        if not artifact.strip() or len(artifact)>60000:
            raise ValueError("invalid output")
        return artifact


def once():
    job = rpc(op="claim")
    if not job:
        return False
    print("Working",job["id"],flush=True)
    try:
        result = build(job)
        op = "done"
    except Exception as exc:
        result = "开发或检查未通过 "+type(exc).__name__
        op = "fail"
    for attempt in range(5):
        try:
            accepted = rpc(op=op,ticket=job["ticket"],text=result)
            print(job["id"],op,accepted,flush=True)
            return True
        except (OSError, subprocess.SubprocessError, ValueError):
            time.sleep(8)
    return True


if __name__=="__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--once",action="store_true")
    args = parser.parse_args()
    import msvcrt
    WORK.mkdir(parents=True,exist_ok=True)
    lock = (WORK / "worker.lock").open("a+b")
    lock.seek(0)
    try:
        msvcrt.locking(lock.fileno(),msvcrt.LK_NBLCK,1)
    except OSError:
        raise SystemExit("Already running")
    stop = WORK / "stop"
    stop.unlink(missing_ok=True)
    while not stop.exists():
        (WORK / "heartbeat").write_text(str(os.getpid()))
        try:
            worked = once()
        except (OSError,subprocess.SubprocessError,ValueError) as exc:
            print(type(exc).__name__,flush=True)
            worked = False
        if args.once:
            break
        for _ in range(2 if worked else 25):
            if stop.exists():
                break
            time.sleep(1)
