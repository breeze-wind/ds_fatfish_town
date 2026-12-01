"""Import the seven default-theme videos from a local fish-house ZIP."""
import argparse
import json
import shutil
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parent.parent
DEST = ROOT / "work" / "fish-house-preview"
CLIPS = ("rest", "phone_pickup", "phone_loop", "phone_putdown",
         "computer_go", "computer_loop", "computer_rest")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    args = parser.parse_args()
    DEST.mkdir(parents=True, exist_ok=True)
    with ZipFile(args.archive) as archive:
        if archive.getinfo("theme.json").file_size > 1024 * 1024:
            raise ValueError("Theme manifest is too large")
        videos = json.loads(archive.read("theme.json").decode("utf-8-sig"))["config"]["videos"]
        for clip in CLIPS:
            item = archive.getinfo(videos[clip])
            if not item.filename.endswith(".mp4") or not 0 < item.file_size <= 32 * 1024 * 1024:
                raise ValueError(f"Invalid video: {clip}")
            content = archive.read(item)
            if content[4:8] != b"ftyp":
                raise ValueError(f"Not an MP4: {clip}")
            (DEST / f"{clip}.mp4").write_bytes(content)
    shutil.copyfile(ROOT / "previews" / "fish-house.html", DEST / "index.html")
    print(f"{len(CLIPS)} clips imported: {DEST / 'index.html'}")


if __name__ == "__main__":
    main()
