#!/usr/bin/env python3
"""Generates the TV banner (320x180) and launcher icons as PNGs, no dependencies."""
import os
import random
import struct
import zlib

ROOT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res")

BLACK = (0, 0, 0)
RED = (0xB3, 0x33, 0x26)
PURPLE = (0xA6, 0x40, 0xB3)
WHITE = (0xF2, 0xF2, 0xF2)
GREEN = (0x59, 0xD9, 0x33)
BLUE = (0x33, 0x33, 0xBF)

# 5x7 blocky capitals, only the glyphs the artwork needs
FONT = {
    "B": ["11110", "10001", "10001", "11110", "10001", "10001", "11110"],
    "L": ["10000", "10000", "10000", "10000", "10000", "10000", "11111"],
    "I": ["11111", "00100", "00100", "00100", "00100", "00100", "11111"],
    "T": ["11111", "00100", "00100", "00100", "00100", "00100", "00100"],
    "Z": ["11111", "00001", "00010", "00100", "01000", "10000", "11111"],
    "V": ["10001", "10001", "10001", "10001", "10001", "01010", "00100"],
    "C": ["01110", "10001", "10000", "10000", "10000", "10001", "01110"],
    "2": ["01110", "10001", "00001", "00010", "00100", "01000", "11111"],
    "0": ["01110", "10001", "10011", "10101", "11001", "10001", "01110"],
    "-": ["00000", "00000", "00000", "11111", "00000", "00000", "00000"],
}


def write_png(path, w, h, pixels):
    """pixels: list of rows, each row a list of (r,g,b) tuples."""
    raw = b"".join(b"\x00" + bytes(v for p in row for v in p) for row in pixels)

    def chunk(tag, data):
        c = struct.pack(">I", len(data)) + tag + data
        return c + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    out = b"\x89PNG\r\n\x1a\n"
    out += chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0))
    out += chunk(b"IDAT", zlib.compress(raw, 9))
    out += chunk(b"IEND", b"")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(out)
    print("wrote", os.path.normpath(path), f"({w}x{h})")


def blank(w, h, color=BLACK):
    return [[color] * w for _ in range(h)]


def text_width(s, scale, gap):
    return len(s) * 5 * scale + (len(s) - 1) * gap


def draw_text(px, w, h, s, x, y, scale, gap, color):
    cx = x
    for ch in s:
        glyph = FONT[ch]
        for r in range(7):
            for c in range(5):
                if glyph[r][c] == "1":
                    for dy in range(scale):
                        for dx in range(scale):
                            px_y, px_x = y + r * scale + dy, cx + c * scale + dx
                            if 0 <= px_x < w and 0 <= px_y < h:
                                px[px_y][px_x] = color
        cx += 5 * scale + gap


def draw_rect(px, w, h, x0, y0, x1, y1, color):
    for y in range(max(0, y0), min(h, y1)):
        for x in range(max(0, x0), min(w, x1)):
            px[y][x] = color


def banner():
    w, h = 320, 180
    px = blank(w, h)

    # skyline silhouette (the game's skyline, tiny)
    rnd = random.Random(3)
    x = 18
    while x < w - 10:
        bw = rnd.randint(10, 26)
        bh = rnd.randint(14, 40)
        draw_rect(px, w, h, x, h - bh, min(w, x + bw), h, (0x1A, 0x1A, 0x2E))
        # a couple of lit windows
        for wy in range(h - bh + 4, h - 4, 7):
            for wx in range(x + 3, min(w, x + bw) - 3, 6):
                if rnd.random() < 0.45:
                    draw_rect(px, w, h, wx, wy, wx + 2, wy + 2, (0x33, 0x33, 0x5E))
        x += bw + rnd.randint(2, 6)

    # ground
    draw_rect(px, w, h, 0, h - 8, w, h, GREEN)

    # title
    scale = 8
    gap = 10
    tw = text_width("BLITZ", scale, gap)
    draw_text(px, w, h, "BLITZ", (w - tw) // 2, 26, scale, gap, RED)

    # subtitle
    s2 = 3
    g2 = 4
    tw2 = text_width("VIC-20", s2, g2)
    draw_text(px, w, h, "VIC-20", (w - tw2) // 2, 96, s2, g2, PURPLE)

    # little red biplane on the right
    plane = [
        ".....#....",
        "....###...",
        "##########",
        "..#######.",
        "....###...",
    ]
    for r in range(len(plane)):
        for c in range(len(plane[r])):
            if plane[r][c] == "#":
                draw_rect(px, w, h, 250 + c * 4, 104 + r * 4, 254 + c * 4, 108 + r * 4, RED)

    write_png(os.path.join(ROOT, "drawable", "tv_banner.png"), w, h, px)


def icons():
    for name, size in [
        ("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192),
    ]:
        px = blank(size, size)
        scale = max(2, size // 16)
        tw = text_width("B", scale, 0)
        draw_text(px, size, size, "B", (size - tw) // 2, (size - 7 * scale) // 2, scale, 0, RED)
        # green ground strip + tiny white pixel skyline
        draw_rect(px, size, size, 0, size - max(2, size // 20), size, size, GREEN)
        bar = max(2, size // 16)
        draw_rect(px, size, size, size // 8, size // 5, size // 8 + bar, size - bar, WHITE)
        draw_rect(px, size, size, size - size // 8 - bar, size // 4, size - size // 8, size - bar, WHITE)
        write_png(os.path.join(ROOT, f"mipmap-{name}", "ic_launcher.png"), size, size, px)


if __name__ == "__main__":
    banner()
    icons()
