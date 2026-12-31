#!/usr/bin/env python3
"""Decode the two exported renderer loops and compare their wrap with every ordinary frame step."""
import json
import subprocess
import sys
from pathlib import Path
import numpy as np


def measure(path):
    info = json.loads(subprocess.check_output([
        'ffprobe','-v','error','-show_streams','-of','json',str(path)
    ]))['streams']
    if len(info) != 1 or info[0]['codec_type'] != 'video':
        raise ValueError('Expected video only')
    stream = info[0]
    size = stream['width'] * stream['height']
    steps = []
    first = last = None
    def delta(a, b):
        return float(np.mean(np.abs(a - b)))
    with subprocess.Popen(['ffmpeg', '-loglevel','error','-threads','1','-i',str(path),
                           '-pix_fmt','gray','-f','rawvideo','-threads','1','-'], stdout=subprocess.PIPE) as proc:
        while raw := proc.stdout.read(size):
            if len(raw) != size:
                raise ValueError('Partial frame')
            frame = np.frombuffer(raw, dtype=np.uint8).astype(np.int16)
            if first is None:
                first = frame
            else:
                steps.append(delta(last, frame))
            last = frame
        if proc.wait() or len(steps) != 479:
            raise ValueError('Expected 480 decoded frames')
    return dict(frames=len(steps)+1, seconds=float(stream['duration']), rate=stream['avg_frame_rate'],
                median_step=round(float(np.median(steps)),5), p99_step=round(float(np.percentile(steps,99)),5),
                largest_step=round(max(steps),5), wrap_step=round(delta(first,last),5))


def raw(path):
    # ARGB readback from ArtworkAndroidTest. Compare RGB in code value units before encoding.
    source = np.memmap(path, mode='r', dtype=np.uint8, shape=(480,400,640,4))
    def difference(index):
        return float(np.mean(np.abs(source[index, :, :, 1:].astype(np.int16) - source[index-1, :, :, 1:])))
    steps = [difference(i) for i in range(1,480)]
    return dict(frames=480, median_rgb_step=round(float(np.median(steps)),5),
                p99_rgb_step=round(float(np.percentile(steps,99)),5),
                largest_rgb_step=round(max(steps),5), wrap_rgb_step=round(difference(0),5))


if __name__ == '__main__':
    directory = Path(__file__).resolve().parent / 'evidence'
    result = {}
    for k in ('autumn','ocean'):
        result[k] = measure(directory / f'aurora-{k}-renderer-test.mp4')
        if len(sys.argv) > 1:
            result[k]['source'] = raw(Path(sys.argv[1]) / f'{k}.argb')
    print(json.dumps(result, indent=2))
