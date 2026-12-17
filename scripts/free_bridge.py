"""One socket-activated request. Only expose Kilo free chat to the mobile backend."""
import json
import sys
from urllib.request import build_opener, ProxyHandler, HTTPRedirectHandler, Request


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def main():
    payload = json.loads(sys.stdin.buffer.readline(262145))
    with open("/var/lib/mori-ofm/settings.json", encoding="utf8") as config:
        key = json.load(config)["forwardKey"]
    body = dict(model="kilo-auto/free", messages=payload["messages"],
                max_tokens=350, stream=False)
    if payload.get("json"):
        body["response_format"] = {"type": "json_object"}
    request = Request("http://127.0.0.1:18902/v1/chat/completions",
                      data=json.dumps(body).encode(),
                      headers={"Content-Type": "application/json", "Authorization": "Bearer " + key})
    with build_opener(ProxyHandler({}), NoRedirect).open(request, timeout=6) as response:
        answer = json.loads(response.read(131073))["choices"][0]["message"]["content"]
    if isinstance(answer, str) and answer.strip():
        if payload.get("json") and not isinstance(json.loads(answer), dict):
            return
        print(json.dumps(answer.strip()[:2000]), flush=True)


if __name__ == "__main__":
    try:
        main()
    except Exception:
        sys.exit(1)
