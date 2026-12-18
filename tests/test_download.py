import socket
import tempfile
import threading
import unittest
from pathlib import Path
from http.client import HTTPConnection
from cyber_habitat.service import HabitatHTTPServer


class SlowDownload(unittest.TestCase):
    def test_unread_body_does_not_block_chat(self):
        with tempfile.TemporaryDirectory() as d, HabitatHTTPServer(("127.0.0.1",0),d+"/test.db",1,0) as s:
            m = s.mobile
            m.secret,m.resident_id,m.root = "x"*40,"demo",Path(d)/"files"
            m.root.mkdir()
            with (m.root/"sample.apk").open("wb") as f:
                f.truncate(16000000)
            url=m.cards(m.catalog())[0]["path"]
            def client():
                try:
                    with socket.create_connection(s.server_address,timeout=3) as slow:
                        slow.setsockopt(socket.SOL_SOCKET,socket.SO_RCVBUF,4096)
                        slow.sendall(f"GET {url} HTTP/1.0\r\n\r\n".encode())
                        self.headers=slow.recv(128)
                        conn=HTTPConnection(*s.server_address, timeout=3)
                        conn.request("GET","/mobile/chat")
                        self.status=conn.getresponse().status
                        conn.close()
                        conn=HTTPConnection(*s.server_address,timeout=3)
                        conn.request("GET",url,headers={"Range":"bytes=1-10"})
                        self.response=conn.getresponse().read()
                        conn.close()
                finally:
                    s.shutdown()
            t=threading.Thread(target=client)
            t.start()
            s.serve_forever(poll_interval=0.05)
            t.join()
            self.assertIn(b"200",self.headers)
            self.assertEqual(self.status,401)
            self.assertEqual(len(self.response),10)
