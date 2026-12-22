"""Release metadata checks on a disposable copy. No key, APK or network needed."""
from pathlib import Path
from tempfile import TemporaryDirectory
import shutil
import subprocess
import sys

root = Path(__file__).resolve().parents[2]
with TemporaryDirectory(dir=root / "cinema/build") as work:
    directory = Path(work)
    for path in ("README.md", "cinema/tools/release.py", "cinema/release.properties", "cinema/CHANGES.md"):
        (directory/path).parent.mkdir(exist_ok=True, parents=True)
        shutil.copyfile(root/path, directory/path)

    def run(*args, ok=True):
        output = subprocess.run([sys.executable, "cinema/tools/release.py", *args], cwd=directory,
                                text=True, capture_output=True)
        assert (output.returncode == 0) == ok, output
        return (output.stdout if ok else output.stderr).strip()

    run()
    props = directory / "cinema/release.properties"
    props.write_text("version=42.6.9\ncode=12\n")
    assert "version code" in run(ok=False)
    props.write_text("version=42.6.9\ncode=420609\n")
    assert "release notes" in run(ok=False)
    (directory/"cinema/CHANGES.md").write_text("# Releases\n\n## 42.6.9\n\n- Preserve saved styles.\n")
    assert "Refresh README" in run(ok=False)
    run("--refresh")
    assert run() == "cinema-v42.6.9"
    assert "Preserve saved styles." in (directory/"README.md").read_text()
    assert "Tag and Cinema version differ" in run("--apk","test.apk","--tag","v42.6.9",ok=False)
    assert "APK name" in run("--apk","test.apk","--tag","cinema-v42.6.9",ok=False)
    print("Release version, notes, README refresh, tag and APK filename checks passed.")
