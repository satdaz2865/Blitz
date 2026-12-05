#!/usr/bin/env python3
"""Generates the webOS app icon, large icon and splash screen as PNGs, no dependencies."""
import os
import random
import struct
import zlib

ROOT = os.path.join(os.path.dirname(__file__), "..")

BLACK = (0, 0, 0)
RED = (0xB3, 0x33, 0x26)
PURPLE = (0xA6, 0x40, 0xB3)
WHITE = (0xF2, 0xF2, 0xF2)
GREEN = (0x59, 0xD9, 0x33)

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


def icon(size):
    """The same blocky 'B' skyline mark used by the Android TV launcher icon."""
    px = blank(size, size)
    scale = max(2, size // 16)
    tw = text_width("B", scale, 0)
    draw_text(px, size, size, "B", (size - tw) // 2, (size - 7 * scale) // 2, scale, 0, RED)
    draw_rect(px, size, size, 0, size - max(2, size // 20), size, size, GREEN)
    bar = max(2, size // 16)
    draw_rect(px, size, size, size // 8, size // 5, size // 8 + bar, size - bar, WHITE)
    draw_rect(px, size, size, size - size // 8 - bar, size // 4, size - size // 8, size - bar, WHITE)
    return px


def splash():
    """1920x1080 launch screen: title over the game's skyline silhouette."""
    w, h = 1920, 1080
    px = blank(w, h)

    rnd = random.Random(3)
    x = 120
    while x < w - 60:
        bw = rnd.randint(60, 170)
        bh = rnd.randint(90, 250)
        draw_rect(px, w, h, x, h - bh - 24, min(w, x + bw), h - 24, (0x1A, 0x1A, 0x2E))
        for wy in range(h - bh - 16, h - 40, 44):
            for wx in range(x + 18, min(w, x + bw) - 18, 38):
                if rnd.random() < 0.45:
                    draw_rect(px, w, h, wx, wy, wx + 12, wy + 12, (0x33, 0x33, 0x5E))
        x += bw + rnd.randint(12, 36)

    # ground
    draw_rect(px, w, h, 0, h - 24, w, h, GREEN)

    # title
    scale = 40
    gap = 50
    tw = text_width("BLITZ", scale, gap)
    draw_text(px, w, h, "BLITZ", (w - tw) // 2, 250, scale, gap, RED)

    # subtitle
    s2 = 12
    g2 = 16
    tw2 = text_width("VIC-20", s2, g2)
    draw_text(px, w, h, "VIC-20", (w - tw2) // 2, 620, s2, g2, PURPLE)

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
                draw_rect(px, w, h, 1500 + c * 24, 640 + r * 24, 1524 + c * 24, 664 + r * 24, RED)
    return px


if __name__ == "__main__":
    write_png(os.path.join(ROOT, "icon.png"), 80, 80, icon(80))
    write_png(os.path.join(ROOT, "largeIcon.png"), 130, 130, icon(130))
    write_png(os.path.join(ROOT, "splash.png"), 1920, 1080, splash())
