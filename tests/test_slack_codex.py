import tempfile
import time
import unittest
from pathlib import Path
from threading import Event
from scripts.slack_codex import Bridge, command


def message(**fields):
    event = dict(type="message", channel_type="im", channel="D1", user="U1",
                 text="开发 一项测试", ts=f"{time.time():.6f}")
    event.update(fields)
    return dict(type="event_callback", team_id="T1", event=event)


class SlackTests(unittest.TestCase):
    def test_filter(self):
        for fields in [dict(user="U2"),dict(channel_type="channel"),dict(bot_id="B1"),
                       dict(subtype="message_changed"),dict(thread_ts="../x"),dict(files=[1])]:
            self.assertIsNone(command(message(**fields),"T1","U1"))
        self.assertIsNone(command(message(),"T2","U1"))

    def test_only_fixed_check_from_owner_connector(self):
        args = dict(app_id="A097V82EGG2",text="语音自检 *发送工具* <@U123>")
        self.assertIn("VoiceChat.java",command(message(**args),"T1","U1")[3])
        for override in (dict(text="开发 改代码"),dict(app_id="A1"),dict(user="U2"),
                         dict(thread_ts="1234.567"),dict(edited=True)):
            self.assertIsNone(command(message(**(args|override)),"T1","U1"))

    def setUp(self):
        d = tempfile.TemporaryDirectory()
        self.addCleanup(d.cleanup)
        self.done = Event()
        self.posts, self.calls = [], []
        def post(c,t,text):
            self.posts.append(text)
            if "待本机检查" in text:
                self.done.set()
        def run(folder,task):
            self.calls.append((folder,task))
            return "password=example"
        self.bridge = Bridge(Path(d.name),"T1","U1",post,run)
        self.addCleanup(self.bridge.db.close)

    def test_once_and_followup(self):
        payload = message()
        self.bridge.receive(payload)
        self.assertTrue(self.done.wait(3))
        self.bridge.receive(payload)
        self.assertEqual(len(self.calls),1)
        self.assertNotIn("password",self.posts[-1])
        self.done.clear()
        self.bridge.receive(message(thread_ts=payload["event"]["ts"]))
        self.assertTrue(self.done.wait(3))
        self.assertEqual(self.calls[0][0],self.calls[1][0])
        self.bridge.receive(message(text="进度"))
        self.assertIn("待本机检查",self.posts[-1])

    def test_expired_and_busy(self):
        self.bridge.receive(message(ts="1234.567"))
        self.assertIn("十分钟",self.posts[-1])
        self.bridge.active = "busy"
        self.bridge.receive(message())
        self.assertIn("未排队",self.posts[-1])
        self.assertFalse(self.calls)


@unittest.skipUnless(__import__("os").name=="nt","Windows DPAPI")
class SavedLoginTests(unittest.TestCase):
    def test_replace_and_tamper(self):
        from scripts.slack_codex import save_login, load_login
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder)/"login.dpapi"
            for value in ("dummy-secret-one","dummy-secret-two"):
                login = ["member",value,"dummy-bot"]
                save_login(path,login)
                self.assertNotIn(value.encode(),path.read_bytes())
                self.assertEqual(load_login(path),login)
            path.write_bytes(path.read_bytes()[:25])
            with self.assertRaises(OSError):
                load_login(path)
