import unittest
from unittest.mock import Mock
from pathlib import Path
from tempfile import TemporaryDirectory
from cyber_habitat.ai import OpenAICompatibleModel
from cyber_habitat.development import develop, control, history


class Roles(unittest.TestCase):
    def test_isolation(self):
        model = OpenAICompatibleModel("https://api.deepseek.com", "ds", "test")
        model.free_socket = Mock()
        worker = model.for_work()
        self.assertFalse(worker.free_enabled)
        self.assertTrue(model.free_enabled)
        model.offline_only = True
        self.assertFalse(model.for_work().ready)

    def test_style(self):
        with TemporaryDirectory() as d:
            root = Path(d)
            model = Mock()
            model.complete.return_value = "少用套话"
            _, draft = develop(model, root, "创建技能", "生活风格 简短")
            self.assertFalse(history(root))
            control(root, "启用技能 " + draft.split("启用技能 ")[-1][:10])
            self.assertEqual(history(root)["生活风格"], ["少用套话"])
            control(root, "回退技能 生活风格")
            self.assertFalse(history(root))
