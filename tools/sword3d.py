"""Shared tools for the 3D swords: turns a sculpted relief into a box model and a painted texture.

A sword is described by a relief (half thickness at every point of the front view), the material and the glow of
every point. The relief is cut into layers, every layer is merged into boxes, and the same relief is lit to paint
the texture. The sword stands upright: the tip is up, and the left side faces forward in the hand.
"""
import json
from pathlib import Path
from typing import NamedTuple

import numpy as np
from PIL import Image

ASSETS = Path("src/main/resources/assets/seraphic_relics")
TEX = 256         # texture side, pixels
PPU = 6           # texture pixels per model unit
CELL = 2          # box grid step in texture pixels
Y0 = -13.0        # model y of the lowest texture row
LAYERS = [0.22, 0.45, 0.7, 0.95, 1.2, 1.5, 1.8, 2.1, 2.4]
CENTER = 8.0


class Palette(NamedTuple):
    materials: list  # (color, strength of the highlights) for every material number
    glow: tuple
    core: tuple      # middle of the glowing spots
    halo: tuple      # light they cast around


class Relief:
    """Canvas for sculpting; u runs across the sword from its axis, y along it."""

    def __init__(self, material):
        c = (np.arange(TEX) + 0.5) / PPU
        self.u, self.y = np.meshgrid(c - TEX / PPU / 2, c + Y0)
        self.h = np.zeros_like(self.u)
        self.mat = np.full(self.u.shape, material)
        self.glow = np.zeros_like(self.u)

    def add(self, height, material):
        """Puts a shape on the canvas; it shows wherever it is higher than what is already there."""
        top = height > self.h
        self.h[top] = height[top]
        self.mat[top] = material[top] if isinstance(material, np.ndarray) else material
        self.glow[top] = 0

    def ball(self, x, y, radius):
        return np.sqrt(np.clip(radius ** 2 - (self.u - x) ** 2 - (self.y - y) ** 2, 0, None))

    def tube(self, p0, p1, p2, r0, r1):
        """Ringed horn tapering from r0 to r1 along the curve p0-p1-p2."""
        best = np.zeros_like(self.u)
        for s in np.linspace(0, 1, 60):
            px, py = [(1 - s) ** 2 * a + 2 * s * (1 - s) * b + s * s * e for a, b, e in zip(p0, p1, p2)]
            radius = (r0 + (r1 - r0) * s) * (1 + 0.07 * np.sin(s * 34))
            best = np.maximum(best, self.ball(px, py, radius))
        return best


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def blur(a, radius):
    k = np.exp(-0.5 * (np.arange(-3 * radius, 3 * radius + 1) / radius) ** 2)
    k /= k.sum()
    for axis in (0, 1):
        a = np.apply_along_axis(lambda v: np.convolve(np.pad(v, 3 * radius, mode="edge"), k, "valid"), axis, a)
    return a


def paint(h, mat, glow, palette):
    colors = np.array([m[0] for m in palette.materials], float)
    shine = np.array([m[1] for m in palette.materials])
    glow_color, core_color = np.array(palette.glow, float), np.array(palette.core)
    gy, gx = np.gradient(blur(h, 1) * PPU)
    n = np.dstack([-gx, -gy, np.full_like(gx, 1.1)])
    n /= np.linalg.norm(n, axis=2, keepdims=True)
    light = np.array([-0.5, 0.55, 0.67])
    light /= np.linalg.norm(light)
    diffuse = np.clip(n @ light, 0, 1)
    half = light + (0, 0, 1)
    spec = np.clip(n @ (half / np.linalg.norm(half)), 0, 1) ** 24
    grain = blur(np.random.default_rng(7).normal(size=h.shape), 1) * 0.28
    rgb = colors[mat] * (0.42 + 0.85 * diffuse + grain * 0.5)[..., None]
    rgb += (spec * shine[mat])[..., None] * np.array([0.95, 0.92, 1.0])
    # Light of the cracks falling on the metal around them, and a hot core inside them.
    halo = np.clip(blur(glow, 4) * 1.5, 0, 1)[..., None]
    rgb += halo * np.array(palette.halo)
    core = blur(glow, 1)[..., None]
    rgb = np.where(glow[..., None] > 0, glow_color + (core_color - glow_color) * core ** 3, rgb)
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


def palm(rz, scale, grip, ty, tz):
    """Where a flat sprite held by its grip, that many units down and left of the center, ends up (y, z)."""
    a = np.radians(rz)
    return (ty - scale * grip * (np.sin(a) + np.cos(a)), tz - scale * grip * (np.cos(a) - np.sin(a)))


# The palm of the original flat models, the same place a vanilla sword is held at.
PALM_3 = palm(55, 1.15, 4.75, 5.5, 1)
PALM_1 = palm(25, 0.8, 4.75, 3.7, 1.13)


def display(third=0.72, first=0.52, gui=0.52, ground=0.36, fixed=0.6, grip=13.8, middle=0.0):
    """grip: distance from the model center down to the hand; middle: height of the sword's middle over that center."""
    def hand(rz, scale, x, target):
        a = np.radians(rz)
        off = scale * grip
        return {"rotation": [0, -90, rz], "translation": [x, round(target[0] + off * np.cos(a), 3), round(target[1] - off * np.sin(a), 3)],
                "scale": [scale] * 3}

    def mirrored(t):
        return {**t, "rotation": [0, 90, -t["rotation"][2]]}

    def alone(rotation, scale, lift=0):
        # Shown on its own: the middle of the sword goes to the middle of the slot.
        rx, ry, rz = np.radians(rotation)
        x, y = -np.sin(rz) * middle * scale, np.cos(rz) * middle * scale
        x, z = x * np.cos(ry), -x * np.sin(ry)
        y, z = y * np.cos(rx) - z * np.sin(rx), y * np.sin(rx) + z * np.cos(rx)
        shift = [0, lift, 0] if not middle else [round(float(v), 3) for v in (-x, lift - y, -z)]
        return {"rotation": rotation, "translation": shift, "scale": [scale] * 3}

    right3, right1 = hand(10, third, 0, PALM_3), hand(-20, first, 1.13, PALM_1)
    return {
        "thirdperson_righthand": right3, "thirdperson_lefthand": mirrored(right3),
        "firstperson_righthand": right1, "firstperson_lefthand": mirrored(right1),
        "gui": alone([12, -24, -45], gui),
        "ground": alone([0, 0, -45], ground, 3),
        "fixed": alone([0, 180, -45], fixed),
    }


def export(name, relief, palette, transforms):
    """Writes the texture and the model of one sword."""
    h, mat, glow = relief.h, relief.mat, relief.glow
    Image.fromarray(paint(h, mat, glow, palette)[::-1]).save(ASSETS / f"textures/item/{name}.png", optimize=True)
    elements = build(h, glow)
    texture = f"seraphic_relics:item/{name}"
    model = {"gui_light": "front", "textures": {"0": texture, "particle": texture}, "display": transforms, "elements": elements}
    path = ASSETS / f"models/item/{name}.json"
    path.write_text(json.dumps(model, separators=(",", ":")) + "\n", newline="\n")
    lo = min(min(e["from"]) for e in elements)
    hi = max(max(e["to"]) for e in elements)
    assert -16 <= lo and hi <= 32, "outside the model bounds"
    print(name, len(elements), "boxes,", sum(len(e["faces"]) for e in elements), "faces, bounds", lo, hi)
