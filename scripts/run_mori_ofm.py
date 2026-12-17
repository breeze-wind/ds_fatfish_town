"""Start the existing Mori service with a DSH Our Free Model loopback gateway."""
from __future__ import annotations

import argparse
import ipaddress
import json
import os
import subprocess
import sys
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.request import HTTPRedirectHandler, ProxyHandler, Request, build_opener

ROOT = Path(__file__).resolve().parents[1]


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, request, fp, code, msg, headers, newurl):
        return None


def read_gateway(path: Path, *, standalone: bool = False) -> tuple[str, str]:
    settings = json.loads(path.read_text(encoding="utf-8-sig"))
    if not isinstance(settings, dict):
        raise ValueError("本机网关设置无效。")
    forward = (
        {"enabled": settings.get("enabled") is not False, "host": "127.0.0.1",
         "port": settings.get("standalonePort", 18900)}
        if standalone else settings.get("forward")
    )
    if not isinstance(forward, dict) or forward.get("enabled") is not True:
        raise ValueError("请先启动并启用 OFM 网关。")
    host = forward.get("host", "127.0.0.1")
    try:
        address = ipaddress.ip_address("127.0.0.1" if host == "localhost" else host)
    except ValueError as exc:
        raise ValueError("仅连接本机回环网关。") from exc
    port = forward.get("port", 18899)
    if not address.is_loopback or type(port) is not int or not 1 <= port < 65536:
        raise ValueError("本机网关的地址或端口无效。")
    key = settings.get("forwardKey")
    if not isinstance(key, str) or not key or len(key) > 512 or not key.isascii() or not key.isprintable() or any(c.isspace() for c in key):
        raise ValueError("网关尚未生成本机密钥。请保持 DSH 运行，并确认网关已启动。")
    authority = f"[{address}]" if address.version == 6 else str(address)
    return f"http://{authority}:{port}/v1", key


def models_at(base: str, key: str) -> list[str]:
    request = Request(base + "/models", headers={"Authorization": "Bearer " + key})
    with build_opener(ProxyHandler({}), NoRedirect).open(request, timeout=8) as response:
        data = response.read(1_048_577)
    if len(data) > 1_048_576:
        raise ValueError("模型列表太大。")
    entries = json.loads(data)["data"]
    if not isinstance(entries, list):
        raise ValueError("网关未返回标准模型列表。")
    return list(dict.fromkeys(item["id"] for item in entries if isinstance(item, dict)
                             and isinstance(item.get("id"), str) and 0 < len(item["id"]) <= 200
                             and item["id"].isprintable()))


def main() -> int:
    home = Path(os.environ.get("DSH_HOME") or Path.home() / ".dsh").expanduser()
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--settings", type=Path)
    parser.add_argument("--standalone", action="store_true", help="Use the standalone OFM service settings")
    parser.add_argument("--sdk", action="store_true", help="Use isolated DSH SDK turns instead of direct HTTP")
    parser.add_argument("--model", help="Exact model ID returned by the local gateway")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--list-models", action="store_true")
    mode.add_argument("--probe", action="store_true",
                      help="Verify one synthetic model response without opening the Mori database")
    parser.add_argument("--db", type=Path, default=ROOT / "data" / "world.sqlite3")
    args = parser.parse_args()
    ofm_home = Path(os.environ.get("OFM_HOME") or Path.home() / ".our-free-model").expanduser()
    settings = args.settings or (ofm_home if args.standalone else home / "our-free-model") / "settings.json"
    try:
        base, key = read_gateway(settings, standalone=args.standalone)
        models = models_at(base, key)
        if not models:
            raise ValueError("本机网关返回了空模型列表。请先在 DSH 确认有可用模型。")
        if args.list_models or not args.model:
            print(f"DSH 本机网关已连接：{base}")
            for index, model in enumerate(models, 1):
                print(f"{index:>3}  {model}")
        if args.list_models:
            return 0
        selected = args.model
        if not selected:
            choice = int(input("选择用于大肥鱼的模型编号："))
            if not 1 <= choice <= len(models):
                raise ValueError("编号不在列表中。")
            selected = models[choice - 1]
        if selected not in models:
            raise ValueError("指定模型不在网关的当前列表中。")
    except FileNotFoundError:
        print("未找到 OFM 设置文件。可以通过 --settings 指定正确文件。", file=sys.stderr)
        return 1
    except PermissionError:
        print("当前用户无权读取 OFM 设置或访问网关。请检查文件和运行用户权限。", file=sys.stderr)
        return 1
    except HTTPError as exc:
        print(f"本机网关拒绝模型列表请求（HTTP {exc.code}）。", file=sys.stderr)
        return 1
    except (URLError, TimeoutError, OSError):
        print("未连接到 OFM 网关。请确认对应的 OFM 服务正在运行。", file=sys.stderr)
        return 1
    except (ValueError, TypeError, KeyError, AttributeError, EOFError) as exc:
        if type(exc) is ValueError and str(exc).startswith(("请", "仅", "本机", "网关", "模型", "编号", "指定")):
            print(str(exc), file=sys.stderr)
        else:
            print("设置或模型选择无效。", file=sys.stderr)
        return 1

    env = os.environ.copy()
    if args.sdk and os.name == "nt" and not env.get("HABITAT_DSH_SDK_BIN"):
        env.setdefault("HABITAT_DSH_SDK_NODE", "E:/node.js/node.exe")
        env.setdefault("HABITAT_DSH_SDK_CLI", "E:/deepseek-harness/apps/cli/lib/bin.js")
    env.update(PYTHONPATH=str(ROOT / "src"), PYTHONUTF8="1", HABITAT_HOST="127.0.0.1",
               HABITAT_AI_PROVIDER="dsh-sdk" if args.sdk else "dsh-ofm", HABITAT_AI_BASE_URL=base, HABITAT_AI_MODEL=selected,
               HABITAT_DSH_OFM_KEY=key)
    if args.probe:
        code = (
            "from cyber_habitat.ai import ModelUnavailable, OpenAICompatibleModel\n"
            "try:\n"
            "    reply = OpenAICompatibleModel().complete(["
            "{'role':'user','content':'Connectivity test. Reply with exactly MORI_OFM_OK.'}])\n"
            "except ModelUnavailable as exc:\n"
            "    raise SystemExit(f'OFM 模型探测失败：{exc}') from None\n"
            "if 'MORI_OFM_OK' not in reply:\n"
            "    raise SystemExit('OFM 有回复，但未返回预期的测试标记。')\n"
            "print('OFM 模型探测通过。')"
        )
        return subprocess.call([sys.executable, "-u", "-c", code], cwd=ROOT, env=env)
    print(f"正在用 DSH 云端代理启动 Mori：{selected}", flush=True)
    return subprocess.call([sys.executable, "-u", "-m", "cyber_habitat", "--db", str(args.db), "serve"],
                           cwd=ROOT, env=env)


if __name__ == "__main__":
    raise SystemExit(main())
