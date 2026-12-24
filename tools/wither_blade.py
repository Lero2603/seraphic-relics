"""Builds the 3D Wither Blade: a sculpted model made of small boxes and its painted texture.

The sword is described by a relief (half thickness at every point of the front view). The relief is cut into
layers, every layer is merged into boxes, and the same relief is lit to paint the texture.

Run from the project root: python tools/wither_blade.py (needs numpy and Pillow)
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image

ASSETS = Path("src/main/resources/assets/lifestealer")
TEX = 256         # texture side, pixels
PPU = 6           # texture pixels per model unit
CELL = 2          # box grid step in texture pixels
Y0 = -13.0        # model y of the lowest texture row
LAYERS = [0.22, 0.45, 0.7, 0.95, 1.2, 1.5, 1.8, 2.1, 2.4]
CENTER = 8.0

STEEL, DARK, BONE, GRIP, GLOW = range(5)
COLORS = np.array([(88, 86, 102), (38, 35, 48), (118, 111, 108), (58, 38, 70), (176, 62, 246)], float)


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def sculpt():
    """Returns relief height, material and glow strength; row 0 is the bottom of the sword."""
    c = (np.arange(TEX) + 0.5) / PPU
    u, y = np.meshgrid(c - TEX / PPU / 2, c + Y0)
    h = np.zeros_like(u)
    mat = np.full(u.shape, DARK)
    glow = np.zeros_like(u)

    def add(height, material):
        top = height > h
        h[top] = height[top]
        mat[top] = material[top] if isinstance(material, np.ndarray) else material
        glow[top] = 0

    # Wavy blade with hooked barbs and a thin sharpened edge.
    t = np.clip((y + 0.5) / 29.3, 0, 1)
    mid = 1.0 * np.sin(t * 3.1 * np.pi) * (1 - t) ** 0.7
    width = 2.75 * (1 - t) ** 0.55 * (1 - 0.75 * smooth(0.82, 1, t)) * (1 + 0.12 * np.cos(t * 6.2 * np.pi))
    for side, base in ((1, 5.0), (-1, 7.5), (1, 11.5), (-1, 14.5)):
        k = (y - base) / 2.3
        width = width + np.where((np.sign(u - mid) == side) & (k > 0) & (k < 1), 1.5 * np.clip(1 - k, 0, 1) ** 1.6 * smooth(0, 0.12, k), 0)
    d = np.abs(u - mid) / np.maximum(width, 1e-3)
    inside = (d < 1) & (y > -0.5) & (y < 28.7)
    bevel = np.minimum((1 - d) * 2.2, 1) * 0.75 + (1 - d) * 0.35
    add(np.where(inside, 0.12 + bevel * (0.35 + 0.75 * (1 - t)), 0), np.where(d > 0.56, STEEL, DARK))
    # Glowing crack along the blade with short branches.
    zig = mid + 0.28 * (np.abs((y * 0.55) % 2 - 1) * 2 - 1)
    crack = 0.36 * (1 - smooth(0.55, 0.8, t))
    line = np.abs(u - zig) < crack
    for base, side in ((6, -1), (9.5, 1), (13, -1), (16.5, 1)):
        run = (u - zig) * side
        line |= (run > 0) & (run < 1.0) & (np.abs(y - base - run * 0.9) < 0.24 * (1.15 - run))
    line &= inside & (y > 1.5) & (t < 0.8)
    glow[line] = 1

    # Grip with a spiral wrap.
    r = 0.95 + 0.13 * np.sin((y + u * 0.6) * 4.2)
    g = np.where((y > -10.5) & (y < -1), np.sqrt(np.clip(r ** 2 - u ** 2, 0, None)), 0)
    add(g, np.where(np.sin((y + u * 0.6) * 4.2) > -0.35, GRIP, DARK))

    # Horns of the guard and claws of the pommel: tapering tubes along curves.
    def tube(p0, p1, p2, r0, r1):
        best = np.zeros_like(u)
        for s in np.linspace(0, 1, 60):
            px, py = [(1 - s) ** 2 * a + 2 * s * (1 - s) * b + s * s * e for a, b, e in zip(p0, p1, p2)]
            radius = (r0 + (r1 - r0) * s) * (1 + 0.07 * np.sin(s * 34))
            best = np.maximum(best, np.sqrt(np.clip(radius ** 2 - (u - px) ** 2 - (y - py) ** 2, 0, None)))
        return best
    for s in (-1, 1):
        add(tube((s * 1.0, -1.2), (s * 6.2, -3.0), (s * 6.6, 3.8), 1.35, 0.22), BONE)
        add(tube((s * 1.2, -1.8), (s * 3.6, -2.6), (s * 4.0, -5.4), 0.8, 0.2), BONE)
        add(tube((s * 0.4, -10.4), (s * 2.4, -11.0), (s * 1.0, -12.9), 0.7, 0.2), BONE)

    # Pommel gem.
    gem = 1.35 ** 2 - u ** 2 - (y + 10.9) ** 2
    add(np.where(gem > 0, np.sqrt(np.clip(gem, 0, None)), 0), DARK)
    glow[(u ** 2 + (y + 10.9) ** 2 < 0.62) & (mat == DARK)] = 1

    # Wither skull in the middle of the guard.
    cranium = 1 - (u / 2.35) ** 2 - ((y + 0.6) / 2.0) ** 2
    jaw = 1 - (np.abs(u) / 1.45) ** 4 - ((y + 2.5) / 1.15) ** 4
    add(np.maximum(2.4 * np.clip(cranium, 0, None) ** 0.35, 2.0 * np.clip(jaw, 0, None) ** 0.3), BONE)
    face = (cranium > 0) | (jaw > 0)
    eyes = ((np.abs(u) - 1.02) / 0.62) ** 2 + ((y + 0.85 - (np.abs(u) - 1) * 0.45) / 0.48) ** 2 < 1
    nose = (np.abs(u) < 0.32 * (-1.35 - y) / 0.6) & (y > -1.95) & (y < -1.35)
    teeth = face & (y < -2.45) & (y > -3.3) & (np.abs((np.abs(u) + 0.3) % 0.6 - 0.3) < 0.09)
    mouth = face & (np.abs(y + 2.4) < 0.1) & (np.abs(u) < 1.2)
    for hole, depth in ((eyes, 0.6), (nose, 0.5), (teeth | mouth, 0.3)):
        h[hole] -= depth
        mat[hole] = DARK
    glow[eyes] = 1
    return h, mat, glow


def blur(a, radius):
    k = np.exp(-0.5 * (np.arange(-3 * radius, 3 * radius + 1) / radius) ** 2)
    k /= k.sum()
    for axis in (0, 1):
        a = np.apply_along_axis(lambda v: np.convolve(np.pad(v, 3 * radius, mode="edge"), k, "valid"), axis, a)
    return a


def paint(h, mat, glow):
    gy, gx = np.gradient(blur(h, 1) * PPU)
    n = np.dstack([-gx, -gy, np.full_like(gx, 1.1)])
    n /= np.linalg.norm(n, axis=2, keepdims=True)
    light = np.array([-0.5, 0.55, 0.67])
    light /= np.linalg.norm(light)
    diffuse = np.clip(n @ light, 0, 1)
    half = light + (0, 0, 1)
    spec = np.clip(n @ (half / np.linalg.norm(half)), 0, 1) ** 24
    grain = blur(np.random.default_rng(7).normal(size=h.shape), 1) * 0.28
    rgb = COLORS[mat] * (0.42 + 0.85 * diffuse + grain * 0.5)[..., None]
    rgb += (spec * np.array([95, 60, 45, 25, 0])[mat])[..., None] * np.array([0.95, 0.92, 1.0])
    # Light of the cracks falling on the metal around them, and a hot core inside them.
    halo = np.clip(blur(glow, 4) * 1.5, 0, 1)[..., None]
    rgb += halo * np.array([92, 22, 135])
    core = blur(glow, 1)[..., None]
    rgb = np.where(glow[..., None] > 0, COLORS[GLOW] + (np.array([246, 205, 255]) - COLORS[GLOW]) * core ** 3, rgb)
    # Bleed the colors outwards: box rims reach slightly past the relief, and mipmaps need an opaque surrounding.
    known = h > 0
    rgb[~known] = (20, 18, 26)
    for _ in range(6):
        for shift, axis in ((1, 0), (-1, 0), (1, 1), (-1, 1)):
            fill = np.roll(known, shift, axis) & ~known
            rgb[fill] = np.roll(rgb, shift, axis)[fill]
            known |= fill
    return np.clip(rgb, 0, 255).astype(np.uint8)


def boxes(mask):
    """Greedy split of a boolean grid into rectangles (x0, y0, x1, y1)."""
    left = mask.copy()
    for y in range(mask.shape[0]):
        for x in range(mask.shape[1]):
            if not left[y, x]:
                continue
            x1 = x
            while x1 < mask.shape[1] and left[y, x1]:
                x1 += 1
            y1 = y + 1
            while y1 < mask.shape[0] and left[y1, x:x1].all():
                y1 += 1
            left[y:y1, x:x1] = False
            yield x, y, x1, y1


def build(h, glow):
    n = TEX // CELL
    cells = h.reshape(n, CELL, n, CELL).mean((1, 3))
    lit = glow.reshape(n, CELL, n, CELL).mean((1, 3)) >= 0.5
    step = CELL / PPU
    left = CENTER - TEX / PPU / 2
    level = np.zeros((n, n), int)
    bounds = [0.1] + [(a + b) / 2 for a, b in zip(LAYERS, LAYERS[1:])]
    for b in bounds:
        level += cells > b
    padded = np.pad(level, 1)
    uv = lambda x, y: (round(x * CELL * 16 / TEX, 4), round(16 - y * CELL * 16 / TEX, 4))
    elements = []
    for k, depth in enumerate(LAYERS, 1):
        for shining in (False, True):
            # A layer needs boxes only where it is visible: on top or along its rim.
            solid = level >= k
            inner = np.pad(solid, 1)
            rim = solid & ~(inner[:-2, 1:-1] & inner[2:, 1:-1] & inner[1:-1, :-2] & inner[1:-1, 2:])
            for x0, y0, x1, y1 in boxes((rim | (level == k)) & (lit == shining) & solid):
                u0, v0 = uv(x0, y0)
                u1, v1 = uv(x1, y1)
                faces = {}
                if (level[y0:y1, x0:x1] == k).any():
                    faces["south"] = [u0, v1, u1, v0]
                    faces["north"] = [u1, v1, u0, v0]
                px, py = x0 + 1, y0 + 1
                qx, qy = x1 + 1, y1 + 1
                s = 16 * CELL / TEX
                if (padded[py:qy, qx] < k).any():
                    faces["east"] = [round(u1 - s, 4), v1, u1, v0]
                if (padded[py:qy, px - 1] < k).any():
                    faces["west"] = [u0, v1, round(u0 + s, 4), v0]
                if (padded[qy, px:qx] < k).any():
                    faces["up"] = [u0, v1, u1, round(v1 + s, 4)]
                if (padded[py - 1, px:qx] < k).any():
                    faces["down"] = [u0, round(v0 - s, 4), u1, v0]
                if not faces:
                    continue
                e = {
                    "from": [round(left + x0 * step, 4), round(Y0 + y0 * step, 4), CENTER - depth],
                    "to": [round(left + x1 * step, 4), round(Y0 + y1 * step, 4), CENTER + depth],
                    "faces": {f: {"uv": c, "texture": "#0"} for f, c in faces.items()},
                }
                if shining:
                    e["light_emission"] = 15
                    e["shade"] = False
                elements.append(e)
    return elements


def display():
    def hand(rz, scale, grip):
        # Puts the middle of the grip (13.8 units below the model center) into the palm.
        a = np.radians(rz)
        off = scale * 13.8
        dy, dz = off * np.cos(a), off * np.sin(a)
        return {"rotation": [0, -90, rz], "translation": [grip[0], round(grip[1] + dy, 3), round(grip[2] - dz, 3)], "scale": [scale] * 3}

    def mirrored(t):
        return {**t, "rotation": [0, 90, -t["rotation"][2]]}
    # Palm position of the previous flat model (same place in the hand as a vanilla sword).
    third = hand(10, 0.72, (0, PALM_3[0], PALM_3[1]))
    first = hand(-20, 0.52, (1.13, PALM_1[0], PALM_1[1]))
    return {
        "thirdperson_righthand": third, "thirdperson_lefthand": mirrored(third),
        "firstperson_righthand": first, "firstperson_lefthand": mirrored(first),
        "gui": {"rotation": [12, -24, -45], "translation": [0, 0, 0], "scale": [0.52] * 3},
        "ground": {"rotation": [0, 0, -45], "translation": [0, 3, 0], "scale": [0.36] * 3},
        "fixed": {"rotation": [0, 180, -45], "translation": [0, 0, 0], "scale": [0.6] * 3},
    }


def palm(rz, scale, ty, tz):
    """Where a 32px sprite held by its grip, 4.75 units down and left of the center, ends up (y, z)."""
    a = np.radians(rz)
    x = scale * -4.75 * (np.cos(a) - np.sin(a))
    y = scale * -4.75 * (np.sin(a) + np.cos(a))
    return ty + y, tz + x


PALM_3 = palm(55, 1.15, 5.5, 1)
PALM_1 = palm(25, 0.8, 3.7, 1.13)


def main():
    h, mat, glow = sculpt()
    Image.fromarray(paint(h, mat, glow)[::-1]).save(ASSETS / "textures/item/wither_blade.png", optimize=True)
    elements = build(h, glow)
    model = {
        "gui_light": "front",
        "textures": {"0": "lifestealer:item/wither_blade", "particle": "lifestealer:item/wither_blade"},
        "display": display(),
        "elements": elements,
    }
    path = ASSETS / "models/item/wither_blade.json"
    path.write_text(json.dumps(model, separators=(",", ":")) + "\n", newline="\n")
    lo = min(min(e["from"]) for e in elements)
    hi = max(max(e["to"]) for e in elements)
    assert -16 <= lo and hi <= 32, "outside the model bounds"
    print(len(elements), "boxes,", sum(len(e["faces"]) for e in elements), "faces,", path.stat().st_size // 1024, "KB, bounds", lo, hi)


if __name__ == "__main__":
    main()
