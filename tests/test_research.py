import unittest
from unittest.mock import Mock, patch
from tempfile import TemporaryDirectory
from pathlib import Path
from zipfile import ZipFile
from xml.etree import ElementTree
from cyber_habitat.mobile import MobileFiles
from cyber_habitat.research import Research


class ResearchTest(unittest.TestCase):
    @patch("cyber_habitat.research.papers", return_value=["A & B\nhttps://doi.org/10.1234/demo"])
    def test_return(self, search):
        with TemporaryDirectory() as root:
            server = Mock()
            server.mobile = MobileFiles()
            server.mobile.root = Path(root)
            server.mobile.secret = "x" * 32
            server.mobile.resident_id = "demo"
            server.model.offline_only = False
            server.model.for_work.return_value.complete.return_value = "<test>"
            job = Research()
            self.assertFalse(job.submit(server, "你好"))
            job.submit(server, "论文简报：SLAM")
            job.pool.shutdown()
            job.poll(server)
            job.poll(server)
            server.store.record_exchange.assert_called_once()
            ids = server.store.record_exchange.call_args.args[-1]
            self.assertTrue(server.mobile.cards(ids))
            with ZipFile(server.mobile.catalog()[ids[0]][0]) as z:
                doc = ElementTree.fromstring(z.read("word/document.xml"))
                self.assertIn("A & B", "".join(doc.itertext()))

    def test_offline(self):
        server = Mock()
        server.model.offline_only = True
        with self.assertRaises(ValueError):
            Research().submit(server, "查论文 SLAM")
