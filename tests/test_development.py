import unittest
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import Mock
from cyber_habitat.development import develop, control, history, route


class DevelopmentTest(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.model = Mock()

    def test_skill(self):
        for version in ["first", "second"]:
            self.model.complete.return_value = version
            _, reply = develop(self.model, self.root, "创建技能", "周报 整理")
            control(self.root, "启用技能 " + reply.split("启用技能 ")[1][:10])
        control(self.root, "回退技能 周报")
        self.assertEqual(history(self.root)["周报"], ["first"])
        control(self.root, "回退技能 周报")
        self.assertEqual(history(self.root), {})

    def test_patch(self):
        self.model.complete.return_value = '{"old":"rows","new":"items_count"}'
        path, _ = develop(self.model, self.root, "开发自己", "research.py change")
        self.assertIn("items_count", path.read_text(encoding="utf8"))
        self.model.complete.return_value = '{"old":" ","new":"X"}'
        with self.assertRaises(ValueError):
            develop(self.model, self.root, "开发自己", "research.py change")

    def test_never_execute(self):
        self.model.complete.return_value = "raise RuntimeError()"
        develop(self.model, self.root, "写程序", "demo")
        self.model.complete.return_value = "def :"
        with self.assertRaises(SyntaxError):
            develop(self.model, self.root, "写程序", "demo")

    def test_scope(self):
        server = Mock()
        server.research.pending = None
        with self.assertRaises(ValueError):
            route(server, "开发自己 ../secret.py test")
        self.assertFalse(route(server, "你好"))
