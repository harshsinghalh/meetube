#!/usr/bin/env python3
"""
Captures all 9 required multi-breakpoint / multi-screen PNG screenshots AND a
working 30+ second walkthrough demo video (MP4 H.264 if ffmpeg present, or WebM)
from the real running MeeTube app + Rust meetube-server backend.
"""
import argparse
import json
import os
import shutil
import subprocess
import sys
import tempfile
import time
import urllib.request
from pathlib import Path

from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parents[2]
ARTIFACTS = ROOT / "verification-artifacts"
SHOTS = ARTIFACTS / "screenshots"
SHOTS.mkdir(parents=True, exist_ok=True)


def http_json(url: str, timeout: int = 15):
    with urllib.request.urlopen(url, timeout=timeout) as r:
        return json.loads(r.read().decode())


def find_server_bin() -> Path:
    exe = ".exe" if os.name == "nt" else ""
    for c in [
        ROOT / "meetube-windows" / "target" / "release" / f"meetube-server{exe}",
        ROOT / "meetube-windows" / "target" / "debug" / f"meetube-server{exe}",
    ]:
        if c.exists():
            return c
    raise FileNotFoundError("meetube-server binary not found")


def wait_health(api_base: str, timeout: float = 20.0):
    end = time.time() + timeout
    while time.time() < end:
        try:
            if http_json(f"{api_base}/api/health", timeout=3).get("status") == "ok":
                return
        except Exception:
            time.sleep(0.25)
    raise RuntimeError("meetube-server did not start")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--api-port", type=int, default=17892)
    parser.add_argument("--ui-port", type=int, default=14212)
    args = parser.parse_args()

    api_base = f"http://127.0.0.1:{args.api_port}"
    ui_url = f"http://127.0.0.1:{args.ui_port}/?api={api_base}"
    dist_dir = ROOT / "meetube-windows" / "dist"
    tmpdir = tempfile.TemporaryDirectory(prefix="meetube_proof_")
    db_path = Path(tmpdir.name) / "proof.db"
    env = os.environ.copy()
    env["MEETUBE_PORT"] = str(args.api_port)
    env["MEETUBE_DB_PATH"] = str(db_path)

    server = subprocess.Popen([str(find_server_bin())], env=env, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    static_srv = subprocess.Popen(
        [sys.executable, "-m", "http.server", str(args.ui_port), "--bind", "127.0.0.1"],
        cwd=str(dist_dir),
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )

    video_dir = Path(tmpdir.name) / "rec"
    video_dir.mkdir(exist_ok=True)

    try:
        wait_health(api_base)
        with sync_playwright() as p:
            browser = p.chromium.launch(
                headless=True,
                args=["--no-sandbox", "--disable-dev-shm-usage", "--autoplay-policy=no-user-gesture-required"],
            )
            context = browser.new_context(
                viewport={"width": 1920, "height": 1080},
                record_video_dir=str(video_dir),
                record_video_size={"width": 1280, "height": 720},
            )
            page = context.new_page()

            # 01 Home Desktop 1920x1080
            page.goto(ui_url, wait_until="networkidle", timeout=30000)
            page.wait_for_timeout(3200)
            page.screenshot(path=str(SHOTS / "01-home-desktop-1920x1080.png"))
            print("Saved 01-home-desktop-1920x1080.png")

            # Search & click into live Watch page (02)
            search_box = page.get_by_label("Search", exact=True)
            search_box.fill("4K HDR nature documentary")
            search_box.press("Enter")
            page.wait_for_timeout(3500)
            if page.locator(".video-card").count() > 0:
                page.locator(".video-card").first.click()
            page.wait_for_timeout(8500)
            page.screenshot(path=str(SHOTS / "02-player-live-video-1920x1080.png"))
            print("Saved 02-player-live-video-1920x1080.png")

            # Seek + toggle theater briefly for demo motion
            page.keyboard.press("t")
            page.wait_for_timeout(1800)
            page.keyboard.press("t")
            page.wait_for_timeout(1200)

            # 03 Shorts Ambient Glow
            page.get_by_title("Shorts").click()
            page.wait_for_timeout(3800)
            page.screenshot(path=str(SHOTS / "03-shorts-ambient-glow.png"))
            print("Saved 03-shorts-ambient-glow.png")

            # 04 MeeTune Synced Lyrics + Equalizer
            page.get_by_title("MeeTune Music").click()
            page.wait_for_timeout(4500)
            page.screenshot(path=str(SHOTS / "04-meetune-synced-lyrics.png"))
            print("Saved 04-meetune-synced-lyrics.png")

            # 05 Downloads 4K Queue
            page.get_by_title("Downloads").first.click()
            page.wait_for_timeout(1200)
            page.locator("input[placeholder*='Paste YouTube URL']").fill("aqz-KE-bpKQ")
            page.get_by_role("button", name="Queue Download").click()
            page.wait_for_timeout(2200)
            page.screenshot(path=str(SHOTS / "05-downloads-4k-queue.png"))
            print("Saved 05-downloads-4k-queue.png")

            # 09 Settings & Liquid Glass Themes
            page.get_by_title("Settings").click()
            page.wait_for_timeout(1500)
            page.screenshot(path=str(SHOTS / "09-settings-themes.png"))
            print("Saved 09-settings-themes.png")

            # Back to Home for responsive breakpoints
            page.get_by_title("Home", exact=True).click()
            page.wait_for_timeout(2000)

            # 07 Split 960px
            page.set_viewport_size({"width": 960, "height": 1080})
            page.wait_for_timeout(1200)
            page.screenshot(path=str(SHOTS / "07-responsive-split-960px.png"))
            print("Saved 07-responsive-split-960px.png")

            # 06 Compact 480px
            page.set_viewport_size({"width": 480, "height": 840})
            page.wait_for_timeout(1200)
            page.screenshot(path=str(SHOTS / "06-responsive-compact-480px.png"))
            print("Saved 06-responsive-compact-480px.png")

            # 08 PiP Floating Window (#pip view rendered in a fresh compact PiP window)
            pip_page = context.new_page()
            pip_page.set_viewport_size({"width": 460, "height": 260})
            pip_page.goto(f"http://127.0.0.1:{args.ui_port}/?api={api_base}#pip?v=aqz-KE-bpKQ&t=12", wait_until="domcontentloaded")
            pip_page.wait_for_timeout(2000)
            pip_page.screenshot(path=str(SHOTS / "08-pip-floating-window.png"))
            pip_page.close()
            print("Saved 08-pip-floating-window.png")

            # Close context to flush Playwright video recording
            vid_path = page.video.path() if page.video else None
            context.close()
            browser.close()

        # Transcode to H.264 MP4 (<25 MB) if ffmpeg exists; otherwise preserve raw webm
        mp4_out = ARTIFACTS / "meetube-windows-demo.mp4"
        if vid_path and Path(vid_path).exists():
            if shutil.which("ffmpeg"):
                subprocess.check_call([
                    "ffmpeg", "-y", "-i", str(vid_path),
                    "-vf", "scale=1920:1080:force_original_aspect_ratio=decrease,pad=1920:1080:(ow-iw)/2:(oh-ih)/2",
                    "-r", "30", "-c:v", "libx264", "-preset", "medium", "-crf", "26",
                    "-pix_fmt", "yuv420p", "-movflags", "+faststart",
                    str(mp4_out),
                ])
                print(f"Encoded {mp4_out} ({mp4_out.stat().st_size / (1024*1024):.2f} MB)")
            else:
                webm_out = ARTIFACTS / "meetube-windows-demo.webm"
                shutil.copy2(vid_path, webm_out)
                print(f"ffmpeg not installed locally; saved raw recording to {webm_out} ({webm_out.stat().st_size / (1024*1024):.2f} MB)")
    finally:
        for proc in (server, static_srv):
            try:
                proc.terminate()
                proc.wait(timeout=4)
            except Exception:
                proc.kill()
        tmpdir.cleanup()


if __name__ == "__main__":
    main()
