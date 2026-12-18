"""Fetch pinned Android speech assets into the ignored work directory."""
from hashlib import sha256
from pathlib import Path
from urllib.request import urlopen
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1] / "work" / "asr"
MAVEN = "https://repo.maven.apache.org/maven2/"
FILES = [
    ("jna-5.13.0.aar", MAVEN + "net/java/dev/jna/jna/5.13.0/jna-5.13.0.aar",
     "3A03DAF5A7212201C3A9B44F734DFC9BABB3ADDCB5CBFA639F9F535E887925C0"),
    ("vosk-android-0.3.47.aar", MAVEN + "com/alphacephei/vosk-android/0.3.47/vosk-android-0.3.47.aar",
     "E3B82BB877753569F5E5F007807E4BC6165C34BA04E772D1DF93552AF0D27FFA"),
    ("cn.zip", "https://alphacephei.com/vosk/models/vosk-model-small-cn-0.22.zip",
     "3AF8B0E7E0F835AE9D414CE5DF580237A3CFB08D586C9FBBB0F7FF29AD5B14BA"),
]


def prepare():
    ROOT.mkdir(parents=True, exist_ok=True)
    for name, url, digest in FILES:
        path = ROOT / name
        if not path.exists():
            with urlopen(url, timeout=180) as response:
                data = response.read(50000000)
            if sha256(data).hexdigest().upper() != digest:
                raise ValueError(name)
            path.write_bytes(data)
        if sha256(path.read_bytes()).hexdigest().upper() != digest:
            raise ValueError(name)
    with ZipFile(ROOT / "cn.zip") as archive:
        archive.extractall(ROOT)


if __name__ == "__main__":
    prepare()
