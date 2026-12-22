import json
import shutil
import sqlite3
import sys
import threading
import unittest
import uuid
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "src"))

from cyber_habitat.service import HabitatHTTPServer
from cyber_habitat.store import SCHEMA_VERSION, SQLiteEventStore


class ServiceTests(unittest.TestCase):
    def setUp(self):
        self.temp = Path(__file__).resolve().parents[1] / "work" / uuid.uuid4().hex
        self.temp.mkdir(parents=True)
        self.db_path = self.temp / "world.sqlite3"
        self.server = None
        self.thread = None
        self._start_server()

    def tearDown(self):
        self._stop_server()
        shutil.rmtree(self.temp)

    def _start_server(self):
        self.server = HabitatHTTPServer(("127.0.0.1", 0), str(self.db_path), 7, 0)
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        host, port = self.server.server_address
        self.base_url = f"http://{host}:{port}"

    def _stop_server(self):
        if self.server is not None:
            self.server.shutdown()
            self.server.server_close()
            self.thread.join(timeout=2)
            self.server = None

    def request(self, method, path, payload=None):
        data = json.dumps(payload).encode("utf-8") if payload is not None else None
        request = Request(self.base_url + path, data=data, method=method,
                          headers={"Content-Type": "application/json"} if data is not None else {})
        try:
            response = urlopen(request, timeout=3)
        except HTTPError as error:
            response = error
        try:
            return response.code, json.loads(response.read().decode("utf-8"))
        finally:
            response.close()

    def test_mobile_activity_private_and_public(self):
        import hashlib
        from cyber_habitat.node import run
        from cyber_habitat.service import asks_mobile_activity
        self.request("POST","/residents",{"id":"mori","name":"Mori"})
        m=self.server.mobile
        m.secret,m.resident_id,m.root="x"*40,"mori",self.temp
        owner="y"*40
        run(m.root,"phone","电脑开发 私有测试")
        (m.root/".node"/"owner.sha256").write_text(hashlib.sha256(owner.encode()).hexdigest())
        def ask(token,question):
            req=Request(self.base_url+"/mobile/chat",data=json.dumps({"message":question}).encode(),
                        headers={"Authorization":"Bearer "+token,"Content-Type":"application/json"})
            with urlopen(req,timeout=4) as r:
                return json.load(r)["messages"][-1]["content"]
        self.assertIn("排队",ask(owner,"在干啥？"))
        claim=run(m.root,"claim")
        self.assertIn("私有测试",ask(owner,"大肥鱼，你现在在忙什么呀？"))
        run(m.root,"done","ok",claim["ticket"])
        self.assertIn("验收",ask(owner,"干嘛呢"))
        self.assertNotIn("私有测试",ask(m.secret,"你干啥"))
        self.assertNotIn("私有测试",str(self.server.store.conversation("mori")))
        for question in ("你能干啥","你觉得我应该做什么","你在干什么工作，能发我吗"):
            self.assertFalse(asks_mobile_activity(question))

    def test_create_submit_block_and_restore_after_restart(self):
        status, created = self.request("POST", "/residents", {"id": "mori", "name": " Mori "})
        self.assertEqual(status, 201)
        self.assertEqual(created["resident"]["name"], "Mori")

        status, result = self.request("POST", "/residents/mori/actions", {"kind": "learn"})
        self.assertEqual(status, 200)
        self.assertTrue(result["decision"]["allowed"])
        self.assertEqual(result["resident"]["growth"], 32)
        self.assertEqual(result["resident"]["energy"], 60)

        status, result = self.request("POST", "/residents/mori/actions", {"kind": "attack"})
        self.assertEqual(status, 200)
        self.assertFalse(result["decision"]["allowed"])
        self.assertEqual(result["resident"]["growth"], 32)

        self._stop_server()
        self._start_server()
        status, result = self.request("GET", "/residents/mori")
        self.assertEqual(status, 200)
        self.assertEqual(result["resident"]["growth"], 32)
        status, result = self.request("GET", "/events?limit=20")
        self.assertEqual(status, 200)
        self.assertEqual([event["type"] for event in result["events"]], [
            "resident.created", "action.applied", "action.blocked"
        ])

    def test_health_and_input_validation(self):
        self.assertEqual(self.request("GET", "/healthz"), (200, {"status": "ok"}))
        self.assertEqual(self.request("GET", "/readyz"), (200, {"status": "ok"}))
        self.assertEqual(self.request("POST", "/residents", {"name": ""})[0], 400)
        self.request("POST", "/residents", {"id": "mori", "name": "Mori"})
        self.assertEqual(self.request("POST", "/residents", {"id": "mori", "name": "Again"})[0], 409)
        self.assertEqual(self.request("POST", "/residents/mori/actions", {"kind": "fly"})[0], 400)
        self.assertEqual(self.request("GET", "/events?limit=9999")[0], 400)
        self.assertEqual(self.request("GET", "/unknown")[0], 404)

        request = Request(self.base_url + "/healthz", headers={"Host": "attacker.example"})
        try:
            response = urlopen(request, timeout=3)
        except HTTPError as error:
            response = error
        self.assertEqual(response.code, 400)

    def test_browser_page_is_served(self):
        with urlopen(self.base_url + "/", timeout=3) as response:
            self.assertEqual(response.code, 200)
            self.assertIn("text/html", response.headers["Content-Type"])
            page = response.read().decode("utf-8")
            self.assertIn("让角色进场", page)
            self.assertIn("AI 推进一天", page)
            self.assertIn("chatResident", page)

    def test_tick_requires_resident_and_persists_result(self):
        self.assertEqual(self.request("POST", "/world/tick", {})[0], 409)
        self.request("POST", "/residents", {"id": "mori", "name": "Mori"})
        self.assertEqual(self.request("POST", "/world/tick", {"extra": 1})[0], 400)
        status, result = self.request("POST", "/world/tick", {})
        self.assertEqual(status, 200)
        self.assertEqual(result["residents"][0]["growth"], 32)
        self.assertEqual(result["events"][-1]["type"], "world.tick")
        self._stop_server()
        self._start_server()
        self.assertEqual(self.request("GET", "/residents/mori")[1]["resident"]["growth"], 32)

    def test_mobile_followup_keeps_early_user_facts_without_task_instructions(self):
        from unittest.mock import Mock
        from cyber_habitat.intent import GUIDE
        self.server.mobile.root = self.temp
        self.server.model = Mock(ready=True)
        self.server.model.complete.return_value = "知道啦"
        self.request("POST", "/residents", {"id": "mori", "name": "Mori"})
        for n in range(8):
            self.server.store.record_exchange("mori", f"杯子{n}", "嗯", ())
        self.server.respond_to_resident("mori", "第一个叫啥？", mobile=True)
        messages = self.server.model.complete.call_args.args[0]
        self.assertEqual(messages[1]["content"], "杯子0")
        self.assertNotIn(GUIDE, messages[0]["content"])
        self.assertEqual(messages[-1]["content"], "第一个叫啥？")

    def test_ai_conversation_and_proposal_are_persisted(self):
        class FakeModel:
            ready = True
            model = "fake"
            calls = []

            def complete(self, messages, *, json_mode=False):
                self.calls.append(messages)
                return '{"kind":"learn","reason":"我想继续了解这个世界","intention":"记录一件今天学到的事"}' if json_mode else "你好，我是 Mori。"

        model = FakeModel()
        self.server.model = model
        self.request("POST", "/residents", {"id": "mori", "name": "Mori"})
        status, answer = self.request("POST", "/residents/mori/conversation", {"message": "你好"})
        self.assertEqual(status, 200)
        self.assertEqual(answer["answer"], "你好，我是 Mori。")
        self.assertEqual(self.request("GET", "/residents/mori/conversation")[1]["messages"], [
            {"role": "user", "content": "你好"},
            {"role": "assistant", "content": "你好，我是 Mori。"},
        ])
        self.assertIn("你好", model.calls[0][-1]["content"])
        self.request("POST", "/residents/mori/conversation", {"message": "你还记得我吗"})
        self.assertIn("你好", model.calls[1][-2]["content"])
        self.assertEqual(self.request("POST", "/world/ai-tick", {})[0], 200)
        resident = self.request("GET", "/residents/mori")[1]["resident"]
        self.assertEqual(resident["growth"], 32)
        self.assertEqual(resident["intention"], "记录一件今天学到的事")
        self.assertIn("current_intention", model.calls[2][-1]["content"])
        self._stop_server()
        self._start_server()
        self.assertEqual(len(self.request("GET", "/residents/mori/conversation")[1]["messages"]), 4)
        self.assertEqual(self.request("GET", "/residents/mori")[1]["resident"]["intention"], "记录一件今天学到的事")

    def test_chat_context_uses_only_applied_resident_actions(self):
        class CapturingModel:
            ready = True
            model = "fake"
            prompt = None

            def complete(self, messages, *, json_mode=False):
                self.prompt = messages
                return "我还在想下一句。"

        model = CapturingModel()
        self.server.model = model
        self.request("POST", "/residents", {"id": "mori", "name": "Mori"})
        self.request("POST", "/residents/mori/actions", {"kind": "create"})
        self.request("POST", "/residents/mori/actions", {"kind": "attack"})
        self.request("POST", "/residents/mori/conversation", {"message": "你做过什么？"})
        system = model.prompt[0]["content"]
        self.assertIn('"action": "create"', system)
        self.assertNotIn('"action": "attack"', system)

    def test_user_saved_memory_reaches_chat_and_can_be_deleted(self):
        class CapturingModel:
            ready = True
            model = "fake"
            prompt = None

            def complete(self, messages, *, json_mode=False):
                self.prompt = messages
                return "收到。"

        model = CapturingModel()
        self.server.model = model
        self.request("POST", "/residents", {"id": "mori", "name": "Mori"})
        status, saved = self.request("POST", "/residents/mori/memories", {"content": " 我喜欢安静的海边 "})
        self.assertEqual(status, 201)
        memory_id = saved["memory"]["id"]
        self.assertEqual(self.request("GET", "/residents/mori/memories")[1]["memories"][0]["content"],
                         "我喜欢安静的海边")
        self.request("POST", "/residents", {"id": "other", "name": "Other"})
        self.assertEqual(self.request("GET", "/residents/other/memories")[1]["memories"], [])
        self.assertEqual(self.request("DELETE", f"/residents/other/memories/{memory_id}")[0], 404)
        self.assertEqual(self.request("POST", "/residents/mori/memories", {"content": "我喜欢安静的海边"})[0], 409)
        self.request("POST", "/residents/mori/conversation", {"message": "你好"})
        self.assertIn("我喜欢安静的海边", model.prompt[0]["content"])
        self.assertEqual(self.request("DELETE", f"/residents/mori/memories/{memory_id}")[0], 200)
        self.assertEqual(self.request("DELETE", f"/residents/mori/memories/{memory_id}")[0], 404)
        self.request("POST", "/residents/mori/conversation", {"message": "再见"})
        self.assertNotIn("我喜欢安静的海边", model.prompt[0]["content"])
        events = self.request("GET", "/events")[1]["events"]
        self.assertNotIn("我喜欢安静的海边", json.dumps(events, ensure_ascii=False))
        self._stop_server()
        self._start_server()
        self.assertEqual(self.request("GET", "/residents/mori/memories")[1]["memories"], [])

    def test_memory_validation_and_limit(self):
        self.request("POST", "/residents", {"id": "mori", "name": "Mori"})
        self.assertEqual(self.request("POST", "/residents/mori/memories", {"content": "  "})[0], 400)
        self.assertEqual(self.request("POST", "/residents/mori/memories", {"content": "x" * 241})[0], 400)
        for index in range(20):
            self.assertEqual(self.request("POST", "/residents/mori/memories",
                                          {"content": f"remember {index}"})[0], 201)
        self.assertEqual(self.request("POST", "/residents/mori/memories", {"content": "one more"})[0], 409)

    def test_ai_harmful_proposal_is_blocked(self):
        self.server.model = type("BadModel", (), {
            "ready": True, "model": "fake", "complete": lambda _self, _messages, **_kwargs: '{"kind":"attack","reason":"test","intention":"bad"}',
        })()
        self.request("POST", "/residents", {"id": "mori", "name": "Mori"})
        status, result = self.request("POST", "/world/ai-tick", {})
        self.assertEqual(status, 200)
        self.assertEqual(result["residents"][0]["growth"], 20)
        self.assertEqual([event["type"] for event in result["events"][:2]],
                         ["resident.intention", "action.blocked"])
        self.assertEqual(result["residents"][0]["intention"], "bad")

    def test_ai_unconfigured_fails_without_recording_conversation(self):
        self.server.model = type("NoModel", (), {"ready": False, "model": ""})()
        self.request("POST", "/residents", {"id": "mori", "name": "Mori"})
        self.assertEqual(self.request("POST", "/residents/mori/conversation", {"message": "你好"})[0], 503)
        self.assertEqual(self.request("POST", "/world/ai-tick", {})[0], 503)
        self.assertEqual(self.request("GET", "/residents/mori/conversation")[1]["messages"], [])

    def test_deepseek_key_is_kept_in_memory_and_never_returned(self):
        self.server.model.api_key = ""
        self.assertFalse(self.request("GET", "/ai/status")[1]["configured"])
        status, result = self.request("POST", "/ai/connect", {"api_key": "test-only-secret"})
        self.assertEqual(status, 200)
        self.assertTrue(result["configured"])
        self.assertNotIn("test-only-secret", json.dumps(result))
        self.assertNotIn("test-only-secret", json.dumps(self.request("GET", "/ai/status")[1]))
        disconnected = self.request("POST", "/ai/disconnect", {})[1]
        self.assertFalse(disconnected["configured"])
        self.assertFalse(disconnected["saved_key_removed"])
        self.assertFalse(self.request("GET", "/ai/status")[1]["configured"])

    def test_autonomy_is_opt_in_and_validates_limits(self):
        self.server.model = type("ReadyModel", (), {"ready": True, "model": "fake"})()
        self.request("POST", "/residents", {"id": "mori", "name": "Mori"})
        self.assertFalse(self.request("GET", "/autonomy")[1]["enabled"])
        self.assertEqual(self.request("POST", "/autonomy", {
            "enabled": True, "resident_id": "mori", "interval_seconds": 59, "max_calls_per_day": 2,
        })[0], 400)
        status, result = self.request("POST", "/autonomy", {
            "enabled": True, "resident_id": "mori", "interval_seconds": 60, "max_calls_per_day": 2,
        })
        self.assertEqual(status, 200)
        self.assertTrue(result["enabled"])
        self.assertEqual(result["resident_id"], "mori")
        self.assertEqual(self.request("POST", "/autonomy", {"enabled": False})[1]["enabled"], False)

    def test_onebot_private_event_uses_resident_conversation(self):
        class FakeModel:
            ready = True
            offline_only = False
            model = "fake"

            def complete(self, _messages, **_kwargs):
                return "手机上好。"

        class FakeBridge:
            configured = True
            resident_id = ""
            sent = []

            def accepts(self, _authorization, event):
                return event.get("raw_message")

            def send_private(self, text):
                self.sent.append(text)

        self.server.model = FakeModel()
        self.server.onebot = FakeBridge()
        self.request("POST", "/residents", {"id": "mori", "name": "Mori"})
        status, result = self.request("POST", "/integrations/onebot/events", {
            "post_type": "message", "message_type": "private", "user_id": 1, "raw_message": "你好",
        })
        self.assertEqual(status, 200)
        self.assertEqual(result["event"]["type"], "resident.spoke")
        self.assertEqual(self.server.onebot.sent, ["手机上好。"])

    def test_trusted_compose_host_is_only_allowed_for_onebot_callback(self):
        class FakeBridge:
            configured = True
            resident_id = "mori"
            sent = []

            def accepts(self, _authorization, event):
                return event.get("raw_message")

            def send_private(self, text):
                self.sent.append(text)

        class FakeModel:
            ready = True
            offline_only = False
            model = "fake"

            def complete(self, _messages, **_kwargs):
                return "收到。"

        self.server.onebot = FakeBridge()
        self.server.model = FakeModel()
        self.request("POST", "/residents", {"id": "mori", "name": "Mori"})
        payload = json.dumps({"post_type": "message", "message_type": "private",
                              "user_id": 1, "raw_message": "你好"}).encode("utf-8")
        callback = Request(self.base_url + "/integrations/onebot/events", data=payload, method="POST",
                           headers={"Host": "cyber-habitat:8765", "Content-Type": "application/json"})
        with patch.dict("os.environ", {"HABITAT_TRUSTED_INTERNAL_HOSTS": "cyber-habitat,napcat"}):
            with urlopen(callback, timeout=3) as response:
                self.assertEqual(response.status, 200)
            status_request = Request(self.base_url + "/healthz", headers={"Host": "cyber-habitat:8765"})
            try:
                status = urlopen(status_request, timeout=3).status
            except HTTPError as error:
                status = error.code
        self.assertEqual(status, 400)

    def test_legacy_event_database_migrates_in_place(self):
        self._stop_server()
        legacy_path = self.temp / "legacy.sqlite3"
        connection = sqlite3.connect(legacy_path)
        connection.execute("""CREATE TABLE world_events (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            occurred_at TEXT NOT NULL,
            event_type TEXT NOT NULL,
            subject TEXT NOT NULL,
            payload_json TEXT NOT NULL
        )""")
        connection.commit()
        connection.close()

        store = SQLiteEventStore(legacy_path)
        try:
            version = store._db.execute("PRAGMA user_version").fetchone()[0]
            self.assertEqual(version, SCHEMA_VERSION)
            self.assertEqual(store.list_residents(), [])
        finally:
            store.close()


if __name__ == "__main__":
    unittest.main()
