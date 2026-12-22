"""Compare the side margins of two 1200×540 Cinema videos.

Run with Python 3, NumPy, FFmpeg and ffprobe. The output describes encoded
pictures. It cannot predict a phone's brightness, gamma or viewing comfort.
"""
import argparse
import json
import subprocess

import numpy as np


def measure(path, recording=False):
    metadata = subprocess.check_output([
        "ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries",
        "stream=width,height,avg_frame_rate,nb_frames", "-of", "json", path,
    ])
    video = json.loads(metadata)["streams"][0]
    if (video["width"], video["height"]) != (1200, 540):
        raise ValueError(f"{path} must be 1200×540")
    if not recording and video["avg_frame_rate"] != "30/1":
        raise ValueError(f"{path} must be a 1200×540, 30 fps Cinema preview")
    expected = int(video["nb_frames"]) if recording else 360
    # Keep each actual frame once, even with variable screenrecord timestamps.
    timing = ["-fps_mode", "passthrough", "-enc_time_base", "1:1000000"] if recording else []
    channels = np.linspace(0, 1, 256)
    linear = np.where(channels <= .04045, channels / 12.92, ((channels + .055) / 1.055) ** 2.4)
    frames = []
    with subprocess.Popen([
        "ffmpeg", "-v", "error", "-threads", "2", "-i", path, "-map", "0:v:0",
        *timing, "-pix_fmt", "rgb24", "-f", "rawvideo", "-",
    ], stdout=subprocess.PIPE) as decoder:
        while data := decoder.stdout.read(1200 * 540 * 3):
            rgb = np.frombuffer(data, np.uint8).reshape(540, 1200, 3)
            # The title and playback controls sit above or below these rows.
            sides = np.stack((rgb[108:410, :120], rgb[108:410, -120:]))
            luminance = linear[sides] @ np.array([.2126, .7152, .0722])
            span = sides.max(axis=3) - sides.min(axis=3)
            outer = (luminance[0, :, :60].mean() + luminance[1, :, -60:].mean()) / 2
            # Read both margins from the video outward. Skip two pixels at the
            # boundaries to reduce the impact of video compression.
            bands = np.stack((sides[0, :, ::-1], sides[1]))
            samples = [side[:, x:x+4].max(axis=2).mean()
                       for side in bands for x in (2, 58, 114)]
            # A horizontal block boundary causes a large step between successive
            # rows. Average across 16 columns to limit noise from the video codec.
            rows = bands[:, :, 8:24, :].mean(axis=2)
            jumps = np.abs(np.diff(rows, axis=1)).max(axis=(1, 2))
            frames.append([luminance.mean(), *luminance.mean(axis=(1, 2)), span.mean(), outer,
                           *samples, *jumps])
    if decoder.returncode or not frames or len(frames) != expected:
        raise ValueError(f"Expected {expected} complete frames from {path}")
    return np.mean(frames, axis=0)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("before")
    parser.add_argument("after")
    parser.add_argument("--recording", action="store_true",
                        help="the second file is an Android screen recording with its own frame rate and duration")
    args = parser.parse_args()
    before, after = measure(args.before), measure(args.after, args.recording)
    print("Metric                  Before     After     Ratio")
    labels = ("Both sides", "Left", "Right", "RGB channel span", "Outer half of sides")
    labels += tuple(f"{side} {position} RGB" for side in ("Left", "Right")
                    for position in ("near", "mid", "far"))
    labels += ("Left max row step", "Right max row step")
    for label, old, new in zip(labels, before, after):
        ratio = f"{new/old:.2f}x" if old else "n/a"
        print(f"{label:20} {old:9.5f} {new:9.5f} {ratio:>9}")
