#!/usr/bin/env python3
"""Render packet 4 concept mockups at 412dp @2x."""
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parent
CHROME = "google-chrome"
PAGES = [
    ("concept-a-start.html", 872),
    ("concept-a-after-log.html", 872),
    ("concept-a-effort.html", 872),
    ("concept-b-start.html", 872),
    ("concept-b-after-log.html", 872),
    ("concept-b-effort.html", 872),
    ("comparison.html", 920),
]


def shot(html: str, height: int) -> None:
    src = ROOT / html
    dest = ROOT / html.replace(".html", ".png")
    width = 872 if html == "comparison.html" else 412
    cmd = [
        "timeout", "20",
        CHROME,
        "--headless=new",
        "--disable-gpu",
        "--no-first-run",
        "--hide-scrollbars",
        "--virtual-time-budget=2000",
        "--force-device-scale-factor=2",
        f"--window-size={width},{height}",
        f"--screenshot={dest}",
        src.as_uri(),
    ]
    subprocess.run(cmd, check=False, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    if not dest.exists():
        raise SystemExit(f"missing {dest}")
    print(dest)


if __name__ == "__main__":
    for page, height in PAGES:
        shot(page, height)
