#!/usr/bin/env python3
"""Generate printable NAV:<node-id> labels from the venue nodes.csv."""
import argparse
import csv
from pathlib import Path

import qrcode
from PIL import ImageDraw, ImageFont


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--nodes", type=Path, default=Path("app/src/main/assets/nodes.csv"))
    parser.add_argument("--output", type=Path, default=Path("qr-codes"))
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    with args.nodes.open(newline="", encoding="utf-8") as source:
        for node in csv.DictReader(source):
            code = qrcode.QRCode(box_size=10, border=4)
            code.add_data(f"NAV:{node['id']}")
            code.make(fit=True)
            qr = code.make_image(fill_color="black", back_color="white").convert("RGB")
            canvas = Image.new("RGB", (qr.width, qr.height + 72), "white")
            canvas.paste(qr, (0, 0))
            draw = ImageDraw.Draw(canvas)
            draw.text((12, qr.height + 12), node["name"], fill="black")
            canvas.save(args.output / f"{node['id']}.png")


if __name__ == "__main__":
    main()
