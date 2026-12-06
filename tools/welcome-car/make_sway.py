#!/usr/bin/env python3
"""Turn a partial car turntable clip into a smooth, seamless "sway" loop for the Welcome screen.

The source swings one way (e.g. front 3/4 -> side -> rear 3/4) and then jumps. This keeps the poses
[--first, --last], plays them forward and back (ping-pong) with ease-in/out at both ends, and blends
neighbouring poses so the output runs at --fps however few poses the source has. The result loops
seamlessly, so the app just plays it forward. A true 360 clip needs none of this: drop it in as is.

    python3 make_sway.py src.mp4 out.mp4 --first 0 --last 16 --sweep 3.2 --fps 24 [--poster poster.webp]

Needs ffmpeg on PATH and Pillow.
"""
import argparse
import math
import subprocess
import sys
import tempfile
from pathlib import Path

from PIL import Image


def ease(t: float) -> float:
    """Cosine ease-in/out on [0, 1]: slow at both ends, so the turn-around reads as a sway."""
    return 0.5 - 0.5 * math.cos(math.pi * t)


def pose_at(t: float, poses: int) -> float:
    """Fractional pose index for loop time t in [0, 1): forward on the first half, back on the second."""
    half = t * 2.0
    u = half if half < 1.0 else 2.0 - half
    return ease(u) * (poses - 1)


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("src")
    ap.add_argument("out")
    ap.add_argument("--first", type=int, default=0)
    ap.add_argument("--last", type=int, required=True)
    ap.add_argument("--sweep", type=float, default=3.2, help="seconds for one direction")
    ap.add_argument("--fps", type=int, default=24)
    ap.add_argument("--gop", type=int, default=4, help="key frame interval: short, so seeking per frame is cheap")
    ap.add_argument("--crf", type=int, default=24)
    ap.add_argument("--poster", help="also write the first pose as a still (e.g. .webp)")
    a = ap.parse_args()

    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(["ffmpeg", "-v", "error", "-i", a.src, "-vsync", "0", f"{tmp}/p%04d.png"], check=True)
        frames = sorted(Path(tmp).glob("p*.png"))[a.first:a.last + 1]
        if len(frames) < 2:
            sys.exit("need at least two poses")
        poses = [Image.open(f).convert("RGB") for f in frames]
        count = round(2 * a.sweep * a.fps)
        enc = subprocess.Popen(
            ["ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24",
             "-s", f"{poses[0].width}x{poses[0].height}", "-r", str(a.fps), "-i", "-",
             "-an", "-c:v", "libx264", "-profile:v", "baseline", "-pix_fmt", "yuv420p",
             "-g", str(a.gop), "-keyint_min", str(a.gop), "-sc_threshold", "0",
             "-crf", str(a.crf), "-movflags", "+faststart", a.out],
            stdin=subprocess.PIPE,
        )
        for i in range(count):  # the last frame stops one step short of frame 0, so the loop has no repeat
            p = pose_at(i / count, len(poses))
            lo = int(p)
            hi = min(lo + 1, len(poses) - 1)
            enc.stdin.write(Image.blend(poses[lo], poses[hi], p - lo).tobytes())
        enc.stdin.close()
        if enc.wait() != 0:
            return 1
        if a.poster:
            poses[0].save(a.poster, quality=82)
    print(f"{a.out}: {count} frames, {count / a.fps:.2f} s loop at {a.fps} fps")
    return 0


if __name__ == "__main__":
    sys.exit(main())
