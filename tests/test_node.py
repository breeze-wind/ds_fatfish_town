import hashlib
from pathlib import Path
import tempfile
import unittest
from cyber_habitat.node import board, owner, run
from cyber_habitat.mobile import MobileFiles
from urllib.parse import urlsplit


class NodeTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        board(self.root,"电脑开发 test")

    def test_lease(self):
        a = run(self.root,"claim",now=1)
        self.assertFalse(run(self.root,"claim",now=20))
        b = run(self.root,"claim",now=602)
        self.assertFalse(run(self.root,"done","old",a["ticket"],603))
        board(self.root,"追加要求 1 new")
        self.assertFalse(run(self.root,"done","old",b["ticket"],604))
        self.assertIn("new",run(self.root,"claim")["task"])
        board(self.root,"取消开发 1")
        self.assertFalse(run(self.root,"claim"))

    def test_private(self):
        m = MobileFiles()
        m.root,m.secret,m.resident_id = self.root,"z"*48,"test"
        (self.root/".node"/"owner.sha256").write_text(hashlib.sha256(b"x"*48).hexdigest())
        self.assertFalse(owner(self.root,"Bearer "+m.secret))
        self.assertTrue(owner(self.root,"Bearer "+"x"*48))
        a = run(self.root,"claim")
        run(self.root,"done","print(42)",a["ticket"])
        self.assertFalse(m.catalog())
        self.assertNotIn("artifact",board(self.root,"开发进度")[0])
        self.assertEqual(board(self.root,"批准交付 1")[0]["artifact"],"task-1.py")
        files = m.private()
        url = urlsplit(files.cards(files.catalog())[0]["path"])
        self.assertFalse(m.open_link(url))
        self.assertTrue(files.open_link(url))

    def test_retry(self):
        a = run(self.root,"claim")
        run(self.root,"fail","failed",a["ticket"])
        with self.assertRaises(ValueError):
            board(self.root,"批准交付 1")
        board(self.root,"重试开发 1")
        self.assertTrue(run(self.root,"claim"))
