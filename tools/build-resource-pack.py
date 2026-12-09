#!/usr/bin/env python3
"""Build original Nocturne pixel art and a deterministic optional resource pack.

Only the Python standard library is used. No downloaded texture or font is included.
"""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import struct
import zipfile
import zlib

ROOT = Path(__file__).resolve().parents[1]
PACK = ROOT / "resource-pack"
OUTPUT = ROOT / "build" / "distributions" / "Nocturne-resource-pack.zip"
COLORS = {
    ".": (0, 0, 0, 0), "ink": (29, 28, 40, 255), "shade": (57, 51, 65, 255),
    "red": (196, 59, 59, 255), "redlight": (239, 110, 94, 255),
    "green": (104, 184, 135, 255), "greendark": (52, 104, 79, 255),
    "gold": (229, 185, 91, 255), "goldlight": (255, 225, 158, 255),
    "violet": (183, 139, 230, 255), "purple": (107, 68, 151, 255),
    "blue": (102, 135, 196, 255), "silver": (199, 207, 216, 255),
    "white": (242, 240, 224, 255), "brown": (118, 78, 57, 255),
    "pink": (232, 127, 163, 255),
}


class Canvas:
    def __init__(self, width: int = 16, height: int = 16, background: str = "."):
        self.width, self.height = width, height
        self.pixels = [[COLORS[background] for _ in range(width)] for _ in range(height)]

    def pixel(self, x: int, y: int, color: str) -> None:
        if 0 <= x < self.width and 0 <= y < self.height:
            self.pixels[y][x] = COLORS[color]

    def rect(self, x: int, y: int, width: int, height: int, color: str) -> None:
        for row in range(y, y + height):
            for column in range(x, x + width):
                self.pixel(column, row, color)

    def line(self, x1: int, y1: int, x2: int, y2: int, color: str) -> None:
        length = max(abs(x2 - x1), abs(y2 - y1), 1)
        for step in range(length + 1):
            self.pixel(round(x1 + (x2 - x1) * step / length), round(y1 + (y2 - y1) * step / length), color)

    def polygon(self, points: list[tuple[int, int]], color: str) -> None:
        # Pixel-centre even/odd scan conversion; every sprite is authored below.
        for y in range(self.height):
            for x in range(self.width):
                px, py = x + 0.5, y + 0.5
                inside = False
                previous = points[-1]
                for current in points:
                    ax, ay = previous
                    bx, by = current
                    if (ay > py) != (by > py) and px < (bx - ax) * (py - ay) / (by - ay) + ax:
                        inside = not inside
                    previous = current
                if inside:
                    self.pixel(x, y, color)

    def png(self, path: Path, scale: int = 1) -> None:
        path.parent.mkdir(parents=True, exist_ok=True)
        width, height = self.width * scale, self.height * scale
        raw = b"".join(
            b"\x00" + b"".join(bytes(self.pixels[y // scale][x // scale]) for x in range(width))
            for y in range(height)
        )

        def chunk(kind: bytes, data: bytes) -> bytes:
            return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

        path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
                         + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def wolf(white: bool = False) -> Canvas:
    art = Canvas()
    color = "silver" if white else "red"
    art.polygon([(2, 1), (6, 4), (10, 4), (14, 1), (13, 11), (8, 15), (3, 11)], "ink")
    art.polygon([(3, 3), (6, 6), (10, 6), (13, 3), (12, 10), (8, 13), (4, 10)], color)
    art.line(4, 7, 6, 8, "goldlight")
    art.line(9, 8, 11, 7, "goldlight")
    art.polygon([(6, 10), (10, 10), (8, 12)], "ink")
    art.pixel(5, 4, "white" if white else "redlight")
    return art


def villager() -> Canvas:
    art = Canvas()
    art.polygon([(3, 7), (4, 3), (8, 1), (12, 3), (13, 7), (14, 14), (2, 14)], "ink")
    art.polygon([(4, 6), (5, 4), (8, 2), (11, 4), (12, 6), (12, 13), (4, 13)], "green")
    art.rect(5, 6, 6, 5, "goldlight")
    art.rect(6, 7, 1, 1, "ink"); art.rect(9, 7, 1, 1, "ink")
    art.rect(7, 10, 2, 1, "brown")
    art.line(5, 12, 11, 12, "greendark")
    return art


def seer() -> Canvas:
    art = Canvas()
    art.polygon([(1, 8), (5, 4), (11, 4), (15, 8), (11, 12), (5, 12)], "ink")
    art.polygon([(2, 8), (6, 5), (10, 5), (14, 8), (10, 11), (6, 11)], "white")
    art.rect(6, 5, 4, 6, "violet"); art.rect(7, 6, 2, 4, "purple")
    art.pixel(7, 6, "white"); art.pixel(8, 9, "ink")
    art.line(8, 1, 8, 2, "gold"); art.line(8, 14, 8, 15, "gold")
    art.pixel(3, 2, "violet"); art.pixel(12, 13, "violet")
    return art


def witch() -> Canvas:
    art = Canvas()
    art.rect(6, 1, 4, 2, "brown"); art.rect(5, 3, 6, 2, "silver")
    art.polygon([(5, 5), (11, 5), (14, 12), (12, 15), (4, 15), (2, 12)], "ink")
    art.polygon([(6, 5), (10, 5), (12, 10), (4, 10)], "silver")
    art.polygon([(4, 10), (12, 10), (13, 12), (11, 14), (5, 14), (3, 12)], "violet")
    art.rect(5, 8, 1, 2, "white"); art.pixel(6, 11, "white"); art.pixel(10, 12, "purple")
    return art


def guard() -> Canvas:
    art = Canvas()
    art.polygon([(2, 2), (8, 0), (14, 2), (13, 10), (8, 15), (3, 10)], "ink")
    art.polygon([(3, 3), (8, 1), (13, 3), (12, 10), (8, 13), (4, 10)], "gold")
    art.polygon([(5, 4), (8, 3), (11, 4), (10, 9), (8, 11), (6, 9)], "greendark")
    art.line(8, 4, 8, 9, "green"); art.line(6, 6, 10, 6, "green")
    return art


def hunter() -> Canvas:
    art = Canvas()
    art.line(4, 1, 10, 4, "ink"); art.line(10, 4, 12, 8, "ink"); art.line(12, 8, 10, 12, "ink"); art.line(10, 12, 4, 15, "ink")
    art.line(4, 2, 9, 5, "gold"); art.line(9, 5, 11, 8, "gold"); art.line(11, 8, 9, 11, "gold"); art.line(9, 11, 4, 14, "gold")
    art.line(4, 2, 4, 14, "silver"); art.line(1, 8, 14, 8, "brown")
    art.polygon([(14, 6), (16, 8), (14, 10)], "silver")
    art.line(1, 6, 3, 8, "green"); art.line(1, 10, 3, 8, "green")
    return art


def cupid() -> Canvas:
    art = Canvas()
    art.polygon([(2, 4), (5, 2), (8, 4), (11, 2), (14, 4), (14, 8), (8, 14), (2, 8)], "ink")
    art.polygon([(3, 4), (5, 3), (8, 5), (11, 3), (13, 4), (13, 8), (8, 12), (3, 8)], "pink")
    art.line(1, 13, 14, 2, "gold"); art.polygon([(12, 1), (15, 1), (15, 4)], "goldlight")
    art.pixel(4, 5, "white"); art.pixel(4, 6, "white")
    return art


def raven() -> Canvas:
    art = Canvas()
    art.polygon([(1, 5), (5, 7), (8, 3), (11, 3), (13, 5), (15, 6), (12, 7), (11, 11), (7, 13), (2, 10)], "ink")
    art.polygon([(2, 6), (6, 8), (8, 5), (10, 5), (10, 10), (7, 11), (3, 9)], "purple")
    art.line(4, 8, 7, 9, "violet"); art.pixel(10, 5, "goldlight")
    art.line(7, 12, 6, 14, "gold"); art.line(9, 11, 9, 14, "gold")
    art.line(4, 14, 12, 14, "brown")
    return art


def jester() -> Canvas:
    art = Canvas()
    art.polygon([(1, 3), (6, 6), (8, 1), (10, 6), (15, 3), (12, 11), (4, 11)], "ink")
    art.polygon([(2, 4), (6, 7), (8, 2), (8, 10), (4, 10)], "violet")
    art.polygon([(8, 2), (10, 7), (14, 4), (12, 10), (8, 10)], "gold")
    art.rect(5, 10, 6, 4, "goldlight"); art.rect(6, 11, 1, 1, "ink"); art.rect(9, 11, 1, 1, "ink")
    art.rect(7, 13, 2, 1, "red")
    art.pixel(1, 3, "white"); art.pixel(8, 1, "white"); art.pixel(14, 3, "white")
    return art


def gypsy() -> Canvas:
    """A moonlit crystal and ribbon, the original Nocturne mark for the Gitane."""
    art = Canvas()
    art.polygon([(8, 1), (12, 4), (13, 9), (10, 14), (6, 14), (3, 9), (4, 4)], "ink")
    art.polygon([(8, 2), (11, 5), (11, 9), (9, 12), (6, 12), (4, 8), (5, 5)], "violet")
    art.line(5, 5, 10, 10, "pink")
    art.line(10, 5, 6, 10, "goldlight")
    art.pixel(8, 4, "white"); art.pixel(8, 8, "gold")
    art.line(1, 14, 6, 12, "gold"); art.line(15, 14, 10, 12, "gold")
    art.pixel(2, 13, "pink"); art.pixel(13, 13, "pink")
    return art


def vote() -> Canvas:
    art = Canvas()
    art.rect(3, 1, 11, 14, "ink"); art.rect(4, 2, 9, 12, "goldlight")
    art.line(6, 4, 10, 4, "brown"); art.line(6, 6, 10, 6, "brown")
    art.line(5, 10, 7, 12, "greendark"); art.line(7, 12, 12, 7, "greendark")
    art.line(5, 9, 7, 11, "green"); art.line(7, 11, 12, 6, "green")
    return art


def power() -> Canvas:
    art = Canvas()
    art.polygon([(8, 0), (10, 5), (16, 7), (11, 10), (10, 16), (7, 11), (1, 12), (5, 8), (2, 3), (7, 5)], "ink")
    art.polygon([(8, 2), (9, 6), (13, 7), (10, 9), (9, 13), (7, 10), (3, 11), (6, 8), (4, 5), (8, 7)], "violet")
    art.rect(7, 7, 3, 3, "goldlight"); art.pixel(2, 1, "gold"); art.pixel(13, 13, "gold")
    return art


def valley_map(fortified: bool = False) -> Canvas:
    art = Canvas()
    art.polygon([(1, 3), (6, 1), (10, 3), (15, 1), (15, 13), (10, 15), (6, 13), (1, 15)], "ink")
    art.polygon([(2, 4), (6, 2), (10, 4), (14, 2), (14, 12), (10, 14), (6, 12), (2, 14)], "goldlight")
    art.line(2, 12, 5, 8, "blue")
    art.line(5, 8, 8, 9, "blue")
    art.line(8, 9, 10, 6, "blue")
    art.line(10, 6, 13, 5, "blue")
    art.pixel(4, 6, "greendark")
    art.pixel(5, 5, "greendark")
    art.pixel(11, 11, "greendark")
    if fortified:
        for x in (6, 11):
            art.rect(x, 7, 2, 4, "ink")
            art.pixel(x, 6, "brown")
            art.pixel(x + 1, 6, "brown")
        art.rect(8, 9, 3, 2, "brown")
        art.pixel(9, 10, "gold")
    else:
        art.rect(6, 7, 2, 2, "brown")
        art.rect(9, 9, 2, 2, "purple")
        art.pixel(7, 6, "red")
        art.pixel(10, 8, "red")
    return art


def tribunal_seal() -> Canvas:
    art = Canvas()
    art.polygon([(5, 1), (11, 1), (15, 5), (15, 11), (11, 15), (5, 15), (1, 11), (1, 5)], "ink")
    art.polygon([(5, 2), (11, 2), (14, 5), (14, 11), (11, 14), (5, 14), (2, 11), (2, 5)], "red")
    art.line(4, 4, 11, 4, "redlight")
    art.line(8, 4, 8, 11, "gold")
    art.line(4, 6, 12, 6, "goldlight")
    for x in (4, 12):
        art.line(x, 6, x - 1, 9, "gold")
        art.line(x, 6, x + 1, 9, "gold")
        art.line(x - 1, 9, x + 1, 9, "goldlight")
    art.line(6, 11, 10, 11, "goldlight")
    return art


def write_json(path: Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")


def role_card(name: str, glyph: Canvas) -> Canvas:
    """Draw a stained-glass role card, keeping the original glyph readable at inventory scale."""
    accents = {
        "villager": ("gold", "goldlight"), "werewolf": ("red", "redlight"),
        "white_wolf": ("blue", "silver"), "seer": ("purple", "violet"),
        "witch": ("purple", "pink"), "guard": ("greendark", "green"),
        "hunter": ("brown", "gold"), "cupid": ("purple", "pink"),
        "raven": ("blue", "violet"), "jester": ("red", "goldlight"),
        "gypsy": ("violet", "goldlight"),
    }
    pane, trim = accents[name]
    art = Canvas(48, 48)
    art.polygon([(10, 3), (37, 3), (42, 8), (42, 40), (37, 45), (10, 45), (5, 40), (5, 8)], "ink")
    art.rect(7, 8, 34, 32, "shade")
    art.polygon([(24, 5), (39, 12), (39, 36), (24, 42), (8, 36), (8, 12)], pane)
    art.polygon([(24, 9), (35, 15), (35, 34), (24, 38), (12, 34), (12, 15)], "ink")
    for corner in (9, 37):
        art.rect(corner, 10, 2, 2, trim)
        art.rect(corner, 36, 2, 2, trim)
    art.line(11, 5, 36, 5, trim)
    art.line(11, 43, 36, 43, trim)
    for y in range(16):
        for x in range(16):
            pixel = glyph.pixels[y][x]
            if pixel[3]:
                for dy in range(2):
                    for dx in range(2):
                        art.pixels[7 + y * 2 + dy][8 + x * 2 + dx] = pixel
    return art


def main() -> None:
    cover_icons = {
        "villager": villager(), "werewolf": wolf(), "seer": seer(), "witch": witch(),
        "guard": guard(), "hunter": hunter(), "cupid": cupid(), "raven": raven(), "gypsy": gypsy(),
        "white_wolf": wolf(True), "jester": jester(), "vote": vote(), "power": power(),
    }
    menu_icons = {"val_map": valley_map(), "fort_map": valley_map(True), "tribunal_seal": tribunal_seal()}
    icons = cover_icons | menu_icons
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--icon", choices=icons, action="append", help="Render only these item icons")
    args = parser.parse_args()
    for name in dict.fromkeys(args.icon) if args.icon else icons:
        art = icons[name]
        path = PACK / "assets" / "nocturne" / "textures" / "item" / f"{name}.png"
        if name in menu_icons or name in {"vote", "power"}:
            art.png(path, 2)
        else:
            role_card(name, art).png(path)
        write_json(PACK / "assets" / "nocturne" / "models" / "item" / f"{name}.json", {
            "parent": "minecraft:item/generated", "textures": {"layer0": f"nocturne:item/{name}"},
        })
        write_json(PACK / "assets" / "nocturne" / "items" / f"{name}.json", {
            "model": {"type": "minecraft:model", "model": f"nocturne:item/{name}"},
        })
    if args.icon:
        return

    write_json(PACK / "pack.mcmeta", {"pack": {
        "description": "NOCTURNE — Cartes gravées et bande-son originale",
        "min_format": [97, 1], "max_format": [97, 1],
    }})

    # Presentation image, the same original sprites on a night-blue background.
    presentation = Canvas(64, 64, "ink")
    presentation.rect(2, 2, 60, 60, "shade")
    presentation.rect(3, 3, 58, 58, "ink")
    presentation.line(5, 5, 58, 5, "gold")
    presentation.line(5, 58, 58, 58, "gold")
    for index, art in enumerate(cover_icons.values()):
        ox, oy = 8 + (index % 3) * 17, 7 + (index // 3) * 12
        # Compact 12px versions preserve the pixel-art motif without external fonts.
        for y in range(11):
            for x in range(12):
                pixel = art.pixels[min(15, round(y * 15 / 10))][min(15, round(x * 15 / 11))]
                if pixel[3]:
                    presentation.pixels[oy + y][ox + x] = pixel
    presentation.png(PACK / "pack.png", 2)
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(OUTPUT, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        for path in sorted(PACK.rglob("*")):
            if path.is_file() and path.name != "README.md":
                metadata = zipfile.ZipInfo(path.relative_to(PACK).as_posix(), (2026, 1, 1, 0, 0, 0))
                metadata.compress_type = zipfile.ZIP_DEFLATED
                metadata.external_attr = 0o644 << 16
                archive.writestr(metadata, path.read_bytes())
    digest = hashlib.sha1(OUTPUT.read_bytes()).hexdigest()
    OUTPUT.with_suffix(".zip.sha1").write_text(digest + "\n", encoding="ascii")
    print(f"Pack : {OUTPUT}")
    print(f"SHA-1 : {digest}")
    print(f"Icônes : {len(icons)} ; format déclaré : 97.1 ; validation client non exécutée")


if __name__ == "__main__":
    main()
