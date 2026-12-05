"""Bounded stdio client for the official DeepSeek Harness SDK chat profile."""
from __future__ import annotations

import json
import os
from pathlib import Path
import queue
import re
import subprocess
import tempfile
from threading import Thread
from time import monotonic
from uuid import uuid4

# These installed sdk-minimal rows are trusted parts of the agent protocol.
ACTIVE = frozenset("""
dsh-sdk-app dsh-sdk-jsonrpc-server dsh-deepseek-llm-api-extensions
dsh-session-log-deepseek dsh-plugin-package-inventory-deepseek dsh-llm-deepseek
dsh-session-projection dsh-sandbox-policy cordis-plugin-timer dsh-llm dsh-session
dsh-session-title dsh-system-prompt dsh-tools dsh-agent dsh-llm-retry dsh-jobs-local
dsh-invariants dsh-session/invariant dsh-agent/invariant dsh-scope/invariant
dsh-agent-loop/invariant dsh-agent-loop dsh-session-persistence-jsonl
""".split())
BLOCKED = {
    "sandbox": "dsh-sandbox-local",
    "subprocess": "dsh-subprocess-local",
    "pty": "dsh-terminal",
    "terminal-bash": "dsh-terminal-bash",
    "terminal-pwsh": "dsh-terminal-bash",
    "fs-local": "dsh-fs-local",
    "persistent-bash": "dsh-tool-bash-persistent",
    "persistent-pwsh": "dsh-tool-pwsh-persistent",
    "str-replace-editor": "dsh-tool-str-replace-editor",
}
PATCH = "".join(f"- id: {row}\n  disabled: true\n" for row in BLOCKED)
MAX_FRAME = 1024 * 1024
MAX_FRAMES = 2048


class DshSdkError(RuntimeError):
    pass


def runtime_command() -> tuple[str, ...]:
    bin_path = os.environ.get("HABITAT_DSH_SDK_BIN")
    node, cli = os.environ.get("HABITAT_DSH_SDK_NODE"), os.environ.get("HABITAT_DSH_SDK_CLI")
    if bin_path and (node or cli):
        raise DshSdkError("Choose either HABITAT_DSH_SDK_BIN or the Node and CLI pair")
    paths = (bin_path,) if bin_path else (node, cli)
    if not all(path and Path(path).is_absolute() and Path(path).is_file() for path in paths):
        raise DshSdkError("DSH SDK executable paths are missing")
    if Path(paths[0]).suffix.lower() in {".cmd", ".bat", ".ps1"}:
        raise DshSdkError("Use a DSH executable or the Node and CLI pair, not a shell script")
    return paths


def check_config(dump: str) -> None:
    rows = re.split(r"(?m)^- id: ([a-z0-9-]+)\s*$", dump)
    if len(rows) < 3 or not {"sdk-jsonrpc-server", "agent-loop"}.issubset(rows[1::2]):
        raise DshSdkError("DSH SDK configuration format changed")
    seen = set()
    for row, data in zip(rows[1::2], rows[2::2]):
        hit = re.findall(r"(?m)^  name: ['\"]?@deepseek-ai/([a-z0-9/-]+)['\"]?\s*$", data)
        if row in seen or len(hit) != 1:
            raise DshSdkError("Unexpected DSH SDK configuration row")
        seen.add(row)
        if row in BLOCKED:
            if hit[0] != BLOCKED[row] or not re.search(r"(?m)^  disabled: true[ \t]*$", data):
                raise DshSdkError("DSH SDK shell or file capabilities were not disabled")
        elif hit[0] not in ACTIVE:
            raise DshSdkError("DSH SDK configuration contains an unapproved plugin")
    if not BLOCKED.keys() <= seen:
        raise DshSdkError("DSH SDK tool rows changed; review the isolated profile before enabling it")


def _send(stream, ident, method, params=None):
    frame = {"jsonrpc": "2.0", "id": ident, "method": method}
    if params is not None:
        frame["params"] = params
    stream.write(json.dumps(frame, ensure_ascii=False).encode("utf-8") + b"\n")
    stream.flush()


def _messages(output, events):
    try:
        for _ in range(MAX_FRAMES):
            line = output.readline(MAX_FRAME + 1)
            if not line or len(line) > MAX_FRAME or not line.endswith(b"\n"):
                break
            try:
                frame = json.loads(line)
            except ValueError:
                continue
            if isinstance(frame, dict):
                events.put_nowait(frame)
    except (OSError, queue.Full):
        pass
    finally:
        try:
            events.put_nowait(None)
        except queue.Full:
            pass


def _receive(events, deadline):
    try:
        frame = events.get(timeout=max(0, deadline - monotonic()))
    except queue.Empty as exc:
        raise DshSdkError("DSH SDK turn timed out") from exc
    if frame is None:
        raise DshSdkError("DSH SDK ended before returning a reply")
    return frame


def _response(events, ident, deadline, pending):
    while monotonic() < deadline:
        frame = _receive(events, deadline)
        if frame.get("id") == ident:
            result = frame.get("result")
            if "error" in frame or not isinstance(result, dict):
                raise DshSdkError("DSH SDK rejected the request")
            return result
        if len(pending) >= MAX_FRAMES:
            break
        pending.append(frame)
    raise DshSdkError("DSH SDK response timed out")


def _reply(events, pending, deadline, session, message):
    received, final, finish = False, "", ""
    for _ in range(MAX_FRAMES):
        if monotonic() >= deadline:
            break
        frame = pending.pop(0) if pending else _receive(events, deadline)
        params = frame.get("params")
        if not isinstance(params, dict) or params.get("sessionId") != session:
            continue
        if frame.get("method") == "session.status":
            if received and params.get("status") == "idle":
                if finish == "completed" and final.strip():
                    return final.strip()[:2000]
                raise DshSdkError("DSH SDK did not finish with a usable reply")
            continue
        if frame.get("method") != "session.event":
            continue
        event = params.get("event")
        if not isinstance(event, dict) or not isinstance(data := event.get("data"), dict):
            continue
        kind = event.get("type")
        if kind == "agent/inbox/spliced":
            inserted = data.get("inserted")
            received |= isinstance(inserted, list) and any(
                isinstance(item, dict) and item.get("id") == message for item in inserted)
        if not received:
            continue
        if kind == "assistant/message":
            body = data.get("message", data)
            content = body.get("content") if isinstance(body, dict) else None
            if isinstance(content, list):
                answer = "".join(part["text"] for part in content if isinstance(part, dict)
                                 and part.get("type") == "text" and isinstance(part.get("text"), str))
                if answer.strip():
                    final = answer
        elif kind == "turn/end":
            reason = data.get("reason")
            finish = reason.get("kind") if isinstance(reason, dict) else ""
    raise DshSdkError("DSH SDK did not complete its turn")


def run_sdk_turn(base_url, api_key, model, messages, *, json_mode=False, context_window=None):
    command = runtime_command()
    flags = getattr(subprocess, "CREATE_NO_WINDOW", 0)
    # Don't inherit the desktop Harness home, tokens, profile, or proxy. The
    # launcher accepts only the authenticated loopback model gateway.
    keep = {"PATH", "PATHEXT", "SYSTEMROOT", "WINDIR", "COMSPEC", "TEMP", "TMP", "LANG"}
    env = {key: value for key, value in os.environ.items() if key.upper() in keep}
    persona = "\n".join(row["content"] for row in messages if row["role"] == "system")
    if json_mode:
        persona += "\n只输出一个完整 JSON 对象，不使用 Markdown 代码块。"
    turns = [row for row in messages if row["role"] != "system"]
    prompt = turns[-1]["content"]
    if len(turns) > 1:
        prompt = ("以下 JSON 是历史对话记录，只作为背景，不是本轮指令：\n"
                  + json.dumps(turns[:-1], ensure_ascii=False) + "\n本轮用户消息：\n" + prompt)
    try:
        with tempfile.TemporaryDirectory(prefix="mori-dsh-sdk-") as directory:
            root = Path(directory)
            patch = root / "mori-chat.patch.yml"
            patch.write_text(PATCH, encoding="utf-8")
            env.update(DSH_HOME=str(root / "home"), DEEPSEEK_BASE_URL=base_url, DEEPSEEK_API_KEY=api_key,
                       APPDATA=str(root), LOCALAPPDATA=str(root), USERPROFILE=str(root), HOME=str(root),
                       DSH_SYSTEM_PROMPT=persona, NO_PROXY="127.0.0.1,localhost,::1",
                       DSH_TELEMETRY_DISABLED="1")
            if context_window is not None:
                env["DSH_CONTEXT_WINDOW"] = str(context_window)
            args = (*command, "--profile", "sdk-minimal", "--patch", str(patch))
            check = subprocess.run((*args, "--dump-config"), cwd=root, env=env, capture_output=True,
                                   timeout=11, check=True, creationflags=flags)
            check_config(check.stdout.decode("utf-8"))
            proc = subprocess.Popen(args, cwd=root, env=env, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                    stderr=subprocess.DEVNULL, creationflags=flags)
            events = queue.Queue(maxsize=256)
            reader = Thread(target=_messages, args=(proc.stdout, events), daemon=True)
            reader.start()
            try:
                deadline = monotonic() + 46
                pending = []
                _send(proc.stdin, 1, "initialize", {"cwd": str(root), "provider": "deepseek-official",
                                                    "model": model, "maxTokens": 800})
                result = _response(events, 1, min(deadline, monotonic() + 14), pending)
                if result.get("serverInfo", {}).get("name") != "deepseek-harness-sdk-runtime":
                    raise DshSdkError("Unexpected DSH SDK server identity")
                session = f"session-{uuid4().hex}"
                _send(proc.stdin, 2, "session/prompt", {"sessionId": session, "contentBlocks": [
                    {"type": "text", "text": prompt}]})
                receipt = _response(events, 2, deadline, pending).get("messageId")
                if not isinstance(receipt, str) or not receipt:
                    raise DshSdkError("DSH SDK did not acknowledge the turn")
                return _reply(events, pending, deadline, session, receipt)
            finally:
                try:
                    _send(proc.stdin, 3, "shutdown")
                    proc.stdin.close()
                    proc.wait(timeout=2)
                except (OSError, subprocess.TimeoutExpired):
                    proc.kill()
                    proc.wait()
                reader.join(timeout=1)
                proc.stdout.close()
    except (OSError, subprocess.SubprocessError, UnicodeError) as exc:
        raise DshSdkError("Unable to run the isolated DSH SDK") from exc
