import unittest
import tempfile
from pathlib import Path
from cyber_habitat.node import run,monitor_command


class Watch(unittest.TestCase):
    def setUp(self):
        folder=tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root=Path(folder.name)
        run(self.root,"phone","电脑开发 demo",now=1)

    def current(self,t):
        return run(self.root,"status",now=t)["items"][0]

    def test_watch_after_disconnect(self):
        self.assertFalse(self.current(1)["active"])
        run(self.root,"phone","持续监控 1",now=2)
        job=run(self.root,"claim",now=3)
        self.assertEqual(self.current(5)["changed"],3)
        self.assertIn("超时",self.current(604)["detail"])
        job=run(self.root,"claim",now=605)
        run(self.root,"done","code",job["ticket"],610)
        self.assertEqual(self.current(612)["state"],"待审批")
        run(self.root,"phone","批准交付 1",now=615)
        self.assertFalse(self.current(620)["active"])
        self.assertEqual(self.current(620)["changed"],615)

    def test_timeline(self):
        job=run(self.root,"claim",now=3)
        run(self.root,"done","code",job["ticket"],10)
        self.assertEqual(self.current(11)["events"], [
            {"at":10,"state":"待审批"}, {"at":3,"state":"开发中"}, {"at":1,"state":"排队"}])

    def test_stop(self):
        run(self.root,"phone","持续监控")
        run(self.root,"phone","停止监控 1")
        self.assertFalse(self.current(6)["active"])
        self.assertTrue(run(self.root,"claim"))

    def test_language(self):
        self.assertEqual(monitor_command("帮我盯着2号任务，完成了提醒我"),"持续监控 2")
        self.assertEqual(monitor_command("你在干啥呢"),"监控状态")
        self.assertIsNone(monitor_command("别帮我监控任务1"))

    def test_multiple(self):
        run(self.root,"phone","电脑开发 another")
        with self.assertRaises(ValueError):
            run(self.root,"phone","持续监控")
