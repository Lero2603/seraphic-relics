"""Draws the Seraph armor in the vanilla way: 16x16 icons, 64x32 textures for the worn plates and blocky ornaments.

Near-black plates with crimson trim and bone details, the colors of the Lifestealer sword. Every letter below is one pixel.
Run from the project root: python tools/seraph_armor.py (needs Pillow)
"""
import json
import re
from pathlib import Path

from PIL import Image

ASSETS = Path("src/main/resources/assets/seraphic_relics")
TEXTURES = ASSETS / "textures"
COLORS = {
    "K": (20, 17, 24), "k": (10, 8, 12),  # outline, inside of the helmet
    "s": (40, 35, 46), "m": (56, 50, 63), "l": (76, 69, 84), "w": (106, 98, 116),  # plates, dark to light
    "g": (94, 14, 30), "G": (146, 24, 42),  # crimson trim
    "r": (176, 22, 42), "R": (236, 52, 64),  # gem
    "b": (158, 142, 118), "B": (216, 202, 174),  # bone
}

ICONS = {  # name: (first row, pixels)
    "helmet": (3, """
.....KKKKKK.....
....KwwRRlmK....
...KwwwGGlmmK...
...KwllBBmmsK...
...KGGBRRBGgK...
...KlmKggKmsK...
...KlKkkkkKsK...
...KGKkkkkKgK...
....KK....KK....
"""),
    "chestplate": (2, """
.KKKKK....KKKKK.
.KwwlK....KlmsK.
.KwllGK..KGlmsK.
.KGGllGKKGlmGgK.
.KsKwllGGlmsKsK.
.KKKwllRRlmsKKK.
...KwllRrlmsK...
...KlllmmmmsK...
...KGGGGGGggK...
...KllmmmmssK...
...KlmmmmmssK...
....KmmmsssK....
.....KKKKKK.....
"""),
    "leggings": (2, """
....KKKKKKKK....
...KGGGRRGggK...
...KwwlllmmsK...
...KwllmmmmsK...
...KwllKKlmsK...
...KwlK..KmsK...
...KwlK..KmsK...
...KllK..KmsK...
...KllK..KmsK...
...KlmK..KmsK...
...KmsK..KssK...
...KKKK..KKKK...
"""),
    "boots": (3, """
...KK......KK...
...KwK....KlK...
...KwK....KmK...
...KGRK..KRgK...
...KwlK..KlmK...
...KwlK..KlmK...
..KwlmK..KlmsK..
.KwllmK..KllmsK.
.KGGGgK..KGGGgK.
.KKKKKK..KKKKKK.
"""),
}

HELMET_SIDE = "mllwwllm lwwlllml GGGGGGGG slmmmmll .sslmmll ...sslll ....ssml .....sGG"  # its right edge is the front
CHEST_SIDE = "smms mlls mlms mlms mlms smms GGGg smms mlms smss .... ...."
ARM = "lwlm wllm mlms smss GGgg"
BOOT = "GGGg lwlm wllm mlms smms GGgg"
LEG = "mlms lwlm wllm mlms smms lwlm mlms smms ssss"


def mirror(rows):
    return " ".join(row[::-1] for row in rows.split())


OUTER = [  # (x, y, pixels) on the texture of the helmet, chestplate and boots
    (8, 0, "mllwwllm lwwwwwlm lwlllllm lwlwwllm lllwwllm lllwwlmm mllllmms smmmmmms"),
    (0, 8, HELMET_SIDE),
    (8, 8, "mlwwwllm lwllllmm GGGGGGGG m..ss..m m......s l......s ml....ms GG....gg"),
    (16, 8, mirror(HELMET_SIDE)),
    (24, 8, "mllwwllm lwlllllm GGGGGGGG llmmmmlm lmsmmsmm mmsmmsms .mssssm. ..gGGg.."),
    (20, 16, "smmmmmms mllllllm mllllllm smmmmmms"),
    (16, 20, CHEST_SIDE),
    (20, 20, "GG....GG lwG..Glm wwlGGllm wllRRlmm lllRrlms mlmmmmms GmmmmmsG sGGGGGGs mllmmmms slmmmmss .smmmss. ..GGGg.."),
    (28, 20, mirror(CHEST_SIDE)),
    (32, 20, "mGGGGGGm lwlsslwl llwsswll mllssllm smlsslms ssmssmss GGGGGGGg smmllmms slmllmms smmmmmss .smmmss. ..GGGg.."),
    (44, 16, "mllm lwwl lwwl mllm"),
    (40, 20, "lwwl wwll wllm mlms GGGg .ss."),
    (44, 20, ARM), (48, 20, "mmms mmms smss ssss gggg"), (52, 20, mirror(ARM)),
    (8, 16, "gggg gGGg gGGg gggg"),
    (0, 26, BOOT), (4, 26, BOOT), (8, 26, BOOT), (12, 26, BOOT),
]
INNER = [  # the texture of the leggings
    (0, 20, LEG), (4, 20, LEG), (8, 20, LEG), (12, 20, LEG),
    (16, 27, "GGGg mlms lwls mlms smss"),
    (20, 27, "GGGRRGGg GlwrrlmG mllllmms lwlllmms smmmmmss"),
    (28, 27, "GGGg mlms lwls mlms smss"),
    (32, 27, "GGGGGGGg mllllmms lwlllmms mlllmmms smmmmmss"),
]


# Ornaments that stick out of the worn armor (SeraphArmorLayer keeps their places). One letter is one pixel of the body.
PLATES = {  # seen from the front, centered
    "tiara": "...BB... ..BRrB.. .bG..Gb.",
    "gem": ".BB. BRRB BRrb .bb.",
    "knee": ".ww. wBbm lBbm .ms.",
}
BOXES = {  # from, to, pixels of the front and back, of the sides, of the top
    "pauldron": [
        ((5.5, 6.5, 4.5), (10.5, 9.5, 11.5), "wllml mllmm GGGGg", "lwwlllm mllllms GGGGGGg", "mlllm lwwlm lwllm lwllm lwllm lwllm mlmmm"),
        ((6.5, 9.5, 5.5), (9.5, 10.5, 10.5), "BBb", "BBBBb", "BBb BBb BBb BBb Bbb"),
    ],
    "crest": [((7, 8, 3.5), (9, 9, 12.5), "RG", "RGGGGGGGg", "RR RG RG GG GG GG GG Gg gg")],
}


def draw(image, x, y, rows):
    for dy, row in enumerate(rows.split()):
        for dx, letter in enumerate(row):
            if letter != ".":
                image.putpixel((x + dx, y + dy), COLORS[letter] + (255,))


def save(image, path):
    path = TEXTURES / path
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path, optimize=True)


def face(x, y, w, h, flip=False):
    """Texture coordinates of a rectangle of pixels on a 32x32 texture."""
    u0, v0, u1, v1 = (v / 2 for v in (x, y, x + w, y + h))
    return {"uv": [u1, v0, u0, v1] if flip else [u0, v0, u1, v1], "texture": "#0"}


def extrude(rows):
    """Boxes of a flat picture that faces forward (-z) and sticks out by one pixel."""
    rows = rows.split()
    for y, row in enumerate(rows):
        for run in re.finditer(r"[^.]+", row):
            x, end = run.span()
            wide, first, last = (x, y, end - x, 1), (x, y, 1, 1), (end - 1, y, 1, 1)
            left, low = 8 + len(row) / 2, 8 + len(rows) / 2 - 1 - y
            yield {"from": [left - end, low, 7], "to": [left - x, low + 1, 8], "faces": {
                "north": face(*wide), "south": face(*wide, True), "east": face(*first), "west": face(*last),
                "up": face(*wide, True), "down": face(*wide, True)}}


def export(name, texture, elements):
    save(texture, f"item/seraph_{name}.png")
    path = f"seraphic_relics:item/seraph_{name}"
    model = {"textures": {"0": path, "particle": path}, "elements": elements}
    (ASSETS / f"models/item/seraph_{name}.json").write_text(json.dumps(model) + "\n", newline="\n")
    item = {"model": {"type": "minecraft:model", "model": path}}
    (ASSETS / f"items/seraph_{name}.json").write_text(json.dumps(item, indent=2) + "\n", newline="\n")


def ornaments():
    for name, rows in PLATES.items():
        texture = Image.new("RGBA", (32, 32))
        draw(texture, 0, 0, rows)
        export(name, texture, list(extrude(rows)))
    for name, boxes in BOXES.items():
        texture, elements, y = Image.new("RGBA", (32, 32)), [], 0
        for low, high, front, side, top in boxes:
            w, h, d = (int(b - a) for a, b in zip(low, high))
            draw(texture, 0, y, front)
            draw(texture, 8, y, side)
            draw(texture, 20, y, top)
            elements.append({"from": low, "to": high, "faces": {
                "north": face(0, y, w, h), "south": face(0, y, w, h), "west": face(8, y, d, h), "east": face(8, y, d, h, True),
                "up": face(20, y, w, d), "down": face(20, y, w, d)}})
            y += 8
        export(name, texture, elements)


if __name__ == "__main__":
    for name, (top, rows) in ICONS.items():
        assert all(len(row) == 16 for row in rows.split()), name
        icon = Image.new("RGBA", (16, 16))
        draw(icon, 0, top, rows)
        save(icon, f"item/seraph_{name}.png")
    for layer, faces in (("humanoid", OUTER), ("humanoid_leggings", INNER)):
        sheet = Image.new("RGBA", (64, 32))
        for pixels in faces:
            draw(sheet, *pixels)
        save(sheet, f"entity/equipment/{layer}/seraph.png")
    ornaments()
