"""Draws the Golden Reaper for every Sharpness level (0-10) and writes its textures, models and item definition.

Run from the project root: python tools/golden_reaper.py
"""
import json
from pathlib import Path
from PIL import Image

ASSETS = Path("src/main/resources/assets/lifestealer")
SIZE = 48
MAX_LEVEL = 10

OUTLINE = (14, 9, 22)
SPINE = (92, 80, 122)
STEEL = [(62, 52, 88), (43, 35, 64), (30, 24, 46)]
EDGE = [(196, 122, 20), (255, 196, 48), (255, 240, 160)]
RUNE = (92, 255, 226)
RUNE_DIM = (28, 150, 150)

SKULL = [
    ".hhbbb.",
    "hhbbbbb",
    "hbbbbbs",
    "beebees",
    "beebees",
    ".bbnbs.",
    ".bsbss.",
]
SKULL_COLORS = {"h": (255, 250, 230), "b": (226, 212, 178), "s": (160, 140, 112), "e": RUNE, "n": (70, 52, 60)}


def extent(level):
    """Side of the square the whole sword fits in; a vanilla sword of the same scale is about 25."""
    return 22 + round(level * 2.4)


def draw(level):
    px = {}  # (x, y) with y pointing up from the bottom left corner

    # Blade. a runs along the sword, b across it (positive = cutting edge side).
    start, tip = 24, 2 * extent(level) - 5
    grow = level / MAX_LEVEL
    for x in range(SIZE):
        for y in range(SIZE):
            a, b = x + y, x - y
            if not start <= a <= tip:
                continue
            left = tip - a
            back, front = -4 - grow, 5 + 2 * grow
            # Scythe-like tip: the edge sweeps back to a point on the spine side.
            sweep = min(14 + 10 * grow, tip - start + 2)
            if left < sweep:
                k = 1 - left / sweep
                front -= (front - back - 1) * k ** 1.7
                back -= 1.5 * grow * k
            # Barbs on the spine, pointing back to the hilt.
            along = a - start
            barb = along % 16 if along >= 12 and left + along % 16 > 14 else 99
            if barb < 5:
                back -= 5 - barb
            if not back <= b <= front:
                continue
            depth = front - b
            if depth < 1.4:
                color = EDGE[2] if (a // 3) % 4 else EDGE[1]
            elif depth < 2.8:
                color = EDGE[1]
            elif depth < 4:
                color = EDGE[0]
            elif b - back < 1.6:
                color = SPINE
            else:
                color = STEEL[0] if b < -2 else STEEL[1] if b < 1 else STEEL[2]
            px[x, y] = color

    # One lit rune per level.
    for i in range(level):
        c = 14 + round(i * 2.45)
        for dx, dy, color in ((0, 0, RUNE), (-1, 0, RUNE_DIM) if i % 2 else (0, 1, RUNE_DIM)):
            if (c + dx, c + dy) in px:
                px[c + dx, c + dy] = color

    # In the hand the upper left side of a texture faces forward (like the vanilla axes), so the edge goes there.
    px = {(y, x): color for (x, y), color in px.items()}

    # Golden claws of the guard, curling towards the blade.
    claw = [(7, 14, 1), (6, 15, 1), (5, 15, 0), (6, 16, 1), (5, 16, 1), (4, 16, 0), (5, 17, 1), (4, 17, 0),
            (5, 18, 2), (4, 18, 1), (5, 19, 2), (6, 20, 2)]
    for x, y, shade in claw:
        px[x, y] = EDGE[shade]
        px[y, x] = EDGE[max(shade - 1, 0)]

    # Wrapped grip and pommel.
    for i in range(3, 9):
        wrap = i % 2
        px[i, i] = EDGE[1] if wrap else STEEL[0]
        px[i, i + 1] = EDGE[0] if wrap else STEEL[1]
        px[i + 1, i] = EDGE[0] if wrap else STEEL[2]
    for x, y, color in ((2, 2, RUNE), (1, 2, EDGE[2]), (2, 3, EDGE[1]), (3, 2, EDGE[0]), (2, 1, EDGE[0]),
                        (1, 3, EDGE[1]), (3, 1, EDGE[0]), (3, 3, EDGE[0]), (1, 1, EDGE[1])):
        px[x, y] = color

    for row, line in enumerate(SKULL):
        for col, key in enumerate(line):
            if key != ".":
                px[7 + col, 14 - row] = SKULL_COLORS[key]

    for x, y in list(px):
        for n in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            if n not in px:
                px[n] = OUTLINE

    image = Image.new("RGBA", (SIZE, SIZE))
    for (x, y), color in px.items():
        if 0 <= x < SIZE and 0 <= y < SIZE:
            image.putpixel((x, SIZE - 1 - y), color + (255,))
    return image


def model(level, image):
    def hand(rotation, translation, scale):
        return {"rotation": rotation, "translation": translation, "scale": [scale] * 3}

    # The hilt never moves inside the texture, so the grip stays in the hand at every length. Where the
    # sword is shown on its own, move its real centre back to the middle.
    x0, y0, x1, y1 = image.getbbox()
    cx, cy = (x0 + x1) / 6 - 8, 8 - (y0 + y1) / 6
    icon = (0.66 + 0.34 * level / MAX_LEVEL) * SIZE / max(x1 - x0, y1 - y0)

    def r(*values):
        return [round(v, 3) for v in values]

    return {
        "parent": "minecraft:item/handheld",
        "textures": {"layer0": f"lifestealer:item/golden_reaper_{level}"},
        "display": {
            "thirdperson_righthand": hand([0, -90, 55], [0, 10.8, -0.7], 1.6),
            "thirdperson_lefthand": hand([0, 90, -55], [0, 10.8, -0.7], 1.6),
            "firstperson_righthand": hand([0, -90, 25], [1.13, 5.0, 1.8], 0.95),
            "firstperson_lefthand": hand([0, 90, -25], [1.13, 5.0, 1.8], 0.95),
            "gui": hand([0, 0, 0], r(-icon * cx, -icon * cy, 0), round(icon, 3)),
            "fixed": hand([0, 180, 0], r(cx, -cy, 0), 1),
            "ground": hand([0, 0, 0], r(-0.5 * cx, 2 - 0.5 * cy, 0), 0.5),
        },
    }


def write_json(path, data):
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8", newline="\n")


def main():
    entries = []
    for level in range(MAX_LEVEL + 1):
        image = draw(level)
        image.save(ASSETS / f"textures/item/golden_reaper_{level}.png")
        write_json(ASSETS / f"models/item/golden_reaper_{level}.json", model(level, image))
        entries.append({"threshold": level, "model": {"type": "minecraft:model", "model": f"lifestealer:item/golden_reaper_{level}"}})
    write_json(ASSETS / "items/golden_reaper.json", {"model": {
        "type": "minecraft:range_dispatch",
        "property": "lifestealer:sharpness",
        "entries": entries[1:],
        "fallback": entries[0]["model"],
    }})


if __name__ == "__main__":
    main()
