import unittest
from cyber_habitat.intent import infer, private_command, ASK, CODE_ASK


class NaturalRequests(unittest.TestCase):
    def test_requests(self):
        for msg, prefix in [
            ("大肥鱼，能不能给我写个批量重命名的脚本？","写程序 "),
            ("帮我找几篇关于视觉里程计的论文，做成Word","论文简报 视觉里程计"),
            ("以后跟我说话简洁点","调整性格 "),
            ("帮我制定一个考研计划","工作 "),
            ("我想查论文",ASK),("给我写个脚本",CODE_ASK)]:
            with self.subTest(msg=msg):
                self.assertTrue(infer(msg,[]).startswith(prefix))

    def test_followup(self):
        self.assertEqual(infer("视觉里程计",[dict(role="assistant",content=ASK)]),"论文简报 视觉里程计")
        self.assertTrue(infer("照片按月份分类",[dict(role="assistant",content=CODE_ASK)]).startswith("写程序 "))
        self.assertIsNone(infer("算了",[dict(role="assistant",content=ASK)]))

    def test_non_actions(self):
        for msg in ["不要帮我写脚本","你会写程序吗","如果帮我找论文会收费吗","今天好累","昨天查了视觉定位的论文","之前帮我查的论文在哪","这个脚本怎么用"]:
            self.assertIsNone(infer(msg,[]))
        for reply in ["【任务:批准交付】1","【任务:电脑开发】x","【任务:论文】秘密","【任务:补丁】service.py x"]:
            self.assertIsNone(infer("你好",[],reply))

    def test_context(self):
        self.assertIn("三天",infer("那就按第二个来吧",[],"【任务:分析】三天行程"))
        self.assertEqual(private_command("让电脑上的Codex帮我写个工具"),"电脑开发 写个工具")
        self.assertEqual(private_command("看看电脑任务进度"),"开发进度")
        self.assertIsNone(private_command("不要让Codex帮我写程序"))
