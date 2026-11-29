"""시연 녹화(record.mjs)를 다듬는다: 로그인 앞부분을 잘라 내고, AI를 기다리는 구간은 약 3초로 빨리 감는다.

실행: python3 docs/demo/edit.py <timeline.json> <나갈 mp4>
timeline.json: {"video": 원본 webm, "timeline": [{"type": "start"|"waitStart"|"waitEnd", "t": 초, "label": ...}]}
"""
import json
import subprocess
import sys

WAIT_SECONDS = 3.0


def segments(timeline, total):
    start = next((e["t"] for e in timeline if e["type"] == "start"), 0.0)
    waits, opened = [], None
    for e in timeline:
        if e["type"] == "waitStart":
            opened = e["t"]
        elif e["type"] == "waitEnd" and opened is not None:
            waits.append((opened, e["t"]))
            opened = None
    out, at = [], start
    for a, b in waits:
        if a > at:
            out.append((at, a, 1.0))
        length = b - a
        out.append((a, b, max(1.0, length / WAIT_SECONDS)))
        at = b
    if total > at:
        out.append((at, total, 1.0))
    return out


def duration(path):
    probe = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", path],
                           capture_output=True, text=True, check=True)
    return float(probe.stdout.strip())


def main():
    data = json.load(open(sys.argv[1], encoding="utf-8"))
    video, out = data["video"], sys.argv[2]
    parts = segments(data["timeline"], duration(video))
    filters = []
    for i, (a, b, speed) in enumerate(parts):
        filters.append(f"[0:v]trim=start={a:.3f}:end={b:.3f},setpts=(PTS-STARTPTS)/{speed:.3f}[v{i}]")
    filters.append("".join(f"[v{i}]" for i in range(len(parts))) + f"concat=n={len(parts)}:v=1:a=0,fps=25[out]")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", video, "-filter_complex", ";".join(filters), "-map", "[out]",
                    "-c:v", "libx264", "-preset", "slow", "-crf", "28", "-pix_fmt", "yuv420p", "-movflags", "+faststart", out],
                   check=True)
    for a, b, speed in parts:
        print(f"{a:7.1f} ~ {b:7.1f}  x{speed:.1f}")
    print(f"done: {out} ({duration(out):.1f}s)")


if __name__ == "__main__":
    main()
