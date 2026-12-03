#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Render the 241 flag SVGs into transparent PNGs with headless Chrome.

Android cannot draw SVG from assets without a third-party library, so the
build converts them once. One sprite sheet is screenshotted, then sliced.
"""
import argparse
import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

from PIL import Image

CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
COLS, CELL_W, CELL_H = 16, 160, 120


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", required=True, help="官方 lipis/flag-icons 的 flags/4x3 SVG 目录路径")
    ap.add_argument("--out", default="app/src/main/assets/flags")
    args = ap.parse_args()

    src = Path(args.src)
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    codes = sorted(p.stem for p in src.glob("*.svg"))
    if not codes:
        sys.exit("no flags found")

    rows = (len(codes) + COLS - 1) // COLS
    width, height = COLS * CELL_W, rows * CELL_H
    cells = "\n".join(
        f'<div class="c"><img src="{src.resolve() / (code + ".svg")}"></div>'
        for code in codes
    )
    html = f"""<!doctype html><meta charset="utf-8"><style>
html,body{{margin:0;padding:0;background:transparent}}
.g{{display:grid;grid-template-columns:repeat({COLS},{CELL_W}px);}}
.c{{width:{CELL_W}px;height:{CELL_H}px;display:flex;align-items:center;justify-content:center;overflow:hidden}}
img{{max-width:92%;max-height:84%;object-fit:contain}}
</style><div class="g">{cells}</div>"""

    with tempfile.TemporaryDirectory() as tmp:
        page = Path(tmp) / "flags.html"
        shot = Path(tmp) / "flags.png"
        page.write_text(html, encoding="utf-8")
        cmd = [
            CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars",
            "--allow-file-access-from-files", "--force-device-scale-factor=1",
            "--default-background-color=00000000",
            f"--window-size={width},{height}",
            f"--screenshot={shot}", page.as_uri(),
        ]
        subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        sheet = Image.open(shot).convert("RGBA")
        if sheet.size != (width, height):
            sheet = sheet.crop((0, 0, width, height))
        for i, code in enumerate(codes):
            x, y = (i % COLS) * CELL_W, (i // COLS) * CELL_H
            tile = sheet.crop((x, y, x + CELL_W, y + CELL_H))
            tile.save(out / f"{code}.png", optimize=True)

    # 只保留数据里用到的国家，其余也留着（数据更新时不用重跑）。
    print(f"flags {len(codes)} -> {out}")
    print(f"bytes {sum(p.stat().st_size for p in out.glob('*.png')) / 1024:.0f} KB")


if __name__ == "__main__":
    main()
