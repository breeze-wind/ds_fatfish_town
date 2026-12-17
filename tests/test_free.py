import unittest
from unittest.mock import patch, Mock
from cyber_habitat.ai import OpenAICompatibleModel, ModelUnavailable, free_reply


class Routing(unittest.TestCase):
    def setUp(self):
        self.model = OpenAICompatibleModel("https://api.deepseek.com", "ds", "test")
        self.model.free_socket = Mock()

    @patch("cyber_habitat.ai.free_reply", return_value="free")
    def test_free(self, call):
        self.assertEqual(self.model.complete([]), "free")
        call.assert_called_once()

    @patch("cyber_habitat.ai.build_opener")
    @patch("cyber_habitat.ai.free_reply", return_value=None)
    def test_fallback(self, call, opener):
        opener.return_value.open.return_value.__enter__.return_value.read.return_value = (
            b'{"choices":[{"message":{"content":"backup"}}]}')
        self.assertEqual(self.model.complete([]), "backup")
        call.assert_called_once()

    @patch("cyber_habitat.ai.free_reply")
    def test_offline(self, call):
        self.model.offline_only = True
        with self.assertRaises(ModelUnavailable):
            self.model.complete([])
        call.assert_not_called()

    @patch("time.monotonic", side_effect=[0, 7])
    @patch("socket.AF_UNIX", 1, create=True)
    @patch("socket.socket")
    def test_deadline(self, sock, clock):
        self.assertIsNone(free_reply("test", [], False))
        sock.return_value.__enter__.return_value.recv.assert_not_called()
