"""Preflight the original MeeTube release without changing the installed app or checkout.

Only --stage creates a ref, always local and never overwriting an existing one.
No merged code, hooks, Gradle tasks or submodules run during inspection.
"""
import argparse
import json
import re
import subprocess
import sys
import urllib.request

UPSTREAM = "yashoncode/meetube"
HUB = "https://github.com/" + UPSTREAM + ".git"
VERSION = re.compile(r"v([1-9][0-9]{0,3}[.][0-9]{1,4}[.][0-9]{1,4})")
PROTECTED = ("cinema/", ".github/workflows/", ".github/actions/", "meetube-windows/",
             "buildSrc/", "gradle/", "build-logic/")
SENSITIVE = (".gradle", ".gradle.kts", ".properties", ".jar", ".aar", ".so", ".dex",
             ".apk", ".sh", ".py", "AndroidManifest.xml", "backup_rules.xml",
             "data_extraction_rules.xml", ".gitmodules", ".gitattributes")
HOST = "mobile/src/stmobile/java/com/newtube/mobile/"
EXTENSIONS = ("ott/", "ui/hable/", "ui/vision/", "ui/designsystem/", "ui/meetune/Joi",
              "ui/meetune/Aether", "ui/meetune/MeeTune", "ui/common/Prism", "ui/update/",
              "ui/search/GlowEditText", "ui/search/SiriGlow", "ui/playback/MobilePlaybackActivity",
              "ui/playback/LockPanel", "ui/playback/Joi", "ui/playback/MeeTune", "ui/playback/MiniPlayerBridge",
              "player/HomePreviewPlayer", "player/ShortsPeekPlayer", "ui/common/GlassView",
              "ui/common/HighRefresh", "ui/common/HomeEffect", "ui/common/GlowProgressBar")


def run(*args, codes=(0,)):
    cmd = ["git", "-c", "gc.auto=0", "-c", "maintenance.auto=false", "-c", "core.hooksPath=/dev/null", *args]
    result = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, check=False)
    if result.returncode not in codes:
        raise RuntimeError("git " + args[0] + " failed. Check connectivity, permissions and existing refs.")
    return result.stdout.decode("utf-8").rstrip("\n")


def latest():
    url = "https://api.github.com/repos/" + UPSTREAM + "/releases/latest"
    with urllib.request.urlopen(url, timeout=25) as fp:
        release = json.loads(fp.read(1048576))
    tag = release["tag_name"]
    if release["draft"] or release["prerelease"] or not VERSION.fullmatch(tag):
        raise ValueError("Unexpected original release")
    return tag


def fetch(tag):
    if not VERSION.fullmatch(tag):
        raise ValueError("Expected a numeric release tag")
    ref = "refs/tags/" + tag
    def remote():
        refs = [row.split() for row in run("ls-remote", HUB, ref, ref+"^{}").splitlines()]
        hashes = {name: sha for sha, name in refs}
        return hashes.get(ref+"^{}", hashes[ref])
    before = remote()
    run("fetch", "--no-write-fetch-head", "--no-tags", "--no-recurse-submodules", HUB, ref)
    if before != remote() or run("rev-parse", before+"^{commit}") != before:
        raise RuntimeError("Upstream moved during fetch")
    return before


LOCK = "cinema/lighting/upstream.json"


def verify_pin(base, tip, tag):
    """Reject a backwards or rewritten release line even if it merges cleanly."""
    pin = json.loads(run("show", base + ":" + LOCK))
    previous = pin["commit"]
    if pin["repository"] != UPSTREAM or not re.fullmatch("[0-9a-f]{40}", previous):
        raise ValueError("Invalid MeeTube pin")
    if not VERSION.fullmatch(tag) or not VERSION.fullmatch(pin["tag"]):
        raise ValueError("Invalid release version")
    if (tag == pin["tag"]) != (previous == tip):
        raise ValueError("Published version changed its commit or was relabelled")
    if tuple(map(int, tag[1:].split("."))) < tuple(map(int, pin["tag"][1:].split("."))):
        raise ValueError("Refusing an older upstream version")
    for commit in (base, tip):
        if run("merge-base", previous, commit) != previous:
            raise ValueError("Release history diverged from the reviewed commit")
    for path, ref in pin["submodules"].items():
        if run("rev-parse", base + ":" + path) != ref:
            raise ValueError("Bundled module differs from pin: " + path)
    source = run("show", base + ":cinema/src/main/java/com/newtube/mobile/ott/LightingRelease.java")
    if 'UPSTREAM = "' + pin["tag"][1:] + '"' not in source:
        raise ValueError("Updater screen and upstream pin disagree")


def changes(a, b):
    paths = run("diff", "--no-renames", "--name-only", "-z", a, b)
    return set(filter(None, paths.split("\0")))


def inspect(base, tip, tag):
    if not VERSION.fullmatch(tag):
        raise ValueError("Invalid tag")
    ancestor = run("merge-base", base, tip)
    report = dict(base=base, upstream=tip, tag=tag, ancestor=ancestor)
    if ancestor == tip:
        return dict(report, state="current")
    incoming = changes(ancestor, tip)
    overlap = incoming & changes(ancestor, base)
    owned = {p for p in incoming if p.startswith(PROTECTED)
             or (p.startswith(HOST) and p[len(HOST):].startswith(EXTENSIONS))}
    sensitive = {p for p in incoming if p.endswith(SENSITIVE)
                 or p.startswith(("tools/", ".github/", "scripts/"))
                 or p in ("gradlew", "gradlew.bat") or any(ord(c) < 32 for c in p)}
    raw = run("diff", "--raw", "--no-renames", "-z", ancestor, tip).split("\0")
    for mode, path in zip(raw[::2], raw[1::2]):
        if set(mode.split()[:2]) & {":160000", "160000", ":120000", "120000", ":100755", "100755"}:
            sensitive.add(path)
    result = run("merge-tree", "--write-tree", "--name-only", "-z", base, tip, codes=(0,1))
    tree, *records = result.split("\0")
    conflicts = records[:records.index("")] if "" in records else records
    state = "review" if conflicts or owned or sensitive or overlap else "ready"
    return dict(report, state=state, tree=tree, files=len(incoming), conflicts=sorted(conflicts),
                protected=sorted(owned), integration=sorted(overlap), sensitive=sorted(sensitive))


def stage(report):
    if report["state"] != "ready":
        raise ValueError("Only an unambiguous merge can be staged automatically")
    base, tip, tree = (report[k] for k in ("base","upstream","tree"))
    name = "refs/heads/review/lighting-" + report["tag"] + "-" + base[:10]
    if run("status", "--porcelain", "--untracked-files=normal", "--ignore-submodules=none"):
        raise RuntimeError("Commit or preserve local changes before staging")
    if run("rev-parse", "HEAD") != base:
        raise RuntimeError("Lighting changed during review")
    commit = run("commit-tree", tree, "-p", base, "-p", tip, "-m", "Review MeeTube " + report["tag"])
    run("update-ref", name, commit, "0"*len(base))
    return name


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--tag", help="Inspect an exact release instead of the latest stable one")
    parser.add_argument("--stage", action="store_true", help="Create a clean local review branch")
    args = parser.parse_args()
    if run("rev-parse", "--is-shallow-repository") != "false":
        raise RuntimeError("Use a full clone to retain both histories")
    base = run("rev-parse", "HEAD")
    run("cat-file","-e",base+":cinema/src/main/java/com/newtube/mobile/ott/LightingRelease.java")
    tag = args.tag or latest()
    tip = fetch(tag)
    verify_pin(base, tip, tag)
    report = inspect(base, tip, tag)
    if args.stage and report["state"] == "ready":
        report["local_review"] = stage(report)
    print(json.dumps(report, indent=2))
    return 2 if report["state"]=="review" else 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (KeyError, OSError, RuntimeError, ValueError) as error:
        sys.exit("Preflight stopped: " + str(error))
