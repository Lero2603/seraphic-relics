"""Builds the Golden Reaper for every Sharpness level (0-10): textures, models and the item definition.

Run from the project root: python tools/golden_reaper.py (needs numpy and Pillow)
"""
import json

import numpy as np

from sword3d import ASSETS, CELL, PPU, TEX, Y0, Palette, Relief, display, export

MAX_LEVEL = 10

GOLD, STEEL, SPINE, BONE, HOLE = range(5)
PALETTE = Palette(
    materials=[((224, 150, 34), 120), ((40, 33, 62), 60), ((92, 80, 126), 80), ((206, 192, 160), 45), ((52, 38, 48), 0)],
    glow=(40, 214, 200), core=(190, 255, 244), halo=(8, 70, 72))

# The blade is described in the pixels of the original 48px sprite: a along the sword, b across it.
UNIT = 0.69 / 2 ** 0.5
SKULL_Y = -3.0
RUNES = ["#.#|###|.#.|.#.|##.", "##.|.##|.#.|##.|.##", ".#.|###|#.#|.#.|.#.", "#..|##.|.#.|.##|..#", "###|.#.|.##|.#.|#.."]


def along(a):
    """Model y (from the bottom of the frame) of a point of the sprite's diagonal."""
    return SKULL_Y + (a - 22) * UNIT


def tip_of(level):
    return 2 * (22 + round(level * 2.4)) - 5


def sculpt(level):
    r = Relief(STEEL)
    u, y, h, mat, glow, add = r.u, r.y, r.h, r.mat, r.glow, r.add

    a, b = (y - SKULL_Y) / UNIT + 22, -u / UNIT
    start, tip = 20, tip_of(level)
    grow = level / MAX_LEVEL
    left = tip - a
    back, front = np.full_like(a, -4 - grow), np.full_like(a, 5 + 2 * grow)
    # Scythe-like tip: the edge sweeps back to a point on the spine side.
    sweep = min(14 + 10 * grow, tip - 24 + 2)
    k = np.clip(1 - left / sweep, 0, 1)
    front -= (front - back - 1) * k ** 1.7
    back -= 1.5 * grow * k
    # Barbs on the spine, pointing back to the hilt.
    barb = (a - 24) % 16
    barbed = (a - 24 >= 12) & (left + barb > 14) & (barb < 6)
    back = np.where(barbed, back - 5.5 * np.clip(1 - barb / 6, 0, 1) ** 1.3, back)
    inside = (a >= start) & (left >= 0) & (b >= back) & (b <= front)
    edge, spine = front - b, b - back
    # Golden cutting edge rising to a ridge, a sunken body and a raised spine.
    gold = edge < 4
    height = np.where(gold, 0.12 + np.clip(edge, 0, 4) * 0.26, 0.8)
    height = np.where(~gold & (spine < 1.6), 0.98, height)
    height = np.minimum(height, 0.16 + np.clip(spine, 0, None) * 0.55) * (1 - 0.3 * k)
    add(np.where(inside, height, 0), np.where(gold, GOLD, np.where(spine < 1.6, SPINE, STEEL)))

    # One lit rune per level, snapped to the box grid so that its strokes stay crisp.
    n = TEX // CELL
    for i in range(level):
        row = round((along(28 + 4.9 * i) - Y0) * PPU / CELL) + 2
        col = n // 2 + round(0.9 * UNIT * PPU / CELL) - 1
        for dy, line in enumerate(RUNES[i % len(RUNES)].split("|")):
            for dx, key in enumerate(line):
                if key == "#":
                    ys, xs = (row - dy) * CELL, (col + dx) * CELL
                    glow[ys:ys + CELL, xs:xs + CELL] = inside[ys:ys + CELL, xs:xs + CELL]

    # Grip wrapped in gold, and a pommel with a gem.
    wave = np.sin((y + u * 0.6) * 4.2)
    radius = 0.85 + 0.13 * wave
    add(np.where((y > -11.5) & (y < -4), np.sqrt(np.clip(radius ** 2 - u ** 2, 0, None)), 0), np.where(wave > 0, GOLD, STEEL))
    add(r.ball(0, -11.3, 1.5), GOLD)
    glow[np.hypot(u, y + 11.3) < 0.72] = 1

    # Golden claws of the guard, curling towards the blade.
    for s in (-1, 1):
        add(r.tube((s * 1.4, -3.9), (s * 6.8, -6.4), (s * 6.9, 0.2), 1.2, 0.2), GOLD)

    # Skull with square glowing eyes.
    v = y - SKULL_Y
    cranium = 1 - np.abs(u / 2.5) ** 2.6 - np.abs((v - 0.2) / 2.1) ** 2.6
    jaw = 1 - (u / 1.65) ** 4 - ((v + 1.9) / 1.0) ** 4
    add(np.maximum(2.3 * np.clip(cranium, 0, None) ** 0.33, 1.9 * np.clip(jaw, 0, None) ** 0.3), BONE)
    face = (cranium > 0) | (jaw > 0)
    eyes = (np.abs(np.abs(u) - 1.08) < 0.58) & (np.abs(v + 0.1) < 0.58)
    nose = np.abs(u) < 0.36 * np.clip((-0.85 - v) / 0.6, 0, 1) * (v > -1.5)
    teeth = face & (v < -2.0) & (np.abs((np.abs(u) + 0.35) % 0.7 - 0.35) < 0.1)
    for hole, depth in ((eyes, 0.5), (nose, 0.5), (teeth, 0.3)):
        h[hole] -= depth
        mat[hole] = HOLE
    glow[eyes] = 1
    return r


def main():
    entries = []
    for level in range(MAX_LEVEL + 1):
        name = f"golden_reaper_{level}"
        # The hilt never moves inside the model, so the grip stays in the hand at every length.
        bottom, top = -12.8, along(tip_of(level))
        icon = round(20.4 * (0.66 + 0.34 * level / MAX_LEVEL) / (top - bottom), 3)
        export(name, sculpt(level), PALETTE,
               display(third=0.77, first=0.5, gui=icon, ground=0.34, fixed=0.5, grip=15.7, middle=(top + bottom) / 2 - 8))
        entries.append({"threshold": level, "model": {"type": "minecraft:model", "model": f"seraphic_relics:item/{name}"}})
    (ASSETS / "items/golden_reaper.json").write_text(json.dumps({"model": {
        "type": "minecraft:range_dispatch",
        "property": "seraphic_relics:sharpness",
        "entries": entries[1:],
        "fallback": entries[0]["model"],
    }}, indent=2) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
