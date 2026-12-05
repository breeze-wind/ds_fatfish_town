"""Start a local KoboldCpp model and run Mori through the DSH SDK."""
from __future__ import annotations

import argparse
import os
from pathlib import Path
import socket
import subprocess
import sys
from time import monotonic, sleep
from urllib.error import URLError

from run_mori_ofm import ROOT, models_at

FILENAME = "qwen2.5-0.5b-instruct-q4_k_m.gguf"


def available(port):
    with socket.socket() as sock:
        try:
            sock.bind(("127.0.0.1", port))
            return True
        except OSError:
            return False


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    default_model = ROOT / "work" / "local-models" / FILENAME
    parser.add_argument("--model-file", type=Path, default=default_model)
    parser.add_argument("--kobold", type=Path, default=Path(os.environ.get(
        "HABITAT_KOBOLD_BIN", "E:/AI/KoboldCpp/koboldcpp.exe")))
    parser.add_argument("--model-port", type=int, default=5107)
    parser.add_argument("--db", type=Path, default=ROOT / "data" / "world.sqlite3")
    parser.add_argument("--vulkan", action="store_true", help="Use Vulkan rather than CPU")
    parser.add_argument("--direct", action="store_true", help="Use local inference without the DSH SDK")
    parser.add_argument("--probe", action="store_true", help="Verify one synthetic response and shut down")
    args = parser.parse_args()
    model = args.model_file.resolve()
    binary = args.kobold.resolve()
    print(f"本机模型文件：{model}", flush=True)
    if not 1024 <= args.model_port <= 65535 or args.model_port == 18899 or not available(args.model_port):
        print("本机模型端口被占用或无效，请换一个端口。", file=sys.stderr)
        return 1
    if not binary.is_file() or binary.suffix.lower() != ".exe":
        print("没有找到 KoboldCpp 可执行文件，请用 --kobold 指定。", file=sys.stderr)
        return 1
    try:
        with model.open("rb") as opened:
            if opened.read(4) != b"GGUF":
                raise ValueError("不是完整 GGUF")
    except (ValueError, OSError):
        print("还没有可用 GGUF 文件。请下载完成，或用 --model-file 指定本机模型。", file=sys.stderr)
        return 1

    logs = ROOT / "work" / "local-models"
    logs.mkdir(parents=True, exist_ok=True)
    with (logs / "koboldcpp.log").open("wb") as log:
        cmd = [str(binary), "--model", str(model), "--host", "127.0.0.1", "--port",
               str(args.model_port), "--contextsize", "4096", "--quiet"]
        cmd.extend(["--usevulkan", "--gpulayers", "99"] if args.vulkan else ["--usecpu"])
        local = subprocess.Popen(cmd, cwd=logs, stdin=subprocess.DEVNULL, stdout=log,
                                 stderr=subprocess.STDOUT, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    try:
        base = f"http://127.0.0.1:{args.model_port}/v1"
        print("正在加载本机模型…", flush=True)
        deadline = monotonic() + 70
        ids = []
        while monotonic() < deadline and local.poll() is None:
            try:
                ids = models_at(base, "mori-local-only")
                if ids:
                    break
            except (OSError, ValueError, URLError):
                pass
            sleep(1)
        if not ids:
            print("本机模型未就绪；请看 work/local-models/koboldcpp.log。", file=sys.stderr)
            return 1

        env = os.environ.copy()
        if not env.get("HABITAT_DSH_SDK_BIN"):
            env.setdefault("HABITAT_DSH_SDK_NODE", "E:/node.js/node.exe")
            env.setdefault("HABITAT_DSH_SDK_CLI", "E:/deepseek-harness/apps/cli/lib/bin.js")
        env.update(PYTHONPATH=str(ROOT / "src"), PYTHONUTF8="1", HABITAT_HOST="127.0.0.1",
                   HABITAT_AI_PROVIDER="openai" if args.direct else "dsh-sdk-local",
                   HABITAT_AI_BASE_URL=base, HABITAT_AI_MODEL=ids[0], HABITAT_OFFLINE="1",
                   HABITAT_LOCAL_MODEL_KEY="", HABITAT_AI_API_KEY="")
        if args.probe:
            code = ("from cyber_habitat.ai import OpenAICompatibleModel;"
                    "m=OpenAICompatibleModel(); assert m.is_local and m.offline_only;"
                    "print(m.complete([{'role':'system','content':'你是Mori，只用一句中文简短回答'},"
                    "{'role':'user','content':'你好，请说测试成功'}]))")
            return subprocess.call([sys.executable, "-c", code], cwd=ROOT, env=env)
        print(f"本机推理已就绪：{ids[0]}；打开 Mori 聊天。", flush=True)
        return subprocess.call([sys.executable, "-u", "-m", "cyber_habitat", "--db", str(args.db), "serve"],
                               cwd=ROOT, env=env)
    finally:
        if local.poll() is None:
            local.terminate()
            try:
                local.wait(timeout=5)
            except subprocess.TimeoutExpired:
                local.kill()
                local.wait()


if __name__ == "__main__":
    raise SystemExit(main())
