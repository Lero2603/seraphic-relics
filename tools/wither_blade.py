"""Draws the Wither Blade texture.

Run from the project root: python tools/wither_blade.py
"""
from math import sin, pi
from pathlib import Path
from PIL import Image

OUT = Path("src/main/resources/assets/lifestealer/textures/item/wither_blade.png")
SIZE = 32

OUTLINE = (9, 8, 12)
STEEL = [(24, 23, 30), (36, 35, 44), (52, 51, 62)]
EDGE = (104, 104, 116)
EDGE_TIP = (158, 158, 168)
VEIN = (150, 48, 214)
VEIN_HOT = (222, 140, 255)
BONE = [(70, 68, 72), (104, 101, 102), (146, 142, 138)]
GRIP = [(44, 30, 52), (24, 17, 30)]


def draw():
    px = {}  # (x, y) with y pointing up from the bottom left corner

    # Wavy blade. a runs along the sword, b across it.
    start, tip = 21, 60
    for x in range(SIZE):
        for y in range(SIZE):
            a, b = x + y, x - y
            if not start <= a <= tip:
                continue
            t = (a - start) / (tip - start)
            mid = 1.7 * sin(t * 3.2 * pi) * (1 - t)
            half = 4.3 * (1 - t) ** 0.55 + 0.4
            d = b - mid
            if abs(d) > half:
                continue
            if abs(d) < 0.95 and 0.04 < t < 0.8:
                px[x, y] = VEIN_HOT if a % 9 in (0, 1) else VEIN
            elif d > half - 1.5:
                px[x, y] = EDGE_TIP if t > 0.7 else EDGE
            else:
                px[x, y] = STEEL[2 if d > 0 else 1 if d > -2 else 0]

    # Grip and pommel.
    for i in range(3, 10):
        for x, y in ((i, i), (i + 1, i), (i, i + 1)):
            px[x, y] = GRIP[(i // 2) % 2]
    for x in range(1, 5):
        for y in range(1, 5):
            if (x, y) not in ((1, 1), (4, 4), (1, 4), (4, 1)):
                px[x, y] = BONE[1]
    px[2, 3] = px[3, 2] = VEIN_HOT

    # Horned bone guard, bending towards the tip.
    for s, (dx, dy) in enumerate([(0, 0), (1, -1), (2, -2), (3, -3), (4, -3), (5, -3), (6, -2), (7, -1)]):
        shade = BONE[2] if s > 5 else BONE[1] if s > 1 else BONE[0]
        cx, cy = 10 + dx, 10 + dy
        for flip in (False, True):
            for ox, oy in ((0, 0), (0, 1), (1, 0)) if s < 6 else ((0, 0),):
                x, y = cx + ox, cy + oy
                px[(y, x) if flip else (x, y)] = shade
    # Glowing eye in the middle of the guard.
    for p in ((10, 10), (11, 11), (10, 11), (11, 10)):
        px[p] = VEIN
    px[11, 11] = VEIN_HOT

    # One pixel outline.
    for x, y in list(px):
        for n in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            px.setdefault(n, OUTLINE)

    img = Image.new("RGBA", (SIZE, SIZE))
    for (x, y), color in px.items():
        if 0 <= x < SIZE and 0 <= y < SIZE:
            img.putpixel((x, SIZE - 1 - y), color + (255,))
    return img


if __name__ == "__main__":
    draw().save(OUT)
