"""Private mobile chat attachment catalog. Only operator-staged files are selectable."""
import hashlib
import hmac
import mimetypes
import os
import re
import time
from pathlib import Path
from urllib.parse import parse_qs, quote

MAX_FILE = 128 * 1024 * 1024
MAX_CATALOG = 32
ID = re.compile(r"[0-9a-f]{32}")
FILE_ROUTE = re.compile(r"/mobile/files/([0-9a-f]{32})/[^/]+")


class MobileFiles:
    def __init__(self):
        self.secret = os.environ.get("HABITAT_MOBILE_TOKEN", "")
        self.resident_id = os.environ.get("HABITAT_MOBILE_RESIDENT", "")
        self.cloud_names = os.environ.get("HABITAT_MOBILE_SHARE_NAMES") == "1"
        self.root = Path(os.environ.get("HABITAT_MOBILE_OUTBOX", "data/mobile-outbox")).resolve()

    @property
    def enabled(self):
        return self.secret.isascii() and len(self.secret) >= 32 and bool(self.resident_id)

    def authorized(self, value):
        return self.enabled and hmac.compare_digest(
            (value or "").encode("utf-8"), ("Bearer " + self.secret).encode("ascii"))

    def private(self):
        from copy import copy
        files = copy(self)
        files.root = self.root / ".node" / "files"
        files.secret = hmac.new(self.secret.encode(), b"owner files", hashlib.sha256).hexdigest() if self.enabled else ""
        return files

    def catalog(self):
        if not self.enabled or not self.root.is_dir():
            return {}
        entries = {}
        for path in sorted(self.root.iterdir()):
            if len(entries) == MAX_CATALOG and self.root.name != "files":
                break
            if path.name.startswith(".") or len(path.name) > 75 or path.is_symlink() or not path.is_file():
                continue
            try:
                stat = path.stat()
            except OSError:
                continue
            if not 0 < stat.st_size <= MAX_FILE:
                continue
            ident = hashlib.sha256(f"{path.name}:{stat.st_size}:{stat.st_mtime_ns}".encode()).hexdigest()[:32]
            entries[ident] = (path, stat.st_size)
        return entries

    def _signature(self, ident, expiry):
        return hmac.new(self.secret.encode("ascii"), f"file:{ident}:{expiry}".encode("ascii"), hashlib.sha256).hexdigest()

    def cards(self, identifiers):
        entries = self.catalog()
        expiry = int(time.time()) + 1800
        cards = []
        for ident in identifiers:
            if ident not in entries:
                continue
            path, size = entries[ident]
            name = path.name
            mime = "application/vnd.android.package-archive" if path.suffix.lower() == ".apk" else (
                mimetypes.guess_type(name)[0] or "application/octet-stream")
            cards.append({"id": ident, "name": name, "bytes": size, "mime": mime,
                          "path": f"/mobile/files/{ident}/{quote(name, safe='')}?exp={expiry}&sig={self._signature(ident, expiry)}"})
        return cards

    def open_link(self, parsed):
        match = FILE_ROUTE.fullmatch(parsed.path)
        if not self.enabled or match is None:
            return None
        ident = match[1]
        params = parse_qs(parsed.query)
        expiry = params.get("exp", [""])[0]
        sig = params.get("sig", [""])[0]
        if not re.fullmatch(r"[0-9]{1,12}", expiry) or not re.fullmatch(r"[0-9a-f]{64}", sig):
            return None
        number = int(expiry)
        if number < time.time() or not hmac.compare_digest(sig, self._signature(ident, number)):
            return None
        return self.catalog().get(ident)


def byte_range(header, size):
    """One HTTP byte range for Android seeking; reject malformed/multiple ranges."""
    if header is None:
        return 0, size - 1
    match = re.fullmatch(r"bytes=([0-9]{0,12})-([0-9]{0,12})", header)
    if not match or not any(match.groups()):
        raise ValueError
    first, last = match.groups()
    if not first:
        if int(last) == 0:
            raise ValueError
        return max(0, size - int(last)), size - 1
    start = int(first)
    end = min(int(last), size - 1) if last else size - 1
    if start > end:
        raise ValueError
    return start, end
